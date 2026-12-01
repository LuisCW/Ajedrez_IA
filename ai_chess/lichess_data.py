"""
Convierte partidas de Lichess (PGN, normalmente .pgn.zst de database.lichess.org)
en shards de entrenamiento.

Uso:
    python -m ai_chess.lichess_data prepare --input <archivo o URL .pgn.zst> --out data/shards
    python -m ai_chess.lichess_data replay  --shards data/shards --out data/replay.npz

La entrada se lee en streaming: con una URL no hace falta descargar el mes
completo (decenas de GB); el proceso se detiene al llenar los cupos.

Filtros para quedarse con juego humano "normal":
  - partidas puntuadas de blitz, rápidas o clásicas (sin bullet ni correspondencia)
  - ambos jugadores con Elo y sin bots
  - terminadas de forma normal o por tiempo
  - se descartan jugadas hechas con menos de `min_clock` segundos en el reloj
  - cupo por cubo de Elo, para que los niveles muy bajos y muy altos (escasos en
    Lichess) no queden ahogados por los 1400-1900
"""

from __future__ import annotations

import argparse
import io
import os
import re
import time
import urllib.request

import chess
import chess.pgn
import numpy as np

from . import dataset
from .encoding import NUM_ELO_BUCKETS, bucket_label, elo_to_bucket

_HEADER_RE = re.compile(r'^\[(\w+) "(.*)"\]\s*$')
_ALLOWED_SPEEDS = ("blitz", "rapid", "classical")
_ALLOWED_TERMINATIONS = ("Normal", "Time forfeit")
_RESULTS = {"1-0": 1, "0-1": -1, "1/2-1/2": 0}


# --------------------------------------------------------------------------
# Lectura en streaming
# --------------------------------------------------------------------------

def open_pgn_stream(source: str):
    """Abre un PGN (ruta local o URL, con o sin compresión zstd) como texto."""
    if source.startswith(("http://", "https://")):
        request = urllib.request.Request(source, headers={"User-Agent": "ajedrez-ia-trainer"})
        raw = urllib.request.urlopen(request)
    else:
        raw = open(source, "rb")

    if source.endswith(".zst"):
        import zstandard

        # Los volcados de Lichess tienen varios frames zstd: hay que leerlos todos
        raw = zstandard.ZstdDecompressor(max_window_size=2**31).stream_reader(raw, read_across_frames=True)
    return io.TextIOWrapper(raw, encoding="utf-8", errors="replace")


def iter_raw_games(stream):
    """
    Genera (cabeceras: dict, texto_de_jugadas: str) sin analizar las jugadas,
    para poder descartar partidas mirando solo las cabeceras (muy barato).
    """
    headers, movetext = {}, []
    for line in stream:
        if line.startswith("["):
            if movetext:
                yield headers, " ".join(movetext)
                headers, movetext = {}, []
            match = _HEADER_RE.match(line)
            if match:
                headers[match.group(1)] = match.group(2)
        else:
            line = line.strip()
            if line:
                movetext.append(line)
    if movetext:
        yield headers, " ".join(movetext)


def accept_headers(headers: dict):
    """Devuelve (elo_blancas, elo_negras, resultado) o None si la partida no sirve."""
    event = headers.get("Event", "").lower()
    if "rated" not in event or not any(speed in event for speed in _ALLOWED_SPEEDS):
        return None
    if headers.get("Variant", "Standard") != "Standard" or "FEN" in headers:
        return None
    if headers.get("Termination", "Normal") not in _ALLOWED_TERMINATIONS:
        return None
    if headers.get("WhiteTitle") == "BOT" or headers.get("BlackTitle") == "BOT":
        return None
    result = _RESULTS.get(headers.get("Result", "*"))
    if result is None:
        return None
    try:
        return int(headers["WhiteElo"]), int(headers["BlackElo"]), result
    except (KeyError, ValueError):
        return None


def iter_game_positions(movetext: str, min_clock: float = 30.0, min_plies: int = 10):
    """
    Genera (tablero_antes, jugada, jugada_anterior) de una partida.
    El tablero se reutiliza entre iteraciones: hay que consumirlo antes de avanzar.
    """
    game = chess.pgn.read_game(io.StringIO(movetext))
    if game is None or game.errors:
        return
    nodes = list(game.mainline())
    if len(nodes) < min_plies:
        return
    board = game.board()
    last_move = None
    for node in nodes:
        clock = node.clock()
        if clock is None or clock >= min_clock:
            yield board, node.move, last_move
        board.push(node.move)
        last_move = node.move


# --------------------------------------------------------------------------
# Escritura de shards
# --------------------------------------------------------------------------

class ShardWriter:
    def __init__(self, directory: str, prefix: str, shard_size: int, seed: int = 0):
        self.directory, self.prefix, self.shard_size = directory, prefix, shard_size
        self.arrays = dataset.empty_arrays(shard_size)
        self.fill = 0
        self.total = 0
        self.rng = np.random.default_rng(seed)
        existing = dataset.list_shards(directory, prefix)
        self.index = len(existing)

    def add(self, board, move, elo_self, elo_opp, result, last_move):
        dataset.write_position(self.arrays, self.fill, board, move, elo_self, elo_opp, result, last_move)
        self.fill += 1
        self.total += 1
        if self.fill == self.shard_size:
            self.flush()

    def flush(self):
        if self.fill == 0:
            return
        order = self.rng.permutation(self.fill)
        path = os.path.join(self.directory, f"{self.prefix}_{self.index:04d}.npz")
        dataset.save_arrays(path, dataset.take(self.arrays, order))
        print(f"  shard guardado: {path} ({self.fill:,} posiciones)", flush=True)
        self.index += 1
        self.fill = 0


