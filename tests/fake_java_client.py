"""
Simula al juego Java: juega partidas completas contra el servidor de IA por socket
y comprueba que todas las jugadas devueltas son legales.

Uso (con el servidor ya iniciado: python main_ai.py server):
    python tests/fake_java_client.py [nivel ...] [--moves N] [--player Nombre] [--port 5555]

El "humano" juega al azar, así que el Elo que se le estime será muy bajo.
"""

import json
import os
import random
import socket
import sys
import time

import chess

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from ai_chess.encoding import JAVA_NAME_TO_PROMO, PROMO_JAVA_NAMES, java_to_square, square_to_java

LEVELS = ["easy", "medium", "hard", "very_hard", "legendary", "extreme", "custom"]


class Client:
    def __init__(self, host="127.0.0.1", port=5555):
        self.socket = socket.create_connection((host, port), timeout=120)
        self.reader = self.socket.makefile("r", encoding="utf-8")

    def send(self, **request):
        self.socket.sendall((json.dumps(request) + "\n").encode("utf-8"))
        response = json.loads(self.reader.readline())
        assert response["status"] == "ok", f"{request.get('command')}: {response}"
        return response


def java_moves(board):
    return [{"from": square_to_java(m.from_square), "to": square_to_java(m.to_square)} for m in board.legal_moves]


def play(client, level, player, max_moves, rng):
    client.send(command="start_game", player_white=player, player_black=f"IA ({level})", difficulty=level)
    board = chess.Board()
    slowest = 0.0
    while not board.is_game_over() and board.fullmove_number <= max_moves:
        move = rng.choice(list(board.legal_moves))
        client.send(command="record_move", board_state=board.fen(), color="white",
                    **{"from": square_to_java(move.from_square)}, to=square_to_java(move.to_square),
                    promotion=PROMO_JAVA_NAMES.get(move.promotion))
        board.push(move)
        if board.is_game_over():
            break

        started = time.time()
        response = client.send(command="get_move", board_state=board.fen(), legal_moves=java_moves(board),
                               difficulty=level)
        slowest = max(slowest, time.time() - started)
        reply = chess.Move(java_to_square(*response["move"]["from"]), java_to_square(*response["move"]["to"]),
                           JAVA_NAME_TO_PROMO.get(response.get("promotion") or ""))
        assert reply in board.legal_moves, f"Jugada ilegal {reply.uci()} en {board.fen()}"
        board.push(reply)

    outcome = board.outcome()
    result = "draw" if outcome is None or outcome.winner is None else ("white" if outcome.winner else "black")
    ended = client.send(command="end_game", result=result, difficulty=level)
    print(f"{level:<10} {len(board.move_stack):>3} jugadas | resultado {result:<5} | "
          f"jugada más lenta {slowest:.2f} s | Elo estimado previo: {ended.get('player_elo')}")


def main():
    args = sys.argv[1:]
    max_moves = int(args[args.index("--moves") + 1]) if "--moves" in args else 40
    player = args[args.index("--player") + 1] if "--player" in args else "Prueba"
    port = int(args[args.index("--port") + 1]) if "--port" in args else 5555
    levels = [a for a in args if a in LEVELS] or LEVELS
    client = Client(port=port)
    print("Servidor:", client.send(command="ping"))
    rng = random.Random(0)
    for level in levels:
        play(client, level, player, max_moves, rng)
    print("OK: todas las jugadas fueron legales")


if __name__ == "__main__":
    main()
