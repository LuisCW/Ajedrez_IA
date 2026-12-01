"""
Codificación de posiciones y jugadas para la red.

Todo se representa desde el punto de vista de quien mueve: si mueven las
negras, el tablero se refleja (python-chess `mirror`) para que la red siempre
vea "mis piezas avanzan hacia arriba". Así una sola red sirve para ambos colores.

Una posición se guarda en forma compacta ("empaquetada"):
    bb   : 12 bitboards uint64  (6 piezas propias + 6 rivales)
    meta : 4 int8               (bits de enroque, casilla al paso, última jugada desde/hasta)
y se expande a planos 20x8x8 con `planes_from_packed` (misma función para
entrenar y para jugar).
"""

from __future__ import annotations

import chess
import numpy as np
import torch

NUM_PLANES = 20
POLICY_SIZE = 64 * 64

# Cubos de Elo: 0 = <800, 1 = 800-899, ..., 17 = >=2400. El índice 18 se reserva
# para el nivel "Personalizado" (embedding propio de cada jugador).
NUM_ELO_BUCKETS = 18
CUSTOM_ELO_INDEX = NUM_ELO_BUCKETS
NUM_ELO_TOKENS = NUM_ELO_BUCKETS + 1

PROMO_PIECES = (chess.QUEEN, chess.ROOK, chess.BISHOP, chess.KNIGHT)
PROMO_TO_INDEX = {piece: i for i, piece in enumerate(PROMO_PIECES)}
NO_PROMO = -1

# Nombres de pieza que usa el juego Java
PROMO_JAVA_NAMES = {
    chess.QUEEN: "dama",
    chess.ROOK: "torre",
    chess.BISHOP: "alfil",
    chess.KNIGHT: "caballo",
}
JAVA_NAME_TO_PROMO = {name: piece for piece, name in PROMO_JAVA_NAMES.items()}

_PIECE_TYPES = (chess.PAWN, chess.KNIGHT, chess.BISHOP, chess.ROOK, chess.QUEEN, chess.KING)


# --------------------------------------------------------------------------
# Elo
# --------------------------------------------------------------------------

