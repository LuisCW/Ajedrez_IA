"""
Catálogo de partidas de Lichess en PostgreSQL.

Por qué mejora el entrenamiento frente a preparar shards directamente del PGN:
  - Se pueden juntar varios meses de Lichess sin duplicados (clave: id de la partida)
    y llenar los cubos de Elo escasos (<1000, >2200) sin inflar los comunes.
  - Cada partida tiene asignada para siempre su parte (entrenamiento/validación):
    ningún entrenamiento ve partidas de validación, aunque se exporte muchas veces.
  - La exportación filtra con SQL (ritmo, fechas, Elo) y puede excluir partidas ya
    usadas en exportaciones anteriores, para seguir entrenando con datos nuevos.
  - Mezcla las partidas jugadas en el juego 3D (etiquetadas con el Elo estimado
    más reciente del jugador) con las de Lichess.
  - Cada exportación y cada entrenamiento quedan registrados con su acierto por
    cubo de Elo, para comparar qué datos funcionan mejor.

Las posiciones no se guardan en la base de datos: la exportación las genera en
shards .npz, el mismo formato que usa train.py (en local o en Colab).
"""

from __future__ import annotations

import hashlib
import io
import json
import os
import re
import time
from datetime import date

import chess
import chess.pgn
import numpy as np

from . import dataset
from .encoding import NUM_ELO_BUCKETS, bucket_label, elo_to_bucket
from .lichess_data import ShardWriter, accept_headers, iter_raw_games, open_pgn_stream

VAL_EVERY = 50              # 1 de cada 50 partidas (por hash del id) es de validación
_SPEED_RE = re.compile(r"\b(blitz|rapid|classical)\b", re.IGNORECASE)
INSERT_BATCH = 1000


# --------------------------------------------------------------------------
# Lectura de una partida
# --------------------------------------------------------------------------

def lichess_id(headers: dict, movetext: str) -> str:
    """Id de Lichess (de la cabecera Site) o, si no hay, un hash estable de la partida."""
    site = headers.get("Site", "")
    if "lichess.org/" in site:
        tail = site.rstrip("/").rsplit("/", 1)[-1]
        if tail:
            return tail
    digest = hashlib.sha1((json.dumps(headers, sort_keys=True) + movetext).encode("utf-8")).hexdigest()
    return "h" + digest[:15]


def split_for(game_id: str) -> str:
    digest = int(hashlib.md5(game_id.encode("utf-8")).hexdigest()[:8], 16)
    return "v" if digest % VAL_EVERY == 0 else "t"


def parse_time_control(value: str):
    try:
        base, increment = value.split("+")
        return int(base), int(increment)
    except (ValueError, AttributeError):
        return None, None


def parse_date(value: str):
    try:
        year, month, day = (int(part) for part in value.split("."))
        return date(year, month, day)
    except (ValueError, AttributeError):
        return None


def catalog_row(headers: dict, movetext: str, info) -> dict | None:
    """Convierte una partida aceptada en una fila de lichess_games (None si las jugadas no se leen)."""
    game = chess.pgn.read_game(io.StringIO(movetext))
    if game is None or game.errors:
        return None
    moves, clocks = [], []
    for node in game.mainline():
        moves.append(node.move.uci())
        clock = node.clock()
        clocks.append(-1 if clock is None else int(min(clock, 32767)))
    if len(moves) < 10:
        return None
    white_elo, black_elo, result = info
    base, increment = parse_time_control(headers.get("TimeControl", ""))
    speed = _SPEED_RE.search(headers.get("Event", ""))
    gid = lichess_id(headers, movetext)
    return {
        "lichess_id": gid,
        "played_on": parse_date(headers.get("UTCDate") or headers.get("Date", "")),
        "speed": speed.group(1).lower() if speed else None,
        "base_seconds": base,
        "increment_seconds": increment,
        "white_elo": white_elo,
        "black_elo": black_elo,
        "white_bucket": elo_to_bucket(white_elo),
        "black_bucket": elo_to_bucket(black_elo),
        "result": result,
        "termination": headers.get("Termination"),
        "eco": headers.get("ECO"),
        "opening": headers.get("Opening"),
        "plies": min(len(moves), 32767),
        "moves_uci": " ".join(moves),
        "clocks": clocks if any(c >= 0 for c in clocks) else None,
        "split": split_for(gid),
    }


# --------------------------------------------------------------------------
# Importación
# --------------------------------------------------------------------------

