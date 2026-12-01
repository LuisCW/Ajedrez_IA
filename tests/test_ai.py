"""Pruebas de la codificación, el modelo, el preprocesado y el servidor (sin red ni modelo entrenado)."""

import io
import os
import sys

import chess
import numpy as np
import pytest
import torch

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from ai_chess import dataset, encoding, lichess_data
from ai_chess.elo_estimator import posterior_elo
from ai_chess.engine import LEVELS, ChessEngine
from ai_chess.model import HumanChessNet, load_model, save_model
from ai_chess.server import AIServer
from ai_chess.train import compute_loss, evaluate

SAMPLE_PGN = """[Event "Rated Blitz game"]
[Site "https://lichess.org/abc"]
[White "a"]
[Black "b"]
[Result "1-0"]
[WhiteElo "1510"]
[BlackElo "1890"]
[Termination "Normal"]

1. e4 { [%clk 0:05:00] } 1... e5 { [%clk 0:05:00] } 2. Nf3 { [%clk 0:04:58] } 2... Nc6 { [%clk 0:04:57] } 3. Bc4 { [%clk 0:04:55] } 3... Nf6 { [%clk 0:04:50] } 4. Ng5 { [%clk 0:04:40] } 4... d5 { [%clk 0:04:30] } 5. exd5 { [%clk 0:04:20] } 5... Nxd5 { [%clk 0:00:20] } 6. Nxf7 { [%clk 0:04:00] } 1-0

[Event "Rated Bullet game"]
[Result "0-1"]
[WhiteElo "1500"]
[BlackElo "1500"]
[Termination "Normal"]

1. e4 e5 0-1

[Event "Rated Classical game"]
[Result "1/2-1/2"]
[WhiteElo "?"]
[BlackElo "1500"]

1. d4 d5 1/2-1/2
"""


def planes_of(board, last=None):
    return encoding.board_planes(board, last)[0].numpy()


def test_start_position_planes():
    planes = planes_of(chess.Board())
    assert planes.shape == (encoding.NUM_PLANES, 8, 8)
    assert planes[0, 1].sum() == 8          # peones propios en la segunda fila
    assert planes[6, 6].sum() == 8          # peones rivales en la séptima
    assert planes[5, 0, 4] == 1             # rey propio en e1
    assert planes[12:16].min() == 1         # los cuatro enroques
    assert planes[16:19].sum() == 0         # sin al paso ni última jugada
    assert planes[19].min() == 1


def test_black_sees_mirrored_board():
    """La posición tras 1.e4 e5 vista por blancas debe ser igual a su espejo visto por negras."""
    board = chess.Board()
    for san in ("e4", "e5", "Nf3"):
        board.push_san(san)
    mirrored = board.mirror()
    last = board.peek()
    mirrored_last = chess.Move(chess.square_mirror(last.from_square), chess.square_mirror(last.to_square))
    assert np.array_equal(planes_of(board), planes_of(mirrored, mirrored_last))

    move = board.parse_san("Nc6")
    mirrored_move = chess.Move(chess.square_mirror(move.from_square), chess.square_mirror(move.to_square))
    assert encoding.move_to_index(move, board.turn) == encoding.move_to_index(mirrored_move, mirrored.turn)


def test_en_passant_and_castling_planes():
    board = chess.Board("r3k2r/8/8/3pP3/8/8/8/R3K2R w Kq d6 0 1")
    planes = planes_of(board)
    assert planes[12].max() == 1 and planes[13].max() == 0   # propio: solo corto
    assert planes[14].max() == 0 and planes[15].max() == 1   # rival: solo largo
    assert planes[16, 5, 3] == 1 and planes[16].sum() == 1   # al paso en d6


def test_move_index_roundtrip():
    for fen in (chess.STARTING_FEN, "r3k2r/pPpp1ppp/8/4p3/8/8/PPP1PPpP/R3K2R b KQkq - 0 1"):
        board = chess.Board(fen)
        for move in board.legal_moves:
            index = encoding.move_to_index(move, board.turn)
            assert 0 <= index < encoding.POLICY_SIZE
            assert encoding.index_to_squares(index, board.turn) == (move.from_square, move.to_square)


def test_java_coordinates():
    assert encoding.java_to_square(6, 4) == chess.E2
    assert encoding.java_to_square(0, 0) == chess.A8
    assert encoding.square_to_java(chess.E4) == [4, 4]
    for square in chess.SQUARES:
        assert encoding.java_to_square(*encoding.square_to_java(square)) == square


def test_elo_buckets():
    assert encoding.elo_to_bucket(500) == 0
    assert encoding.elo_to_bucket(800) == 1
    assert encoding.elo_to_bucket(1550) == 8
    assert encoding.elo_to_bucket(3000) == encoding.NUM_ELO_BUCKETS - 1
    for bucket in range(encoding.NUM_ELO_BUCKETS):
        assert encoding.elo_to_bucket(encoding.bucket_to_elo(bucket)) == bucket