def elo_to_bucket(elo: float) -> int:
    return int(min(max((int(elo) - 700) // 100, 0), NUM_ELO_BUCKETS - 1))


def bucket_to_elo(bucket: int) -> int:
    """Elo representativo (centro) de un cubo."""
    return 750 + 100 * int(bucket)


def bucket_label(bucket: int) -> str:
    if bucket == 0:
        return "<800"
    if bucket == NUM_ELO_BUCKETS - 1:
        return ">=2400"
    low = 700 + 100 * bucket
    return f"{low}-{low + 99}"


# --------------------------------------------------------------------------
# Posiciones
# --------------------------------------------------------------------------

def encode_board(board: chess.Board, last_move: chess.Move | None = None):
    """
    Empaqueta una posición desde el punto de vista de quien mueve.

    `last_move` es la jugada que llevó a esta posición; si no se indica se usa
    la última de `board.move_stack` (si existe).

    Devuelve (bb: uint64[12], meta: int8[4]).
    """
    if last_move is None and board.move_stack:
        last_move = board.peek()

    flip = board.turn == chess.BLACK
    us, them = board.turn, not board.turn

    bb = np.empty(12, dtype=np.uint64)
    for i, piece_type in enumerate(_PIECE_TYPES):
        ours = board.pieces_mask(piece_type, us)
        theirs = board.pieces_mask(piece_type, them)
        if flip:
            ours = chess.flip_vertical(ours)
            theirs = chess.flip_vertical(theirs)
        bb[i] = ours
        bb[6 + i] = theirs

    castle = (
        (1 if board.has_kingside_castling_rights(us) else 0)
        | (2 if board.has_queenside_castling_rights(us) else 0)
        | (4 if board.has_kingside_castling_rights(them) else 0)
        | (8 if board.has_queenside_castling_rights(them) else 0)
    )

    def view(square):
        if square is None:
            return -1
        return chess.square_mirror(square) if flip else square

    meta = np.array(
        [
            castle,
            view(board.ep_square),
            view(last_move.from_square if last_move else None),
            view(last_move.to_square if last_move else None),
        ],
        dtype=np.int8,
    )
    return bb, meta


def planes_from_packed(bb: torch.Tensor, meta: torch.Tensor) -> torch.Tensor:
    """
    Expande posiciones empaquetadas a planos float32 [N, 20, 8, 8].

    bb:   int64 [N, 12] (los uint64 reinterpretados como int64)
    meta: int8/int64 [N, 4]

    Plano[fila][columna] con fila 0 = primera fila de quien mueve.
    """
    n = bb.shape[0]
    device = bb.device
    squares = torch.arange(64, device=device, dtype=torch.int64)

    pieces = ((bb.to(torch.int64).unsqueeze(-1) >> squares) & 1).to(torch.float32)  # [N,12,64]

    meta = meta.to(torch.int64)
    castle_bits = torch.arange(4, device=device, dtype=torch.int64)
    castle = ((meta[:, 0:1] >> castle_bits) & 1).to(torch.float32)  # [N,4]
    castle = castle.unsqueeze(-1).expand(n, 4, 64)

    one_hot = (meta[:, 1:4].unsqueeze(-1) == squares).to(torch.float32)  # [N,3,64]; -1 no marca nada
    ones = torch.ones(n, 1, 64, device=device, dtype=torch.float32)

    planes = torch.cat([pieces, castle, one_hot, ones], dim=1)
    return planes.view(n, NUM_PLANES, 8, 8)


def packed_to_tensors(bb: np.ndarray, meta: np.ndarray, device="cpu"):
    """Convierte arrays numpy empaquetados (uno o varios) a tensores para `planes_from_packed`."""
    bb = np.ascontiguousarray(np.atleast_2d(bb), dtype=np.uint64)
    meta = np.ascontiguousarray(np.atleast_2d(meta), dtype=np.int8)
    return (
        torch.from_numpy(bb.view(np.int64)).to(device),
        torch.from_numpy(meta).to(device),
    )


def board_planes(board: chess.Board, last_move: chess.Move | None = None, device="cpu") -> torch.Tensor:
    """Planos [1, 20, 8, 8] de una sola posición."""
    bb, meta = encode_board(board, last_move)
    return planes_from_packed(*packed_to_tensors(bb, meta, device))


# --------------------------------------------------------------------------
# Jugadas
# --------------------------------------------------------------------------

def move_to_index(move: chess.Move, turn: chess.Color) -> int:
    """Índice de política (origen*64 + destino) desde el punto de vista de quien mueve."""
    from_sq, to_sq = move.from_square, move.to_square
    if turn == chess.BLACK:
        from_sq, to_sq = chess.square_mirror(from_sq), chess.square_mirror(to_sq)
    return from_sq * 64 + to_sq


def index_to_squares(index: int, turn: chess.Color):
    """Inversa de `move_to_index`: devuelve (origen, destino) en casillas reales."""
    from_sq, to_sq = divmod(int(index), 64)
    if turn == chess.BLACK:
        from_sq, to_sq = chess.square_mirror(from_sq), chess.square_mirror(to_sq)
    return from_sq, to_sq


def promo_index(move: chess.Move) -> int:
    return PROMO_TO_INDEX[move.promotion] if move.promotion else NO_PROMO


# --------------------------------------------------------------------------
# Coordenadas del juego Java: fila 0 = fila 8 del tablero, columna 0 = columna 'a'
# --------------------------------------------------------------------------

def java_to_square(row: int, col: int) -> int:
    return chess.square(int(col), 7 - int(row))


def square_to_java(square: int):
    return [7 - chess.square_rank(square), chess.square_file(square)]
