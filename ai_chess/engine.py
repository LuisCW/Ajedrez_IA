"""
Motor de juego: elige jugadas "como un humano" del nivel pedido.

La dificultad no es ruido aleatorio: a la red se le pide jugar como un jugador
de cierto Elo (y contra un rival de cierto Elo) y se muestrea de la distribución
de jugadas que predice. Los niveles más altos añaden una búsqueda corta guiada
por la propia red para no regalar material.
"""

from __future__ import annotations

import logging
import os
import threading
from dataclasses import dataclass

import chess
import numpy as np
import torch

from .encoding import (
    PROMO_TO_INDEX,
    bucket_to_elo,
    elo_to_bucket,
    encode_board,
    move_to_index,
    packed_to_tensors,
    planes_from_packed,
)
from .model import HumanChessNet, load_model, new_model_id

log = logging.getLogger("ai_chess.engine")

BASE_MODEL = "chess_human_base.pt"
ONLINE_MODEL = "chess_human_online.pt"


@dataclass(frozen=True)
class Level:
    name: str
    elo: int               # Elo que se le pide imitar a la red
    temperature: float     # <1 = más fiel a la jugada más probable
    min_ratio: float       # descarta jugadas con prob. < min_ratio * la mejor
    search_width: int = 0  # nº de candidatas que se comprueban con búsqueda (0 = sin búsqueda)
    search_depth: int = 0  # 1 = mi jugada; 2 = mi jugada + mejor respuesta rival


LEVELS = {
    "easy": Level("Fácil", 800, 1.0, 0.00),
    "medium": Level("Medio", 1200, 1.0, 0.02),
    "hard": Level("Difícil", 1600, 0.85, 0.05),
    "very_hard": Level("Muy Difícil", 2000, 0.6, 0.10),
    "legendary": Level("Legendario", 2300, 0.4, 0.10, search_width=5, search_depth=1),
    "extreme": Level("Extremo", 2500, 0.2, 0.10, search_width=8, search_depth=2),
    "custom": Level("Personalizado", 1500, 0.9, 0.02),
}
DEFAULT_LEVEL = "medium"


@dataclass
class MoveChoice:
    move: chess.Move
    probability: float      # prob. que la red daba a esta jugada para ese nivel
    expected_score: float   # resultado esperado para quien mueve, 0..1


def get_level(identifier: str) -> Level:
    return LEVELS.get(identifier, LEVELS[DEFAULT_LEVEL])