def test_posterior_elo_follows_evidence():
    likelihood = np.zeros(encoding.NUM_ELO_BUCKETS)
    likelihood[3] = 30.0
    elo, posterior = posterior_elo(likelihood)
    assert posterior.argmax() == 3 and abs(elo - encoding.bucket_to_elo(3)) < 60
    assert abs(posterior_elo(np.zeros(encoding.NUM_ELO_BUCKETS))[0] - 1500) < 100


def test_model_shapes_and_save(tmp_path):
    model = HumanChessNet({"channels": 16, "blocks": 1}).eval()
    planes = torch.cat([encoding.board_planes(chess.Board())] * 3)
    elo = torch.tensor([0, 5, encoding.CUSTOM_ELO_INDEX])
    policy, promo, value = model(planes, elo, elo)
    assert policy.shape == (3, 4096) and promo.shape == (3, 4) and value.shape == (3, 3)

    path = str(tmp_path / "m.pt")
    save_model(model, path, model_id="x")
    loaded, meta = load_model(path)
    assert meta["model_id"] == "x"
    assert torch.allclose(loaded(planes, elo, elo)[0], policy)


def test_policy_index_layout():
    """El logit [origen*64+destino] debe salir del plano `destino` en la casilla `origen`."""
    model = HumanChessNet({"channels": 16, "blocks": 1}).eval()
    captured = {}
    model.policy_head.register_forward_hook(lambda m, i, o: captured.setdefault("raw", o))
    planes = encoding.board_planes(chess.Board())
    elo = torch.tensor([4])
    policy, _, _ = model(planes, elo, elo)
    raw = captured["raw"][0]  # [destino, fila, columna]
    from_sq, to_sq = chess.E2, chess.E4
    assert torch.isclose(policy[0, from_sq * 64 + to_sq], raw[to_sq, chess.square_rank(from_sq), chess.square_file(from_sq)])


def test_lichess_filters_and_positions(tmp_path):
    games = list(lichess_data.iter_raw_games(io.StringIO(SAMPLE_PGN)))
    assert len(games) == 3
    assert lichess_data.accept_headers(games[0][0]) == (1510, 1890, 1)
    assert lichess_data.accept_headers(games[1][0]) is None   # bullet
    assert lichess_data.accept_headers(games[2][0]) is None   # sin Elo

    positions = [(b.fen(), m.uci()) for b, m, _ in lichess_data.iter_game_positions(games[0][1])]
    assert len(positions) == 10                               # 11 jugadas, una con 20 s de reloj
    assert positions[0] == (chess.STARTING_FEN, "e2e4")

    pgn_path = tmp_path / "sample.pgn"
    pgn_path.write_text(SAMPLE_PGN, encoding="utf-8")
    stats = lichess_data.prepare(str(pgn_path), str(tmp_path / "shards"), val_every=0)
    assert stats["accepted"] == 1 and stats["train"] == 10

    arrays = dataset.load_arrays(dataset.list_shards(str(tmp_path / "shards"), "train")[0])
    white = arrays["elo_self"] == encoding.elo_to_bucket(1510)
    assert white.sum() == 6
    assert (arrays["result"][white] == dataset.RESULT_WIN).all()
    assert (arrays["result"][~white] == dataset.RESULT_LOSS).all()
    assert (arrays["elo_opp"][white] == encoding.elo_to_bucket(1890)).all()


def test_training_step_reduces_loss():
    torch.manual_seed(0)
    board = chess.Board()
    arrays = dataset.empty_arrays(8)
    for i, san in enumerate(("e4", "e5", "Nf3", "Nc6", "Bb5", "a6", "Ba4", "Nf6")):
        move = board.parse_san(san)
        dataset.write_position(arrays, i, board, move, 8, 8, dataset.RESULT_DRAW)
        board.push(move)
    model = HumanChessNet({"channels": 16, "blocks": 1}).train()
    optimizer = torch.optim.Adam(model.parameters(), lr=1e-2)
    batch = dataset.to_tensors(arrays)
    first = None
    for _ in range(40):
        loss, _ = compute_loss(model, batch)
        first = first if first is not None else loss.item()
        optimizer.zero_grad()
        loss.backward()
        optimizer.step()
    assert loss.item() < first * 0.5
    assert evaluate(model, arrays)["accuracy"] > 0.8


