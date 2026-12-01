"""
Servidor de IA para el juego Java (socket TCP, un JSON por línea).

Comandos:
    ping
    start_game        {player_white, player_black, difficulty, is_pvp?}
    get_move          {board_state: FEN, legal_moves: [{from:[f,c], to:[f,c]}], difficulty}
    record_move       {board_state: FEN antes de mover, from, to, promotion?, color}
    end_game          {result: white|black|draw|abandoned, difficulty?, is_pvp?}
    change_difficulty {difficulty}
    evaluate_position {board_state}

Coordenadas del juego: fila 0 = fila 8 del tablero, columna 0 = columna 'a'.
"""

from __future__ import annotations

import json
import logging
import os
import socket
import threading

import chess

from .db import Database, is_ai_name, safe_call
from .elo_estimator import PlayerProfiles
from .encoding import JAVA_NAME_TO_PROMO, PROMO_JAVA_NAMES, java_to_square, square_to_java
from .engine import DEFAULT_LEVEL, LEVELS, ChessEngine, get_level
from .online_learner import OnlineLearner

log = logging.getLogger("ai_chess.server")


def same_position(a: chess.Board, b: chess.Board) -> bool:
    return a.turn == b.turn and a.board_fen() == b.board_fen()


def parse_board(text: str, is_white_turn=None) -> chess.Board:
    """Acepta un FEN completo o solo la colocación de piezas (clientes antiguos)."""
    text = (text or "").strip()
    if len(text.split()) == 1:
        turn = "b" if is_white_turn is False else "w"
        text = f"{text} {turn} - - 0 1"
    return chess.Board(text)


class GameSession:
    """Partida en curso: tablero propio + registro de jugadas."""

    def __init__(self, white="Jugador", black="IA", difficulty=DEFAULT_LEVEL, is_pvp=False):
        self.white, self.black = white, black
        self.difficulty = difficulty
        self.is_pvp = is_pvp
        self.board = chess.Board()
        self.records = []
        self.consistent = True
        self.humans = {
            color: name for color, name in (("white", white), ("black", black))
            if name and not is_ai_name(name)
        }

    @property
    def human_name(self):
        return next(iter(self.humans.values()), None)

    def last_move(self):
        return self.board.peek() if self.board.move_stack else None

    def push(self, move: chess.Move, human: bool) -> None:
        last = self.last_move()
        self.records.append({
            "fen": self.board.fen(),
            "uci": move.uci(),
            "last_uci": last.uci() if last else None,
            "color": "white" if self.board.turn == chess.WHITE else "black",
            "human": human,
        })
        self.board.push(move)

    def sync(self, board: chess.Board, human_moved: bool = True) -> None:
        """
        Alinea el tablero interno con el que envía el juego. Si falta exactamente
        una jugada (el juego no la notificó), se deduce y se registra.
        """
        if same_position(self.board, board):
            return
        for move in list(self.board.legal_moves):
            self.board.push(move)
            matches = same_position(self.board, board)
            self.board.pop()
            if matches:
                self.push(move, human_moved)
                return
        if self.records:
            self.consistent = False
        self.board = board.copy(stack=False)

    def snapshot(self, result: str) -> dict:
        return {
            "white": self.white, "black": self.black, "result": result, "difficulty": self.difficulty,
            "is_pvp": self.is_pvp, "humans": dict(self.humans), "records": list(self.records),
            "consistent": self.consistent,
        }


