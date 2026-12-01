"""
Comandos de la base de datos (python main_ai.py db <comando>).

    setup            Crea usuario, base de datos (y la de pruebas) y tablas según .env
    migrate          Importa las partidas y perfiles guardados en games_data/
    import-lichess   Añade partidas de un PGN de Lichess al catálogo
    export           Genera shards de entrenamiento desde el catálogo (+ tus partidas)
    import-run       Registra un modelo entrenado fuera (p. ej. en Colab) con su acierto
    stats            Resumen de lo guardado
"""

from __future__ import annotations

import argparse
import os
import sys

from .encoding import NUM_ELO_BUCKETS, bucket_label


def _require_db():
    from .db import Database

    db = Database.from_env(quiet=False)
    if db is None:
        sys.exit(1)
    return db


def cmd_setup(args):
    from .db import setup

    setup(args.admin_url, with_test_db=not args.no_test_db)


def cmd_migrate(args):
    from .db import migrate_files

    db = _require_db()
    summary = migrate_files(db, args.games_dir)
    print(f"Jugadores: {summary['players']} | partidas importadas: {summary['games']} "
          f"(ya estaban: {summary['skipped']}) | estimaciones de Elo: {summary['estimates']}")


def cmd_import_lichess(args):
    from .lichess_catalog import import_games

    db = _require_db()
    for source in args.input:
        print(f"== {source}")
        import_games(db, source, per_bucket_games=args.per_bucket_games, max_games=args.max_games)


def cmd_export(args):
    from .lichess_catalog import export_shards

    db = _require_db()
    filters = {
        "speeds": [s.strip() for s in args.speeds.split(",")] if args.speeds else None,
        "date_from": args.date_from, "date_to": args.date_to,
        "min_elo": args.min_elo, "max_elo": args.max_elo,
        "exclude_used": args.exclude_used,
    }
    export_shards(db, args.out, per_bucket=args.per_bucket, filters={k: v for k, v in filters.items() if v},
                  min_clock=args.min_clock, include_local=not args.no_local, local_repeat=args.local_repeat,
                  shard_size=args.shard_size, val_max=args.val_max, seed=args.seed)


def cmd_import_run(args):
    from .model import load_checkpoint

    db = _require_db()
    meta = load_checkpoint(args.model)
    metrics = meta.get("metrics")
    if not metrics:
        print("El modelo no trae métricas de validación; evalúalo con: python main_ai.py evaluate --shards <carpeta>")
    run_id = db.record_run("import", metrics, model_id=meta.get("model_id"), model_path=os.path.abspath(args.model),
                           export_id=args.export_id or meta.get("export_id"), steps=meta.get("trained_steps"),
                           positions=meta.get("trained_positions"), params={"config": meta.get("config")})
    print(f"Modelo registrado (#{run_id}): {meta.get('model_id')}")


def cmd_stats(args):
    db = _require_db()
    print(f"Base de datos: {db.describe()}\n")
    with db.connect() as conn:
        players = conn.execute(
            "SELECT name, estimated_elo, games FROM players ORDER BY games DESC, name LIMIT 20").fetchall()
        print("Jugadores:" if players else "Jugadores: ninguno")
        for name, elo, games in players:
            print(f"  {name}: Elo estimado {elo if elo is not None else '?'} ({games} partidas)")

        games, finished, human = conn.execute(
            """
            SELECT count(*), count(*) FILTER (WHERE result IS NOT NULL),
                   (SELECT count(*) FROM moves WHERE is_human)
            FROM games
            """).fetchone()
        updates, applied = conn.execute(
            "SELECT count(*), count(*) FILTER (WHERE applied) FROM learning_updates").fetchone()
        print(f"\nPartidas del juego 3D: {games} ({finished} terminadas) | jugadas humanas: {human}")
        print(f"Ajustes tras partida: {updates} ({applied} aplicados)")

        total, val, sources = conn.execute(
            """
            SELECT count(*), count(*) FILTER (WHERE split = 'v'), (SELECT count(*) FROM lichess_sources)
            FROM lichess_games
            """).fetchone()
        print(f"\nCatálogo de Lichess: {total:,} partidas de {sources} archivos ({val:,} de validación)")
        if total:
            from .lichess_catalog import bucket_counts

            counts = bucket_counts(conn)
            print("  Partidas de entrenamiento por cubo de Elo (contando cada jugador):")
            for bucket in range(NUM_ELO_BUCKETS):
                print(f"    {bucket_label(bucket):>10}: {counts[bucket]:>9,}")

        exports = conn.execute(
            """
            SELECT id, created_at, lichess_games, local_positions, train_positions, val_positions, out_dir
            FROM dataset_exports WHERE finished ORDER BY id DESC LIMIT 5
            """).fetchall()
        if exports:
            print("\nÚltimas exportaciones:")
            for eid, created, n_games, local, n_train, n_val, out_dir in exports:
                print(f"  #{eid} {created:%Y-%m-%d %H:%M} | {n_games:,} partidas + {local:,} jugadas locales | "
                      f"{n_train:,} pos. entrenamiento, {n_val:,} validación | {out_dir}")

        runs = conn.execute(
            """
            SELECT id, created_at, kind, model_id, export_id, accuracy, val_positions
            FROM training_runs ORDER BY id DESC LIMIT 5
            """).fetchall()
        if runs:
            print("\nÚltimos entrenamientos / evaluaciones:")
            for rid, created, kind, model_id, export_id, accuracy, n_val in runs:
                acc = f"{100 * accuracy:.1f} %" if accuracy is not None else "sin métricas"
                origin = f" | exportación #{export_id}" if export_id else ""
                print(f"  #{rid} {created:%Y-%m-%d %H:%M} {kind:<8} modelo {model_id or '?'} | acierto {acc}"
                      f"{f' sobre {n_val:,} pos.' if n_val else ''}{origin}")
            _compare_runs(conn, [r[0] for r in runs[:3] if r[5] is not None])


