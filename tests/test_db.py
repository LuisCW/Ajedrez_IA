"""
Pruebas del registro en PostgreSQL. Usan la base de pruebas (TEST_DATABASE_URL o
DATABASE_URL con '_test' en el nombre, la crea 'python main_ai.py db setup') y la
vacían al empezar. Si no hay PostgreSQL configurado, se omiten.
"""

import json
import os
import random

import chess
import chess.pgn
import numpy as np
import pytest

psycopg = pytest.importorskip("psycopg")

from ai_chess import dataset, db as dbmod, lichess_catalog  # noqa: E402
from ai_chess.elo_estimator import PlayerProfiles  # noqa: E402

TABLES = ("run_accuracy, training_runs, dataset_export_games, dataset_exports, lichess_games, lichess_sources, "
          "learning_updates, elo_estimates, moves, games, players")


@pytest.fixture
def database(monkeypatch):
    url = dbmod.test_url()
    if not url:
        pytest.skip("PostgreSQL sin configurar (.env)")
    try:
        database = dbmod.Database(url)
        database.init_schema()
    except Exception as error:  # base de pruebas inexistente o servidor apagado
        pytest.skip(f"Base de pruebas no disponible: {error}")
    with database.connect() as conn:
        conn.execute(f"TRUNCATE {TABLES} RESTART IDENTITY CASCADE")
    monkeypatch.setenv("DATABASE_URL", url)
    return database


def random_records(plies=16, seed=0, human_color="white"):
    rng = random.Random(seed)
    board = chess.Board()
    records = []
    for _ in range(plies):
        moves = list(board.legal_moves)
        if not moves:
            break
        move = rng.choice(moves)
        color = "white" if board.turn == chess.WHITE else "black"
        last = board.peek().uci() if board.move_stack else None
        records.append({"fen": board.fen(), "uci": move.uci(), "last_uci": last, "color": color,
                        "human": color == human_color})
        board.push(move)
    return records


def snapshot(records, result="white", human="Ana"):
    return {"white": human, "black": "IA (Medio)", "result": result, "difficulty": "medium", "is_pvp": False,
            "humans": {"white": human}, "records": records, "consistent": True}


def write_lichess_pgn(path, games):
    """games: lista de (id, elo_blancas, elo_negras, evento, semilla)."""
    with open(path, "w", encoding="utf-8") as handle:
        for gid, white_elo, black_elo, event, seed in games:
            rng = random.Random(seed)
            game = chess.pgn.Game()
            game.headers.update({
                "Event": event, "Site": f"https://lichess.org/{gid}", "UTCDate": "2024.01.15",
                "White": "w", "Black": "b", "WhiteElo": str(white_elo), "BlackElo": str(black_elo),
                "TimeControl": "300+3", "Termination": "Normal", "ECO": "C20", "Opening": "Test",
            })
            board = chess.Board()
            node = game
            clock = 300
            for ply in range(24):
                moves = list(board.legal_moves)
                if not moves:
                    break
                move = rng.choice(moves)
                node = node.add_variation(move)
                clock = clock - 5 if ply % 2 else clock
                node.set_clock(20 if ply == 23 else clock)   # la última jugada con poco tiempo
                board.push(move)
            game.headers["Result"] = board.result(claim_draw=True) if board.is_game_over() else "1-0"
            print(game, file=handle, end="\n\n")


# --------------------------------------------------------------------------


def test_schema_is_idempotent(database):
    database.init_schema()
    database.init_schema()
    with database.connect() as conn:
        assert conn.execute("SELECT max(version) FROM schema_version").fetchone()[0] == 1


def test_record_game_and_profiles(database, tmp_path):
    records = random_records()
    game_id = database.record_game(snapshot(records), "1. e4 *", {"Ana": {"elo": 1430, "game_elo": 1380}},
                                   json_file="game_x.json")
    assert game_id is not None
    assert database.record_game(snapshot(records), "", json_file="game_x.json") is None  # ya importada

    with database.connect() as conn:
        n_moves, n_human = conn.execute(
            "SELECT count(*), count(*) FILTER (WHERE is_human) FROM moves WHERE game_id = %s",
            (game_id,)).fetchone()
        estimate = conn.execute("SELECT game_elo, elo_after FROM elo_estimates").fetchone()
    assert n_moves == len(records)
    assert n_human == sum(r["human"] for r in records)
    assert estimate == (1380, 1430)

    profiles = PlayerProfiles(str(tmp_path / "profiles.json"), db=database)
    likelihood = np.linspace(-30, -20, 18)
    profile = profiles.update("Ana", likelihood, moves=8, difficulty="medium")
    stored = database.load_profiles()["Ana"]
    assert stored["elo"] == profile["elo"] and stored["games"] == 1
    assert len(stored["log_likelihood"]) == 18

    # Un perfil nuevo lee de la base aunque no exista el JSON
    fresh = PlayerProfiles(str(tmp_path / "otro.json"), db=database)
    assert fresh.get_elo("Ana") == profile["elo"]