_INSERT_SQL = """
INSERT INTO lichess_games (lichess_id, source_id, played_on, speed, base_seconds, increment_seconds,
                           white_elo, black_elo, white_bucket, black_bucket, result, termination, eco,
                           opening, plies, moves_uci, clocks, split)
VALUES (%(lichess_id)s, %(source_id)s, %(played_on)s, %(speed)s, %(base_seconds)s, %(increment_seconds)s,
        %(white_elo)s, %(black_elo)s, %(white_bucket)s, %(black_bucket)s, %(result)s, %(termination)s, %(eco)s,
        %(opening)s, %(plies)s, %(moves_uci)s, %(clocks)s, %(split)s)
ON CONFLICT (lichess_id) DO NOTHING
"""


def bucket_counts(conn) -> np.ndarray:
    """Partidas catalogadas por cubo de Elo, contando a cada jugador (blancas y negras)."""
    counts = np.zeros(NUM_ELO_BUCKETS, dtype=np.int64)
    rows = conn.execute(
        """
        SELECT bucket, count(*) FROM (
            SELECT white_bucket AS bucket FROM lichess_games WHERE split = 't'
            UNION ALL
            SELECT black_bucket FROM lichess_games WHERE split = 't'
        ) AS players GROUP BY bucket
        """).fetchall()
    for bucket, count in rows:
        counts[int(bucket)] = count
    return counts


def import_games(db, source: str, per_bucket_games: int = 20_000, max_games: int = 0,
                 report_every: int = 20_000) -> dict:
    """
    Lee partidas de un PGN de Lichess (archivo o URL, .pgn o .pgn.zst) y las añade
    al catálogo. Una partida entra si el cubo de Elo de alguno de sus jugadores
    tiene menos de `per_bucket_games` partidas de entrenamiento en la base (las de
    validación no cuentan para el cupo). Repetir la importación es seguro: las
    partidas ya catalogadas se saltan sin volver a analizarlas.
    """
    with db.connect() as conn:
        source_id = conn.execute(
            """
            INSERT INTO lichess_sources (source) VALUES (%s)
            ON CONFLICT (source) DO UPDATE SET last_import_at = now()
            RETURNING id
            """, (source,)).fetchone()[0]
        known = {row[0] for row in conn.execute(
            "SELECT lichess_id FROM lichess_games WHERE source_id = %s", (source_id,))}
        counts = bucket_counts(conn)

    scanned = added = duplicates = 0
    pending = []
    start = time.time()

    def flush():
        nonlocal added
        if not pending:
            return
        with db.connect() as conn:
            with conn.cursor() as cur:
                cur.executemany(_INSERT_SQL, pending)
                inserted = cur.rowcount if cur.rowcount and cur.rowcount > 0 else 0
            conn.execute(
                "UPDATE lichess_sources SET games_scanned = %s, games_cataloged = games_cataloged + %s, "
                "last_import_at = now() WHERE id = %s", (scanned, inserted, source_id))
        added += inserted
        pending.clear()

    stream = open_pgn_stream(source)
    try:
        for headers, movetext in iter_raw_games(stream):
            scanned += 1
            if max_games and scanned > max_games:
                scanned -= 1
                break
            if report_every and scanned % report_every == 0:
                print(f"[{(time.time() - start) / 60:5.1f} min] leídas {scanned:,} | nuevas {added + len(pending):,} | "
                      f"cubos llenos {(counts >= per_bucket_games).sum()}/{NUM_ELO_BUCKETS}", flush=True)

            info = accept_headers(headers)
            if info is None:
                continue
            white_bucket, black_bucket = elo_to_bucket(info[0]), elo_to_bucket(info[1])
            if counts[white_bucket] >= per_bucket_games and counts[black_bucket] >= per_bucket_games:
                if (counts >= per_bucket_games).all():
                    break
                continue
            gid = lichess_id(headers, movetext)
            if gid in known:
                duplicates += 1
                continue
            row = catalog_row(headers, movetext, info)
            if row is None:
                continue
            row["source_id"] = source_id
            known.add(gid)
            pending.append(row)
            if row["split"] == "t":
                counts[white_bucket] += 1
                counts[black_bucket] += 1
            if len(pending) >= INSERT_BATCH:
                flush()
    finally:
        stream.close()
        flush()

    print(f"\nPartidas leídas: {scanned:,} | añadidas al catálogo: {added:,} | ya estaban: {duplicates:,}")
    print("Partidas de entrenamiento por cubo de Elo (contando cada jugador):")
    for bucket, count in enumerate(counts):
        print(f"  {bucket_label(bucket):>10}: {count:>9,}")
    return {"scanned": scanned, "added": added, "duplicates": duplicates, "per_bucket": counts.tolist()}


# --------------------------------------------------------------------------
# Exportación a shards
# --------------------------------------------------------------------------