def _compare_runs(conn, run_ids):
    """Tabla de acierto por cubo de Elo de los últimos entrenamientos, para compararlos."""
    if len(run_ids) < 1:
        return
    rows = conn.execute(
        "SELECT run_id, elo_bucket, accuracy FROM run_accuracy WHERE run_id = ANY(%s)", (run_ids,)).fetchall()
    table = {}
    for run_id, bucket, accuracy in rows:
        table.setdefault(int(bucket), {})[run_id] = accuracy
    if not table:
        return
    print("\n  Acierto por Elo  " + "".join(f"{'#' + str(r):>9}" for r in run_ids))
    for bucket in sorted(table):
        cells = "".join(f"{100 * table[bucket][r]:8.1f}%" if r in table[bucket] else f"{'-':>9}" for r in run_ids)
        print(f"  {bucket_label(bucket):>15}{cells}")


def main(argv=None):
    parser = argparse.ArgumentParser(prog="main_ai.py db", description="Base de datos PostgreSQL de Ajedrez IA")
    sub = parser.add_subparsers(dest="command", required=True)

    p = sub.add_parser("setup", help="Crea usuario, base de datos y tablas (lee .env)")
    p.add_argument("--admin-url", default=None, help="Conexión de administrador (por defecto POSTGRES_ADMIN_URL)")
    p.add_argument("--no-test-db", action="store_true", help="No crear la base de pruebas <base>_test")
    p.set_defaults(fn=cmd_setup)

    p = sub.add_parser("migrate", help="Importa games_data/ (partidas JSON y perfiles)")
    p.add_argument("--games-dir", default="games_data")
    p.set_defaults(fn=cmd_migrate)

    p = sub.add_parser("import-lichess", help="Añade partidas de Lichess al catálogo")
    p.add_argument("--input", required=True, nargs="+", help="Rutas o URLs .pgn / .pgn.zst (se aceptan varias)")
    p.add_argument("--per-bucket-games", type=int, default=20_000,
                   help="Máx. partidas de entrenamiento por cubo de Elo en el catálogo (por jugador)")
    p.add_argument("--max-games", type=int, default=0, help="Máx. partidas leídas de cada archivo (0 = todas)")
    p.set_defaults(fn=cmd_import_lichess)

    p = sub.add_parser("export", help="Shards de entrenamiento desde el catálogo")
    p.add_argument("--out", required=True, help="Carpeta nueva para los shards (p. ej. data/shards_db)")
    p.add_argument("--per-bucket", type=int, default=600_000, help="Máx. posiciones por cubo de Elo")
    p.add_argument("--speeds", default=None, help="Ritmos separados por comas: blitz,rapid,classical")
    p.add_argument("--date-from", default=None, help="AAAA-MM-DD")
    p.add_argument("--date-to", default=None, help="AAAA-MM-DD")
    p.add_argument("--min-elo", type=int, default=None)
    p.add_argument("--max-elo", type=int, default=None)
    p.add_argument("--exclude-used", action="store_true", help="Omitir partidas usadas en exportaciones anteriores")
    p.add_argument("--no-local", action="store_true", help="No incluir las partidas del juego 3D")
    p.add_argument("--local-repeat", type=int, default=1, help="Veces que se repite cada jugada local")
    p.add_argument("--min-clock", type=float, default=30.0)
    p.add_argument("--shard-size", type=int, default=500_000)
    p.add_argument("--val-max", type=int, default=200_000)
    p.add_argument("--seed", type=int, default=0)
    p.set_defaults(fn=cmd_export)

    p = sub.add_parser("import-run", help="Registra un modelo entrenado (p. ej. descargado de Colab)")
    p.add_argument("--model", required=True)
    p.add_argument("--export-id", type=int, default=None, help="Exportación con la que se entrenó")
    p.set_defaults(fn=cmd_import_run)

    p = sub.add_parser("stats", help="Resumen de lo guardado")
    p.set_defaults(fn=cmd_stats)

    args = parser.parse_args(argv)
    args.fn(args)


if __name__ == "__main__":
    main()