class AIServer:
    def __init__(self, host="127.0.0.1", port=5555, models_dir="models", games_dir="games_data",
                 replay_path=os.path.join("data", "replay.npz"), learning=True, use_db=True):
        self.host, self.port = host, port
        self.engine = ChessEngine(models_dir)
        self.db = Database.from_env() if use_db else None
        if self.db is not None:
            safe_call(self.db, "preparar las tablas", self.db.init_schema)
            log.info("Registro en PostgreSQL: %s", self.db.describe())
        self.profiles = PlayerProfiles(os.path.join(games_dir, "player_profiles.json"), db=self.db)
        self.learner = OnlineLearner(self.engine, self.profiles, games_dir, replay_path, enabled=learning,
                                     db=self.db)
        self.difficulty = DEFAULT_LEVEL
        self.session: GameSession | None = None
        self.lock = threading.Lock()
        self.running = False
        self.server_socket = None

    # ------------------------------------------------------------------
    # Red
    # ------------------------------------------------------------------

    def serve_forever(self):
        self.server_socket = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        self.server_socket.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        self.server_socket.bind((self.host, self.port))
        self.server_socket.listen(5)
        self.running = True
        log.info("Servidor de IA escuchando en %s:%d (modelo: %s)", self.host, self.port, self.engine.source)
        try:
            while self.running:
                try:
                    client, address = self.server_socket.accept()
                except OSError:
                    break
                threading.Thread(target=self._handle_client, args=(client, address), daemon=True).start()
        finally:
            self.stop()

    def stop(self):
        self.running = False
        if self.server_socket is not None:
            try:
                self.server_socket.close()
            except OSError:
                pass

    def _handle_client(self, client, address):
        log.info("Cliente conectado: %s", address)
        try:
            with client, client.makefile("r", encoding="utf-8") as reader:
                for line in reader:
                    line = line.strip()
                    if not line:
                        continue
                    response = self.handle_line(line)
                    client.sendall((json.dumps(response) + "\n").encode("utf-8"))
        except OSError as error:
            log.info("Conexión cerrada (%s): %s", address, error)
        log.info("Cliente desconectado: %s", address)

    def handle_line(self, line: str) -> dict:
        try:
            request = json.loads(line)
        except ValueError as error:
            return {"status": "error", "message": f"JSON inválido: {error}"}
        return self.handle(request)

    # ------------------------------------------------------------------
    # Comandos
    # ------------------------------------------------------------------

    def handle(self, request: dict) -> dict:
        command = request.get("command")
        handler = getattr(self, f"_cmd_{command}", None)
        if handler is None:
            return {"status": "error", "message": f"Comando desconocido: {command}"}
        with self.lock:
            try:
                return handler(request)
            except Exception as error:
                log.exception("Error en %s", command)
                return {"status": "error", "message": f"{type(error).__name__}: {error}"}

    def _cmd_ping(self, request):
        return {"status": "ok", "message": "pong", "model": self.engine.source, "trained": self.engine.trained}

    def _cmd_change_difficulty(self, request):
        difficulty = request.get("difficulty", DEFAULT_LEVEL)
        if difficulty not in LEVELS:
            return {"status": "error", "message": f"Dificultad desconocida: {difficulty}"}
        self.difficulty = difficulty
        if self.session is not None:
            self.session.difficulty = difficulty
        level = get_level(difficulty)
        return {"status": "ok", "difficulty": difficulty, "message": f"Dificultad cambiada a: {level.name}",
                "config": {"name": level.name, "elo": level.elo, "temperature": level.temperature}}

    def _cmd_start_game(self, request):
        self._finish_session("abandoned")
        difficulty = request.get("difficulty", self.difficulty)
        if difficulty in LEVELS:
            self.difficulty = difficulty
        self.session = GameSession(request.get("player_white", "Jugador"), request.get("player_black", "IA"),
                                   self.difficulty, bool(request.get("is_pvp", False)))
        human = self.session.human_name
        log.info("Nueva partida: %s vs %s (%s)", self.session.white, self.session.black, self.difficulty)
        return {"status": "ok", "message": "Partida iniciada", "white": self.session.white,
                "black": self.session.black, "difficulty": self.difficulty,
                "player_elo": self.profiles.get_elo(human) if human else None}

    def _cmd_get_move(self, request):
        board = parse_board(request.get("board_state"), request.get("is_white_turn"))
        difficulty = request.get("difficulty", self.difficulty)
        if difficulty not in LEVELS:
            difficulty = DEFAULT_LEVEL
        self.difficulty = difficulty

        if self.session is None:
            self.session = GameSession(difficulty=difficulty)
        session = self.session
        session.difficulty = difficulty
        session.sync(board)

        candidates, verified = self._candidates(board, request.get("legal_moves") or [])
        if not candidates:
            return {"status": "error", "message": "No hay jugadas legales"}

        human = session.human_name
        options = {"opponent_elo": self.profiles.get_elo(human) if human else None}
        if difficulty == "custom" and human:
            options["self_vector"] = self.learner.custom_vector(human)
            if options["self_vector"] is None:
                options["self_elo"] = self.profiles.get_elo(human)

        choice = self.engine.choose_move(board, difficulty, session.last_move(), candidates,
                                         allow_search=verified, **options)
        move = choice.move
        if move in session.board.legal_moves:
            session.push(move, human=False)
        else:
            session.consistent = False

        evaluation = 2.0 * choice.expected_score - 1.0
        if board.turn == chess.BLACK:
            evaluation = -evaluation
        log.info("IA (%s) juega %s (p=%.2f)", difficulty, move.uci(), choice.probability)
        return {
            "status": "ok",
            "move": {"from": square_to_java(move.from_square), "to": square_to_java(move.to_square)},
            "promotion": PROMO_JAVA_NAMES.get(move.promotion),
            "uci": move.uci(),
            "evaluation": float(evaluation),
            "confidence": float(choice.probability),
            "difficulty": get_level(difficulty).name,
        }

    @staticmethod
    def _candidates(board: chess.Board, java_moves):
        """
        Jugadas permitidas = legales según python-chess ∩ las que el juego considera legales.
        Devuelve (jugadas, verificadas). Si no coinciden en nada se confía en el juego.
        """
        legal = list(board.legal_moves)
        pairs = set()
        for item in java_moves:
            try:
                pairs.add((java_to_square(*item["from"]), java_to_square(*item["to"])))
            except (KeyError, TypeError, ValueError):
                continue
        if not pairs:
            return legal, True
        both = [m for m in legal if (m.from_square, m.to_square) in pairs]
        if both:
            return both, True

        log.warning("Las jugadas del juego no coinciden con las legales de %s", board.fen())
        moves = []
        for from_sq, to_sq in sorted(pairs):
            piece = board.piece_at(from_sq)
            promotes = (piece is not None and piece.piece_type == chess.PAWN
                        and chess.square_rank(to_sq) in (0, 7))
            moves.append(chess.Move(from_sq, to_sq, chess.QUEEN if promotes else None))
        return moves, False

    def _cmd_record_move(self, request):
        board = parse_board(request.get("board_state"), request.get("color") != "black")
        from_sq = java_to_square(*request["from"])
        to_sq = java_to_square(*request["to"])
        promotion = JAVA_NAME_TO_PROMO.get((request.get("promotion") or "").lower())
        piece = board.piece_at(from_sq)
        if promotion is None and piece is not None and piece.piece_type == chess.PAWN \
                and chess.square_rank(to_sq) in (0, 7):
            promotion = chess.QUEEN
        move = chess.Move(from_sq, to_sq, promotion)

        if self.session is None:
            self.session = GameSession(difficulty=self.difficulty)
        session = self.session

        last = session.records[-1] if session.records else None
        if last and last["uci"] == move.uci() and same_position(chess.Board(last["fen"]), board):
            return {"status": "ok", "message": "Movimiento ya registrado"}

        session.sync(board, human_moved=False)
        if move not in session.board.legal_moves:
            session.consistent = False
            return {"status": "error", "message": f"Jugada ilegal: {move.uci()}"}
        session.push(move, human=True)
        return {"status": "ok", "message": "Movimiento registrado", "uci": move.uci()}

    def _cmd_end_game(self, request):
        result = request.get("result", "abandoned")
        if self.session is None:
            return {"status": "ok", "message": "No había partida activa", "result": result}
        if "is_pvp" in request:
            self.session.is_pvp = bool(request["is_pvp"])
        moves = len(self.session.records)
        human = self.session.human_name
        self._finish_session(result)
        return {"status": "ok", "message": "Partida finalizada; aprendiendo en segundo plano",
                "result": result, "moves": moves,
                "player_elo": self.profiles.get_elo(human) if human else None}

    def _cmd_evaluate_position(self, request):
        board = parse_board(request.get("board_state"), request.get("is_white_turn"))
        value = self.engine.evaluate(board, self.difficulty)
        if value > 0.5:
            text = "Ventaja clara para blancas"
        elif value > 0.2:
            text = "Ventaja ligera para blancas"
        elif value > -0.2:
            text = "Posición equilibrada"
        elif value > -0.5:
            text = "Ventaja ligera para negras"
        else:
            text = "Ventaja clara para negras"
        return {"status": "ok", "evaluation": float(value), "interpretation": text}

    def _cmd_shutdown(self, request):
        """El juego se cierra: se termina de aprender de las partidas pendientes y se sale."""
        self._finish_session("abandoned")

        def finish():
            self.learner.wait_idle()
            log.info("Servidor detenido a petición del juego")
            logging.shutdown()
            os._exit(0)

        threading.Thread(target=finish, name="shutdown", daemon=True).start()
        return {"status": "ok", "message": "Cerrando"}

    def _finish_session(self, result: str) -> None:
        session, self.session = self.session, None
        if session is not None and session.records:
            log.info("Partida terminada (%s, %d jugadas)", result, len(session.records))
            self.learner.submit(session.snapshot(result))


def configure_logging(log_dir: str = "logs") -> None:
    os.makedirs(log_dir, exist_ok=True)
    handlers = [logging.FileHandler(os.path.join(log_dir, "ai_server.log"), encoding="utf-8"),
                logging.StreamHandler()]
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s",
                        datefmt="%H:%M:%S", handlers=handlers)


def start_server(host="127.0.0.1", port=5555, **options):
    configure_logging()
    server = AIServer(host, port, **options)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        log.info("Deteniendo servidor...")
        server.stop()