def test_train_time_limit_and_resume(tmp_path, monkeypatch):
    """Con --max-minutes se detiene guardando, y relanzar continúa desde la mitad del shard."""
    from ai_chess import train as train_module

    monkeypatch.setenv("DATABASE_URL", "")   # no registrar este entrenamiento en PostgreSQL

    board = chess.Board()
    arrays = dataset.empty_arrays(64)
    for i in range(64):
        move = list(board.legal_moves)[i % 5]
        dataset.write_position(arrays, i, board, move, i % 18, 8, dataset.RESULT_DRAW)
    shards = tmp_path / "shards"
    dataset.save_arrays(str(shards / "train_0000.npz"), arrays)
    dataset.save_arrays(str(shards / "val_0000.npz"), dataset.take(arrays, slice(0, 16)))
    out = str(tmp_path / "model.pt")

    first = train_module.train(str(shards), out, epochs=1, batch_size=8, channels=8, blocks=1,
                               max_minutes=1e-9, log_every=1000)
    assert first["steps"] == 1
    state = torch.load(str(tmp_path / "model.checkpoint.pt"), weights_only=True)["train_state"]
    assert state["offset"] == 8 and state["shard"] == 0

    second = train_module.train(str(shards), out, epochs=1, batch_size=8, channels=8, blocks=1, log_every=1000)
    assert second["steps"] == 8          # 64 posiciones / 8 por lote: retoma sin repetir el primer lote
    assert second["metrics"]["n"] == 16


@pytest.fixture
def server(tmp_path):
    return AIServer(models_dir=str(tmp_path / "models"), games_dir=str(tmp_path / "games"),
                    replay_path=str(tmp_path / "replay.npz"), use_db=False)


def java_moves(board):
    return [{"from": encoding.square_to_java(m.from_square), "to": encoding.square_to_java(m.to_square)}
            for m in board.legal_moves]


def test_engine_moves_are_legal_for_every_level(tmp_path):
    engine = ChessEngine(str(tmp_path))
    for fen in (chess.STARTING_FEN,
                "r3k2r/pPpp1ppp/8/4p3/8/8/PPP1PPpP/R3K2R b KQkq - 0 1",
                "6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1"):
        board = chess.Board(fen)
        for level in LEVELS:
            assert engine.choose_move(board, level).move in board.legal_moves


def test_search_finds_mate_in_one(tmp_path):
    engine = ChessEngine(str(tmp_path))
    board = chess.Board("6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1")
    assert engine.choose_move(board, "extreme").move.uci() == "a1a8"


def test_server_full_game_and_learning(server):
    """Partida completa por el protocolo del juego: la IA lleva negras y el 'humano' juega al azar."""
    rng = np.random.default_rng(0)
    assert server.handle({"command": "ping"})["status"] == "ok"
    server.handle({"command": "start_game", "player_white": "Luis", "player_black": "IA (Medio)",
                   "difficulty": "medium"})
    board = chess.Board()
    for _ in range(30):
        if board.is_game_over():
            break
        moves = list(board.legal_moves)
        move = moves[rng.integers(len(moves))]
        row, col = encoding.square_to_java(move.from_square)
        response = server.handle({
            "command": "record_move", "board_state": board.fen(), "from": [row, col],
            "to": encoding.square_to_java(move.to_square), "color": "white",
            "promotion": encoding.PROMO_JAVA_NAMES.get(move.promotion)})
        assert response["status"] == "ok", response
        board.push(move)
        if board.is_game_over():
            break

        response = server.handle({"command": "get_move", "board_state": board.fen(),
                                  "legal_moves": java_moves(board), "difficulty": "medium"})
        assert response["status"] == "ok", response
        reply = chess.Move.from_uci(response["uci"])
        assert reply in board.legal_moves
        assert response["move"]["from"] == encoding.square_to_java(reply.from_square)
        board.push(reply)

    session = server.session
    assert session.consistent and same_board(session.board, board)
    # La IA sin entrenar juega al azar: a veces hay mate pronto, así que se cuenta lo realmente jugado
    assert sum(r["human"] for r in session.records) == (len(board.move_stack) + 1) // 2 >= 3

    assert server.handle({"command": "end_game", "result": "black"})["status"] == "ok"
    server.learner.wait_idle()
    saved = [f for f in os.listdir(server.learner.games_dir) if f.startswith("game_")]
    assert len(saved) == 1


def same_board(a, b):
    return a.fen() == b.fen()


def test_server_deduces_unreported_human_move(server):
    """Si el juego no notifica la jugada humana, el servidor la deduce del siguiente tablero."""
    server.handle({"command": "start_game", "player_white": "Luis", "player_black": "IA (Fácil)",
                   "difficulty": "easy"})
    board = chess.Board()
    board.push_san("e4")
    response = server.handle({"command": "get_move", "board_state": board.fen(), "legal_moves": java_moves(board)})
    assert response["status"] == "ok"
    records = server.session.records
    assert records[0]["uci"] == "e2e4" and records[0]["human"] and not records[1]["human"]


def test_server_accepts_placement_only_fen(server):
    response = server.handle({"command": "get_move", "is_white_turn": False,
                              "board_state": "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR"})
    assert response["status"] == "ok"
    assert response["move"]["from"][0] in (0, 1)   # mueve una pieza negra