def _filters_sql(filters: dict):
    clauses, params = [], []
    if filters.get("speeds"):
        clauses.append("g.speed = ANY(%s)")
        params.append(list(filters["speeds"]))
    if filters.get("date_from"):
        clauses.append("g.played_on >= %s")
        params.append(filters["date_from"])
    if filters.get("date_to"):
        clauses.append("g.played_on <= %s")
        params.append(filters["date_to"])
    if filters.get("min_elo"):
        clauses.append("LEAST(g.white_elo, g.black_elo) >= %s")
        params.append(int(filters["min_elo"]))
    if filters.get("max_elo"):
        clauses.append("GREATEST(g.white_elo, g.black_elo) <= %s")
        params.append(int(filters["max_elo"]))
    if filters.get("exclude_used"):
        clauses.append("NOT EXISTS (SELECT 1 FROM dataset_export_games u WHERE u.lichess_game_id = g.id)")
    return (" AND " + " AND ".join(clauses)) if clauses else "", params


def _write_lichess_game(writer, moves_uci: str, clocks, result: int, buckets: dict, wanted: dict,
                        min_clock: float, counts=None) -> int:
    """Escribe las posiciones de una partida catalogada; devuelve cuántas."""
    board = chess.Board()
    last_move = None
    written = 0
    for ply, uci in enumerate(moves_uci.split()):
        move = chess.Move.from_uci(uci)
        if move not in board.legal_moves:
            break
        color = board.turn
        clock = clocks[ply] if clocks is not None and ply < len(clocks) else -1
        if wanted[color] and (clock < 0 or clock >= min_clock):
            signed = result if color == chess.WHITE else -result
            writer.add(board, move, buckets[color], buckets[not color], signed + 1, last_move)
            written += 1
            if counts is not None:
                counts[buckets[color]] += 1
        board.push(move)
        last_move = move
    return written


def _local_positions(conn):
    """
    Jugadas humanas del juego 3D de partidas terminadas, con el Elo estimado más
    reciente de quien mueve y del rival (o el Elo que imita el nivel de la IA).
    """
    from .engine import get_level

    rows = conn.execute(
        """
        SELECT m.fen, m.uci, m.last_uci, m.color, g.result, g.difficulty,
               me.estimated_elo,
               CASE WHEN m.color = 'white' THEN pb.estimated_elo ELSE pw.estimated_elo END AS opp_elo
        FROM moves m
        JOIN games g ON g.id = m.game_id
        LEFT JOIN players pw ON pw.id = g.white_player_id
        LEFT JOIN players pb ON pb.id = g.black_player_id
        LEFT JOIN players me ON me.id = CASE WHEN m.color = 'white' THEN g.white_player_id ELSE g.black_player_id END
        WHERE m.is_human AND g.result IS NOT NULL AND g.consistent
        ORDER BY g.id, m.ply
        """).fetchall()
    for fen, uci, last_uci, color, result, difficulty, elo, opp_elo in rows:
        try:
            board = chess.Board(fen)
            move = chess.Move.from_uci(uci)
            if move not in board.legal_moves:
                continue
            last = chess.Move.from_uci(last_uci) if last_uci else None
        except ValueError:
            continue
        if opp_elo is None:
            level = get_level(difficulty or "")
            opp_elo = level.elo if level.elo else 1500
        if result == "draw":
            outcome = dataset.RESULT_DRAW
        else:
            outcome = dataset.RESULT_WIN if result == color else dataset.RESULT_LOSS
        yield board, move, last, elo_to_bucket(elo if elo is not None else 1500), elo_to_bucket(opp_elo), outcome


