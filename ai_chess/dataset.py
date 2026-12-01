"""
Formato de datos de entrenamiento compartido por el preprocesado de Lichess,
el entrenamiento y el aprendizaje tras cada partida.

Un conjunto de posiciones es un dict de arrays numpy paralelos:
    bb       uint64 [N, 12]  bitboards (ver encoding.encode_board)
    meta     int8   [N, 4]   enroque, al paso, última jugada
    move     int16  [N]      índice de política de la jugada humana
    promo    int8   [N]      pieza de promoción (0-3) o -1
    elo_self int8   [N]      cubo de Elo de quien mueve
    elo_opp  int8   [N]      cubo de Elo del rival
    result   int8   [N]      resultado para quien mueve: 0 derrota, 1 tablas, 2 victoria
"""

from __future__ import annotations

import glob
import os

import chess
import numpy as np
import torch

from .encoding import encode_board, move_to_index, promo_index

FIELDS = {
    "bb": (np.uint64, (12,)),
    "meta": (np.int8, (4,)),
    "move": (np.int16, ()),
    "promo": (np.int8, ()),
    "elo_self": (np.int8, ()),
    "elo_opp": (np.int8, ()),
    "result": (np.int8, ()),
}

RESULT_LOSS, RESULT_DRAW, RESULT_WIN = 0, 1, 2


def empty_arrays(n: int) -> dict:
    return {name: np.zeros((n, *shape), dtype=dtype) for name, (dtype, shape) in FIELDS.items()}


def write_position(arrays: dict, i: int, board: chess.Board, move: chess.Move,
                   elo_self: int, elo_opp: int, result: int, last_move: chess.Move | None = None) -> None:
    """Escribe en la fila `i` la posición `board` (antes de jugar `move`)."""
    bb, meta = encode_board(board, last_move)
    arrays["bb"][i] = bb
    arrays["meta"][i] = meta
    arrays["move"][i] = move_to_index(move, board.turn)
    arrays["promo"][i] = promo_index(move)
    arrays["elo_self"][i] = elo_self
    arrays["elo_opp"][i] = elo_opp
    arrays["result"][i] = result


def size(arrays: dict) -> int:
    return len(arrays["move"])


def take(arrays: dict, index) -> dict:
    return {name: arrays[name][index] for name in FIELDS}


def concat(parts: list) -> dict:
    return {name: np.concatenate([p[name] for p in parts]) for name in FIELDS}


def save_arrays(path: str, arrays: dict, compressed: bool = True) -> None:
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    tmp = path + ".tmp.npz"
    (np.savez_compressed if compressed else np.savez)(tmp, **{name: arrays[name] for name in FIELDS})
    os.replace(tmp, path)


def load_arrays(path: str) -> dict:
    with np.load(path) as data:
        return {name: data[name] for name in FIELDS}


def list_shards(directory: str, prefix: str) -> list:
    return sorted(glob.glob(os.path.join(directory, f"{prefix}_*.npz")))


def to_tensors(arrays: dict, index=None, device="cpu") -> dict:
    """Lote de tensores listo para la red (los planos se expanden con encoding.planes_from_packed)."""
    part = arrays if index is None else take(arrays, index)
    return {
        "bb": torch.from_numpy(np.ascontiguousarray(part["bb"]).view(np.int64)).to(device),
        "meta": torch.from_numpy(np.ascontiguousarray(part["meta"])).to(device),
        "move": torch.from_numpy(part["move"].astype(np.int64)).to(device),
        "promo": torch.from_numpy(part["promo"].astype(np.int64)).to(device),
        "elo_self": torch.from_numpy(part["elo_self"].astype(np.int64)).to(device),
        "elo_opp": torch.from_numpy(part["elo_opp"].astype(np.int64)).to(device),
        "result": torch.from_numpy(part["result"].astype(np.int64)).to(device),
    }
