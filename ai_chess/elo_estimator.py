"""
Estimación del nivel (Elo) de un jugador a partir de sus jugadas.

Idea: la red sabe qué jugaría un humano de cada nivel. Para cada cubo de Elo se
calcula la probabilidad que la red asigna a las jugadas que el jugador hizo de
verdad; el cubo que mejor las explica es su nivel más verosímil. Las evidencias
se acumulan entre partidas en un perfil por jugador.
"""

from __future__ import annotations

import json
import os
import threading
from datetime import datetime

import numpy as np

from .encoding import NUM_ELO_BUCKETS, bucket_to_elo, elo_to_bucket

PRIOR_MEAN = 1500.0
PRIOR_SD = 450.0
DECAY = 0.85          # peso de las partidas anteriores frente a la nueva
MIN_MOVES = 6         # con menos jugadas no se estima


def bucket_log_likelihoods(engine, samples) -> np.ndarray:
    """
    samples: lista de (tablero_antes, última_jugada, jugada_del_jugador, cubo_elo_rival).
    Devuelve log-verosimilitud total de las jugadas para cada cubo de Elo [18].
    """
    totals = np.zeros(NUM_ELO_BUCKETS)
    if not samples:
        return totals

    legal = [list(board.legal_moves) for board, _, _, _ in samples]
    played = [moves.index(move) for moves, (_, _, move, _) in zip(legal, samples)]
    positions = [(board, last) for board, last, _, _ in samples]
    opp_bucket = int(round(np.mean([s[3] for s in samples])))

    for bucket in range(NUM_ELO_BUCKETS):
        policy, promo, _ = engine.infer(positions, bucket, opp_bucket)
        for row, (board, _, _, _) in enumerate(samples):
            probs = engine.move_probabilities(board, legal[row], policy[row], promo[row])
            totals[bucket] += np.log(probs[played[row]] + 1e-9)
    return totals


def posterior_elo(log_likelihood: np.ndarray):
    """Elo esperado y distribución por cubos, con un prior suave centrado en 1500."""
    centers = np.array([bucket_to_elo(b) for b in range(NUM_ELO_BUCKETS)], dtype=np.float64)
    log_post = np.asarray(log_likelihood, dtype=np.float64) - (centers - PRIOR_MEAN) ** 2 / (2 * PRIOR_SD ** 2)
    log_post -= log_post.max()
    posterior = np.exp(log_post)
    posterior /= posterior.sum()
    return float((posterior * centers).sum()), posterior


class PlayerProfiles:
    """
    Perfiles persistentes: games_data/player_profiles.json y, si está configurada,
    la tabla players de PostgreSQL (que manda cuando ambas existen).
    """

    def __init__(self, path: str = os.path.join("games_data", "player_profiles.json"), db=None):
        self.path = path
        self.db = db
        self.lock = threading.Lock()
        self.profiles = {}
        if os.path.exists(path):
            try:
                with open(path, "r", encoding="utf-8") as handle:
                    self.profiles = json.load(handle)
            except (OSError, ValueError):
                self.profiles = {}
        if db is not None:
            from .db import safe_call

            stored = safe_call(db, "leer los jugadores", db.load_profiles) or {}
            for name, data in stored.items():
                if data["log_likelihood"] is None or len(data["log_likelihood"]) != NUM_ELO_BUCKETS:
                    continue
                profile = self.profiles.setdefault(name, {"history": []})
                profile.update(elo=data["elo"], games=data["games"], log_likelihood=data["log_likelihood"])

    def get_elo(self, name: str):
        profile = self.profiles.get(name)
        return profile["elo"] if profile else None

    def get_bucket(self, name: str, default_elo: float = PRIOR_MEAN) -> int:
        elo = self.get_elo(name)
        return elo_to_bucket(elo if elo is not None else default_elo)

    def update(self, name: str, game_log_likelihood: np.ndarray, moves: int, difficulty: str = "") -> dict:
        """Añade la evidencia de una partida y devuelve el perfil actualizado."""
        with self.lock:
            profile = self.profiles.setdefault(
                name, {"games": 0, "elo": None, "log_likelihood": [0.0] * NUM_ELO_BUCKETS, "history": []})
            profile.setdefault("history", [])
            accumulated = DECAY * np.array(profile["log_likelihood"]) + np.asarray(game_log_likelihood)
            game_elo, _ = posterior_elo(game_log_likelihood)
            elo, _ = posterior_elo(accumulated)
            profile["log_likelihood"] = [round(float(x), 4) for x in accumulated]
            profile["games"] += 1
            profile["elo"] = round(elo)
            profile["history"].append({
                "date": datetime.now().isoformat(timespec="seconds"),
                "moves": moves,
                "difficulty": difficulty,
                "game_elo": round(game_elo),
                "elo": round(elo),
            })
            profile["history"] = profile["history"][-200:]
            self._save()
            if self.db is not None:
                from .db import safe_call

                safe_call(self.db, "guardar el perfil", self.db.save_profile, name, profile)
            return dict(profile, game_elo=round(game_elo))

    def _save(self):
        os.makedirs(os.path.dirname(os.path.abspath(self.path)), exist_ok=True)
        tmp = self.path + ".tmp"
        with open(tmp, "w", encoding="utf-8") as handle:
            json.dump(self.profiles, handle, indent=2, ensure_ascii=False)
        os.replace(tmp, self.path)