def export_shards(db, out_dir: str, per_bucket: int = 600_000, filters: dict | None = None,
                  min_clock: float = 30.0, include_local: bool = True, local_repeat: int = 1,
                  shard_size: int = 500_000, val_max: int = 200_000, seed: int = 0) -> dict:
    """
    Genera shards train_XXXX.npz / val_XXXX.npz en `out_dir` a partir del catálogo:
      - entrenamiento: hasta `per_bucket` posiciones por cubo de Elo de quien mueve,
        recorriendo las partidas en orden aleatorio reproducible (semilla `seed`)
      - validación: hasta `val_max` posiciones de las partidas marcadas como validación
      - opcional: las jugadas humanas del juego 3D (`local_repeat` veces cada una)
    Escribe export_info.json en `out_dir`; train.py lo usa para enlazar el entrenamiento.
    """
    filters = dict(filters or {})
    if dataset.list_shards(out_dir, "train") or dataset.list_shards(out_dir, "val"):
        raise FileExistsError(f"{out_dir} ya tiene shards: usa otra carpeta o vacíala")
    os.makedirs(out_dir, exist_ok=True)

    settings = {**filters, "per_bucket": per_bucket, "min_clock": min_clock, "include_local": include_local,
                "local_repeat": local_repeat, "val_max": val_max, "seed": seed}
    with db.connect() as conn:
        export_id = conn.execute(
            "INSERT INTO dataset_exports (out_dir, filters) VALUES (%s, %s) RETURNING id",
            (os.path.abspath(out_dir), json.dumps(settings, default=str))).fetchone()[0]

    train = ShardWriter(out_dir, "train", shard_size, seed=seed + 1)
    val = ShardWriter(out_dir, "val", min(shard_size, val_max), seed=seed + 2)
    counts = np.zeros(NUM_ELO_BUCKETS, dtype=np.int64)
    used, games_used = [], 0
    where, params = _filters_sql(filters)
    start = time.time()

    with db.connect() as conn:
        with conn.cursor(name="export_games") as cur:
            cur.itersize = 2000
            cur.execute(
                f"""
                SELECT g.id, g.white_bucket, g.black_bucket, g.result, g.moves_uci, g.clocks, g.split
                FROM lichess_games g
                WHERE TRUE {where}
                ORDER BY md5(g.lichess_id || %s)
                """, (*params, str(seed)))
            for gid, white_bucket, black_bucket, result, moves_uci, clocks, split in cur:
                buckets = {chess.WHITE: int(white_bucket), chess.BLACK: int(black_bucket)}
                if split == "v":
                    if val.total >= val_max:
                        continue
                    _write_lichess_game(val, moves_uci, clocks, result, buckets,
                                        {chess.WHITE: True, chess.BLACK: True}, min_clock)
                else:
                    wanted = {color: counts[bucket] < per_bucket for color, bucket in buckets.items()}
                    if not any(wanted.values()):
                        if (counts >= per_bucket).all() and val.total >= val_max:
                            break
                        continue
                    _write_lichess_game(train, moves_uci, clocks, result, buckets, wanted, min_clock, counts)
                games_used += 1
                used.append(gid)
                if games_used % 20_000 == 0:
                    print(f"[{(time.time() - start) / 60:5.1f} min] partidas {games_used:,} | "
                          f"posiciones {train.total:,} | validación {val.total:,}", flush=True)
        # La tabla de uso se escribe al final: el cursor con nombre necesita la transacción abierta
        for start_index in range(0, len(used), 5000):
            chunk = used[start_index:start_index + 5000]
            with conn.cursor() as cur:
                cur.executemany(
                    "INSERT INTO dataset_export_games (export_id, lichess_game_id) VALUES (%s, %s) "
                    "ON CONFLICT DO NOTHING", [(export_id, gid) for gid in chunk])
        used.clear()

        local = 0
        if include_local:
            samples = list(_local_positions(conn))
            for _ in range(max(1, local_repeat)):
                for board, move, last, elo_self, elo_opp, outcome in samples:
                    train.add(board, move, elo_self, elo_opp, outcome, last)
                    counts[elo_self] += 1
                    local += 1

    train.flush()
    val.flush()

    with db.connect() as conn:
        conn.execute(
            """
            UPDATE dataset_exports SET lichess_games = %s, local_positions = %s, train_positions = %s,
                   val_positions = %s, per_bucket = %s, finished = true
            WHERE id = %s
            """, (games_used, local, train.total, val.total, counts.tolist(), export_id))

    info = {"export_id": export_id, "filters": settings, "lichess_games": games_used,
            "local_positions": local, "train_positions": train.total, "val_positions": val.total,
            "per_bucket": counts.tolist()}
    with open(os.path.join(out_dir, "export_info.json"), "w", encoding="utf-8") as handle:
        json.dump(info, handle, indent=2, default=str)

    print(f"\nExportación #{export_id} en {out_dir}")
    print(f"Partidas de Lichess: {games_used:,} | jugadas locales: {local:,}")
    print(f"Posiciones de entrenamiento: {train.total:,} | validación: {val.total:,}")
    print("Posiciones por cubo de Elo:")
    for bucket, count in enumerate(counts):
        print(f"  {bucket_label(bucket):>10}: {count:>10,}")
    return info


def read_export_id(shards_dir: str):
    """Id de la exportación que generó una carpeta de shards (o None)."""
    path = os.path.join(shards_dir, "export_info.json")
    try:
        with open(path, "r", encoding="utf-8") as handle:
            return json.load(handle).get("export_id")
    except (OSError, ValueError):
        return None