def test_online_learner_records_game(database, tmp_path):
    from ai_chess.engine import ChessEngine
    from ai_chess.online_learner import OnlineLearner

    engine = ChessEngine(str(tmp_path / "models"))
    profiles = PlayerProfiles(str(tmp_path / "games" / "player_profiles.json"), db=database)
    learner = OnlineLearner(engine, profiles, str(tmp_path / "games"), str(tmp_path / "replay.npz"), db=database)
    report = learner.process_game(snapshot(random_records(seed=3)))
    assert report["game_id"] is not None
    assert os.path.exists(report["saved"])
    with database.connect() as conn:
        json_file, plies = conn.execute("SELECT json_file, total_plies FROM games").fetchone()
    assert json_file == os.path.basename(report["saved"]) and plies == 16


def test_migrate_files(database, tmp_path):
    games_dir = tmp_path / "games_data"
    games_dir.mkdir()
    records = random_records(seed=5)
    with open(games_dir / "game_20260101_120000_000.json", "w", encoding="utf-8") as handle:
        json.dump({"metadata": {"date": "2026-01-01T12:00:00", "player_white": "Ana", "player_black": "IA (Fácil)",
                                "result": "black", "difficulty": "easy", "is_pvp": False,
                                "humans": {"white": "Ana"}, "estimated_elo": {"Ana": {"elo": 1200, "game_elo": 1150}}},
                   "pgn": "*", "moves": records}, handle)
    with open(games_dir / "player_profiles.json", "w", encoding="utf-8") as handle:
        json.dump({"Ana": {"games": 1, "elo": 1200, "log_likelihood": [0.0] * 18, "history": []}}, handle)

    first = dbmod.migrate_files(database, str(games_dir))
    second = dbmod.migrate_files(database, str(games_dir))
    assert first["games"] == 1 and first["players"] == 1
    assert second["games"] == 0 and second["skipped"] == 1
    assert database.load_profiles()["Ana"]["elo"] == 1200


def test_lichess_import_and_export(database, tmp_path, monkeypatch):
    monkeypatch.setattr(lichess_catalog, "VAL_EVERY", 4)
    games = [(f"g{i:05d}", 900 + 100 * (i % 12), 950 + 100 * (i % 10), "Rated Blitz game", i) for i in range(40)]
    games.append(("bullet01", 1500, 1500, "Rated Bullet game", 99))      # se descarta (bullet)
    pgn_path = tmp_path / "lichess.pgn"
    write_lichess_pgn(pgn_path, games)

    result = lichess_catalog.import_games(database, str(pgn_path), per_bucket_games=1000, report_every=0)
    assert result["added"] == 40
    again = lichess_catalog.import_games(database, str(pgn_path), per_bucket_games=1000, report_every=0)
    assert again["added"] == 0 and again["duplicates"] == 40

    with database.connect() as conn:
        row = conn.execute("SELECT plies, clocks, speed, base_seconds, split FROM lichess_games "
                           "WHERE lichess_id = 'g00000'").fetchone()
        n_val = conn.execute("SELECT count(*) FROM lichess_games WHERE split = 'v'").fetchone()[0]
    assert row[0] == 24 and row[1][-1] == 20 and row[2] == "blitz" and row[3] == 300
    assert 0 < n_val < 40

    # Partida local para comprobar que se mezcla en la exportación
    records = random_records(seed=7)
    database.record_game(snapshot(records, result="draw"), "*")

    out = tmp_path / "shards_db"
    info = lichess_catalog.export_shards(database, str(out), per_bucket=10_000, shard_size=10_000, val_max=10_000)
    train = dataset.concat([dataset.load_arrays(p) for p in dataset.list_shards(str(out), "train")])
    val = dataset.concat([dataset.load_arrays(p) for p in dataset.list_shards(str(out), "val")])
    local = sum(r["human"] for r in records)
    # 24 jugadas por partida, la última no cuenta (reloj < 30 s)
    assert dataset.size(train) == (40 - n_val) * 23 + local
    assert dataset.size(val) == n_val * 23
    assert info["local_positions"] == local
    assert lichess_catalog.read_export_id(str(out)) == info["export_id"]

    with database.connect() as conn:
        used = conn.execute("SELECT count(*) FROM dataset_export_games WHERE export_id = %s",
                            (info["export_id"],)).fetchone()[0]
    assert used == 40

    # Con --exclude-used no queda nada nuevo de Lichess
    again = lichess_catalog.export_shards(database, str(tmp_path / "otra"), filters={"exclude_used": True},
                                          include_local=False)
    assert again["lichess_games"] == 0

    with pytest.raises(FileExistsError):
        lichess_catalog.export_shards(database, str(out))


def test_record_run_and_stats(database, capsys):
    from ai_chess import db_cli

    metrics = {"accuracy": 0.42, "n": 1000, "per_bucket": [None, 0.3, 0.4] + [None] * 15}
    run_id = database.record_run("train", metrics, model_id="abc", steps=10, positions=100)
    with database.connect() as conn:
        rows = conn.execute("SELECT elo_bucket, accuracy FROM run_accuracy WHERE run_id = %s ORDER BY elo_bucket",
                            (run_id,)).fetchall()
    assert [(b, round(a, 2)) for b, a in rows] == [(1, 0.3), (2, 0.4)]

    db_cli.main(["stats"])
    out = capsys.readouterr().out
    assert "Últimos entrenamientos" in out and "42.0 %" in out