def prepare(source: str, out_dir: str, per_bucket: int = 600_000, max_games: int = 0,
            shard_size: int = 500_000, val_every: int = 50, val_max: int = 200_000,
            min_clock: float = 30.0) -> dict:
    """
    Lee partidas de `source` y escribe shards `train_XXXX.npz` y `val_XXXX.npz` en `out_dir`.

    per_bucket : máximo de posiciones de entrenamiento por cubo de Elo de quien mueve
    max_games  : máximo de partidas leídas del archivo (0 = sin límite)
    val_every  : 1 de cada N partidas aceptadas va a validación (no se usa para entrenar)
    """
    os.makedirs(out_dir, exist_ok=True)
    train = ShardWriter(out_dir, "train", shard_size, seed=1)
    val = ShardWriter(out_dir, "val", min(shard_size, val_max), seed=2)
    counts = np.zeros(NUM_ELO_BUCKETS, dtype=np.int64)

    scanned = accepted = 0
    start = time.time()
    stream = open_pgn_stream(source)
    try:
        for headers, movetext in iter_raw_games(stream):
            scanned += 1
            if max_games and scanned > max_games:
                break
            if scanned % 20_000 == 0:
                elapsed = time.time() - start
                print(f"[{elapsed / 60:5.1f} min] leídas {scanned:,} | usadas {accepted:,} | "
                      f"posiciones {train.total:,} | cubos llenos {(counts >= per_bucket).sum()}/{NUM_ELO_BUCKETS}",
                      flush=True)

            info = accept_headers(headers)
            if info is None:
                continue
            white_elo, black_elo, result = info
            buckets = {chess.WHITE: elo_to_bucket(white_elo), chess.BLACK: elo_to_bucket(black_elo)}

            is_val = val_every and (accepted % val_every == val_every - 1) and val.total < val_max
            wanted = {color: is_val or counts[bucket] < per_bucket for color, bucket in buckets.items()}
            if not any(wanted.values()):
                if (counts >= per_bucket).all():
                    break
                continue

            accepted += 1
            writer = val if is_val else train
            for board, move, last_move in iter_game_positions(movetext, min_clock):
                color = board.turn
                if not wanted[color]:
                    continue
                signed = result if color == chess.WHITE else -result
                writer.add(board, move, buckets[color], buckets[not color], signed + 1, last_move)
                if not is_val:
                    counts[buckets[color]] += 1
    finally:
        stream.close()

    train.flush()
    val.flush()

    print(f"\nPartidas leídas: {scanned:,} | usadas: {accepted:,}")
    print(f"Posiciones de entrenamiento: {train.total:,} | validación: {val.total:,}")
    print("Posiciones por cubo de Elo:")
    for bucket, count in enumerate(counts):
        print(f"  {bucket_label(bucket):>10}: {count:>10,}")
    return {"scanned": scanned, "accepted": accepted, "train": train.total, "val": val.total,
            "per_bucket": counts.tolist()}


def make_replay(shards_dir: str, out_path: str, n: int = 200_000, seed: int = 0) -> int:
    """
    Extrae una muestra aleatoria de posiciones de Lichess para el PC local.
    El aprendizaje tras cada partida la mezcla con las jugadas del jugador para
    que la red no olvide lo aprendido de Lichess.
    """
    shards = dataset.list_shards(shards_dir, "train")
    if not shards:
        raise FileNotFoundError(f"No hay shards train_*.npz en {shards_dir}")
    rng = np.random.default_rng(seed)
    per_shard = max(1, n // len(shards))
    parts = []
    for path in shards:
        arrays = dataset.load_arrays(path)
        count = dataset.size(arrays)
        index = rng.choice(count, size=min(per_shard, count), replace=False)
        parts.append(dataset.take(arrays, index))
    replay = dataset.concat(parts)
    dataset.save_arrays(out_path, replay)
    print(f"Buffer de repetición guardado: {out_path} ({dataset.size(replay):,} posiciones)")
    return dataset.size(replay)


def main(argv=None):
    parser = argparse.ArgumentParser(description="Preprocesa partidas de Lichess para entrenar la IA")
    sub = parser.add_subparsers(dest="command", required=True)

    p = sub.add_parser("prepare", help="PGN de Lichess -> shards de entrenamiento")
    p.add_argument("--input", required=True, help="Ruta o URL de un .pgn o .pgn.zst")
    p.add_argument("--out", default="data/shards")
    p.add_argument("--per-bucket", type=int, default=600_000, help="Máx. posiciones por cubo de Elo")
    p.add_argument("--max-games", type=int, default=0, help="Máx. partidas leídas (0 = sin límite)")
    p.add_argument("--shard-size", type=int, default=500_000)
    p.add_argument("--val-max", type=int, default=200_000)
    p.add_argument("--min-clock", type=float, default=30.0)

    r = sub.add_parser("replay", help="Muestra de posiciones para el aprendizaje local")
    r.add_argument("--shards", default="data/shards")
    r.add_argument("--out", default="data/replay.npz")
    r.add_argument("--n", type=int, default=200_000)

    args = parser.parse_args(argv)
    if args.command == "prepare":
        prepare(args.input, args.out, args.per_bucket, args.max_games, args.shard_size,
                val_max=args.val_max, min_clock=args.min_clock)
    else:
        make_replay(args.shards, args.out, args.n)


if __name__ == "__main__":
    main()
