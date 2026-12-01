"""
IA de ajedrez que juega como un humano por niveles (PyTorch).

Uso:
    python main_ai.py server                 Inicia el servidor para el juego Java (puerto 5555)
    python main_ai.py server --no-learning   Igual, pero sin aprender de las partidas
    python main_ai.py prepare-data --input <.pgn.zst o URL> [--out data/shards] [--per-bucket N] [--max-games N]
    python main_ai.py replay [--shards data/shards] [--out data/replay.npz] [--n 200000]
    python main_ai.py train [--shards data/shards] [--out models/chess_human_base.pt] [--epochs 3] ...
    python main_ai.py evaluate [--shards data/shards]    Acierto de la jugada humana por Elo
    python main_ai.py stats                  Modelo activo, niveles y perfiles de jugadores
    python main_ai.py server --no-db         Servidor sin PostgreSQL (solo archivos de games_data/)

Base de datos PostgreSQL (opcional, configurada en .env):
    python main_ai.py db setup               Crea usuario, base de datos y tablas
    python main_ai.py db migrate             Importa las partidas y perfiles de games_data/
    python main_ai.py db import-lichess --input <.pgn.zst o URL> [...]   Catálogo de Lichess
    python main_ai.py db export --out data/shards_db [--per-bucket N] [--exclude-used] ...
    python main_ai.py db import-run --model models/chess_human_base.pt   Registra un modelo de Colab
    python main_ai.py db stats               Resumen de lo guardado

El entrenamiento grande está pensado para GPU: ver notebooks/entrenar_lichess_colab.ipynb
"""

import os
import sys

ROOT = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, ROOT)
os.chdir(ROOT)

for _stream in (sys.stdout, sys.stderr):
    try:
        _stream.reconfigure(encoding="utf-8", errors="replace")
    except (AttributeError, ValueError):
        pass


def cmd_server(args):
    from ai_chess.server import start_server

    start_server(learning="--no-learning" not in args, use_db="--no-db" not in args)


def cmd_prepare_data(args):
    from ai_chess import lichess_data

    lichess_data.main(["prepare", *args])


def cmd_replay(args):
    from ai_chess import lichess_data

    lichess_data.main(["replay", *args])


def cmd_train(args):
    from ai_chess import train

    train.main(args)


def cmd_evaluate(args):
    from ai_chess import dataset
    from ai_chess.engine import ChessEngine
    from ai_chess.train import evaluate, print_accuracy_table

    shards_dir = args[args.index("--shards") + 1] if "--shards" in args else os.path.join("data", "shards")
    shards = dataset.list_shards(shards_dir, "val")
    if not shards:
        print(f"No hay shards val_*.npz en {shards_dir}")
        return
    engine = ChessEngine()
    print(f"Modelo: {engine.source}")
    metrics = evaluate(engine.model, dataset.concat([dataset.load_arrays(p) for p in shards]))
    print_accuracy_table(metrics)

    from ai_chess.db import Database, database_url, safe_call
    from ai_chess.lichess_catalog import read_export_id

    db = Database.from_env() if database_url() else None
    if db is not None:
        run_id = safe_call(db, "registrar la evaluación", db.record_run, "evaluate", metrics,
                           model_id=engine.base_id, model_path=engine.source,
                           export_id=read_export_id(shards_dir), params={"shards": os.path.abspath(shards_dir)})
        if run_id:
            print(f"Evaluación registrada en PostgreSQL (#{run_id})")


def cmd_stats(args):
    import json

    from ai_chess.engine import ChessEngine, describe_levels
    from ai_chess.model import count_parameters

    engine = ChessEngine()
    print(f"Modelo activo : {engine.source} ({count_parameters(engine.model):,} parámetros)")
    print(f"Entrenado     : {'sí' if engine.trained else 'NO (falta models/chess_human_base.pt)'}")
    print(f"Buffer Lichess: {'sí' if os.path.exists(os.path.join('data', 'replay.npz')) else 'no (data/replay.npz)'}")
    print("\nNiveles:")
    print(describe_levels())

    profiles_path = os.path.join("games_data", "player_profiles.json")
    if os.path.exists(profiles_path):
        with open(profiles_path, "r", encoding="utf-8") as handle:
            profiles = json.load(handle)
        print("\nJugadores:")
        for name, profile in profiles.items():
            print(f"  {name}: Elo estimado {profile['elo']} ({profile['games']} partidas)")
    games_dir = "games_data"
    if os.path.isdir(games_dir):
        games = [f for f in os.listdir(games_dir) if f.startswith("game_") and f.endswith(".json")]
        print(f"\nPartidas guardadas: {len(games)}")

    from ai_chess.db import database_url

    if database_url():
        print("\nPostgreSQL configurado: más detalle con  python main_ai.py db stats")
    else:
        print("\nPostgreSQL sin configurar (opcional): copia .env.example a .env y ejecuta  python main_ai.py db setup")


def cmd_db(args):
    from ai_chess import db_cli

    db_cli.main(args)


COMMANDS = {
    "server": cmd_server,
    "prepare-data": cmd_prepare_data,
    "replay": cmd_replay,
    "train": cmd_train,
    "evaluate": cmd_evaluate,
    "stats": cmd_stats,
    "db": cmd_db,
}


def main():
    if len(sys.argv) < 2 or sys.argv[1].lower() not in COMMANDS:
        print(__doc__)
        return
    COMMANDS[sys.argv[1].lower()](sys.argv[2:])


if __name__ == "__main__":
    main()