class ChessEngine:
    def __init__(self, models_dir: str = "models", device: str = "cpu"):
        self.models_dir = models_dir
        self.device = device
        self.lock = threading.RLock()
        self.rng = np.random.default_rng()
        self.model: HumanChessNet | None = None
        self.base_id: str | None = None
        self.source = "sin entrenar"
        self.trained = False
        # Acierto del modelo base sobre Lichess; referencia para aceptar o no lo aprendido en local
        self.baseline_accuracy: float | None = None
        self.load()

    # ------------------------------------------------------------------
    # Carga de pesos
    # ------------------------------------------------------------------

    @property
    def base_path(self):
        return os.path.join(self.models_dir, BASE_MODEL)

    @property
    def online_path(self):
        return os.path.join(self.models_dir, ONLINE_MODEL)

    def load(self) -> None:
        """
        Prioridad: pesos afinados con partidas locales (si derivan del modelo base
        actual) > modelo base de Lichess > red sin entrenar (solo para no fallar).
        """
        with self.lock:
            base_meta = None
            if os.path.exists(self.base_path):
                self.model, base_meta = load_model(self.base_path, self.device)
                self.base_id = base_meta.get("model_id")
                self.source, self.trained = BASE_MODEL, True

            if base_meta is not None and os.path.exists(self.online_path):
                try:
                    online, online_meta = load_model(self.online_path, self.device)
                    if online_meta.get("base_id") == self.base_id:
                        self.model, self.source = online, ONLINE_MODEL
                        self.baseline_accuracy = online_meta.get("baseline_accuracy")
                    else:
                        log.info("%s deriva de otro modelo base; se ignora", ONLINE_MODEL)
                except Exception as error:  # archivo corrupto: se sigue con el base
                    log.warning("No se pudo cargar %s: %s", ONLINE_MODEL, error)

            if self.model is None:
                log.warning("No existe %s: la IA jugará con una red SIN ENTRENAR. "
                            "Entrena con el notebook de Colab y copia el modelo a %s/",
                            BASE_MODEL, self.models_dir)
                self.model = HumanChessNet().to(self.device).eval()
                self.base_id = new_model_id()
            log.info("Modelo activo: %s", self.source)

    def replace_weights(self, state_dict: dict) -> None:
        with self.lock:
            self.model.load_state_dict(state_dict)
            self.model.eval()
            self.source = ONLINE_MODEL

    # ------------------------------------------------------------------
    # Inferencia
    # ------------------------------------------------------------------

    @torch.no_grad()
    def infer(self, positions, elo_self: int, elo_opp: int, self_vector=None):
        """
        positions: lista de (tablero, última_jugada).
        Devuelve (logits política [N,4096], prob. promoción [N,4], resultado esperado [N]) en numpy.
        """
        packed = [encode_board(board, last) for board, last in positions]
        bb, meta = packed_to_tensors(np.stack([p[0] for p in packed]), np.stack([p[1] for p in packed]),
                                     self.device)
        n = len(positions)
        e_self = torch.full((n,), int(elo_self), dtype=torch.long, device=self.device)
        e_opp = torch.full((n,), int(elo_opp), dtype=torch.long, device=self.device)
        vector = None
        if self_vector is not None:
            vector = torch.as_tensor(self_vector, dtype=torch.float32, device=self.device).expand(n, -1)
        with self.lock:
            policy, promo, value = self.model(planes_from_packed(bb, meta), e_self, e_opp, vector)
        value = torch.softmax(value, dim=1)
        expected = value[:, 2] + 0.5 * value[:, 1]
        return policy.cpu().numpy(), torch.softmax(promo, dim=1).cpu().numpy(), expected.cpu().numpy()

    @staticmethod
    def move_probabilities(board: chess.Board, moves, policy_row, promo_row,
                           temperature: float = 1.0, min_ratio: float = 0.0) -> np.ndarray:
        """Distribución sobre `moves` (lista de chess.Move) a partir de la salida de la red."""
        indices = np.array([move_to_index(m, board.turn) for m in moves])
        unique, inverse = np.unique(indices, return_inverse=True)
        logits = policy_row[unique].astype(np.float64) / max(temperature, 1e-3)
        logits -= logits.max()
        by_squares = np.exp(logits)
        by_squares /= by_squares.sum()

        probs = by_squares[inverse]
        # Las 4 promociones de un mismo origen-destino se reparten con la cabeza de promoción
        for i, move in enumerate(moves):
            if move.promotion:
                probs[i] *= promo_row[PROMO_TO_INDEX[move.promotion]]
        if min_ratio > 0:
            probs = np.where(probs >= min_ratio * probs.max(), probs, 0.0)
        return probs / probs.sum()

    # ------------------------------------------------------------------
    # Elección de jugada
    # ------------------------------------------------------------------

    def choose_move(self, board: chess.Board, level_id: str = DEFAULT_LEVEL, last_move: chess.Move | None = None,
                    candidates=None, opponent_elo: float | None = None, self_vector=None,
                    self_elo: float | None = None, allow_search: bool = True) -> MoveChoice:
        """
        candidates   : jugadas permitidas (por defecto todas las legales)
        opponent_elo : Elo estimado del humano (por defecto, el del nivel)
        self_vector  : embedding del jugador para el nivel Personalizado
        self_elo     : sustituye al Elo del nivel (Personalizado sin embedding propio)
        """
        level = get_level(level_id)
        moves = list(candidates) if candidates is not None else list(board.legal_moves)
        if not moves:
            raise ValueError("No hay jugadas legales")

        elo_self = elo_to_bucket(self_elo if self_elo is not None else level.elo)
        elo_opp = elo_to_bucket(opponent_elo if opponent_elo is not None else level.elo)

        policy, promo, expected = self.infer([(board, last_move)], elo_self, elo_opp, self_vector)
        probs = self.move_probabilities(board, moves, policy[0], promo[0], level.temperature, level.min_ratio)

        if allow_search and level.search_width > 0 and len(moves) > 1:
            return self._search(board, moves, probs, level, elo_self, elo_opp, self_vector)

        choice = int(self.rng.choice(len(moves), p=probs))
        return MoveChoice(moves[choice], float(probs[choice]), float(expected[0]))

    def evaluate(self, board: chess.Board, level_id: str = DEFAULT_LEVEL) -> float:
        """Evaluación de la posición para las blancas en [-1, 1]."""
        bucket = elo_to_bucket(get_level(level_id).elo)
        _, _, expected = self.infer([(board, None)], bucket, bucket)
        score = 2.0 * float(expected[0]) - 1.0
        return score if board.turn == chess.WHITE else -score

    # ------------------------------------------------------------------
    # Búsqueda corta (niveles altos)
    # ------------------------------------------------------------------

    @staticmethod
    def _terminal_score(board: chess.Board):
        """Resultado para quien acaba de mover si la partida terminó; None si sigue."""
        if board.is_checkmate():
            return 1.0
        if board.is_stalemate() or board.is_insufficient_material() or board.can_claim_draw():
            return 0.5
        return None

    def _search(self, board, moves, probs, level, elo_self, elo_opp, self_vector) -> MoveChoice:
        # Candidatas: las más probables según la red + cualquier mate en una
        order = np.argsort(-probs)[: level.search_width]
        chosen = [int(i) for i in order if probs[i] > 0]
        for i, move in enumerate(moves):
            if i not in chosen and board.gives_check(move):
                board.push(move)
                mate = board.is_checkmate()
                board.pop()
                if mate:
                    chosen.append(i)

        scores = {}
        children = []
        for i in chosen:
            child = board.copy(stack=False)
            child.push(moves[i])
            terminal = self._terminal_score(child)
            if terminal is not None:
                scores[i] = terminal
            else:
                children.append((i, child, moves[i]))

        if children:
            # En las posiciones hijas mueve el rival: se le supone tan fuerte como la IA
            policy, promo, expected = self.infer([(c, m) for _, c, m in children], elo_self, elo_self)
            if level.search_depth < 2:
                for (i, _, _), value in zip(children, expected):
                    scores[i] = 1.0 - float(value)
            else:
                self._search_replies(children, policy, promo, level, elo_self, elo_opp, self_vector, scores)

        # Se prefiere la jugada con mejor resultado esperado; la política desempata
        best = max(scores, key=lambda i: scores[i] + 0.02 * np.log(probs[i] + 1e-9))
        return MoveChoice(moves[best], float(probs[best]), float(scores[best]))

    def _search_replies(self, children, policy, promo, level, elo_self, elo_opp, self_vector, scores):
        """Profundidad 2: cada candidata vale lo que queda tras la mejor respuesta del rival."""
        grandchildren, owners = [], []
        worst = {}
        for row, (i, child, _) in enumerate(children):
            replies = list(child.legal_moves)
            reply_probs = self.move_probabilities(child, replies, policy[row], promo[row])
            for j in np.argsort(-reply_probs)[: level.search_width]:
                grandchild = child.copy(stack=False)
                grandchild.push(replies[j])
                terminal = self._terminal_score(grandchild)
                if terminal is not None:
                    worst[i] = min(worst.get(i, 1.0), 1.0 - terminal)
                else:
                    grandchildren.append((grandchild, replies[j]))
                    owners.append(i)

        if grandchildren:
            _, _, expected = self.infer(grandchildren, elo_self, elo_opp, self_vector)
            for i, value in zip(owners, expected):
                worst[i] = min(worst.get(i, 1.0), float(value))
        scores.update(worst)


def describe_levels() -> str:
    lines = []
    for identifier, level in LEVELS.items():
        extra = f", búsqueda {level.search_width}x{level.search_depth}" if level.search_width else ""
        lines.append(f"  {identifier:<10} {level.name:<14} imita Elo ~{bucket_to_elo(elo_to_bucket(level.elo)) - 50}"
                     f" (temperatura {level.temperature}{extra})")
    return "\n".join(lines)
