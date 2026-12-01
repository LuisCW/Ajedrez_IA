"""
Aprendizaje tras cada partida contra un humano.

Al terminar una partida (en un hilo aparte, sin bloquear el juego):
  1. Se guarda la partida en games_data/ y, si está configurada, en PostgreSQL
     (partida, jugadas, Elo estimado y resultado del ajuste; ver db.py).
  2. Se estima el Elo del humano con sus jugadas y se actualiza su perfil.
  3. Sus jugadas, etiquetadas con ese Elo, se añaden al historial de posiciones humanas.
  4. Ajuste general: unos pocos pasos con tasa de aprendizaje baja, mezclando
     las jugadas humanas con posiciones de Lichess (data/replay.npz) para no
     olvidar. Si el acierto sobre Lichess empeora, el cambio se descarta.
  5. Ajuste personalizado: se entrena solo el vector de estilo del jugador
     (el resto de la red queda congelado), usado por el nivel "Personalizado".

El modelo base nunca se modifica; lo aprendido se guarda en chess_human_online.pt.
"""

from __future__ import annotations

import copy
import json
import logging
import os
import queue
import threading
from datetime import datetime

import chess
import chess.pgn
import numpy as np
import torch

from . import dataset
from .db import safe_call
from .elo_estimator import MIN_MOVES, PlayerProfiles, bucket_log_likelihoods
from .encoding import elo_to_bucket
from .engine import ChessEngine, get_level
from .model import save_model
from .train import compute_loss, evaluate

log = logging.getLogger("ai_chess.learner")

RESULT_HEADERS = {"white": "1-0", "black": "0-1", "draw": "1/2-1/2"}

# Valores pensados para un portátil sin GPU: todo el ajuste de una partida
# debe costar alrededor de un minuto en segundo plano.
GENERAL_LR = 2e-5
GENERAL_MAX_STEPS = 8
HUMAN_PER_BATCH = 16
REPLAY_PER_BATCH = 48
VALIDATION_SIZE = 512
MAX_ACCURACY_DROP = 0.02

CUSTOM_LR = 0.02
CUSTOM_STEPS = 12
CUSTOM_BATCH = 32


class OnlineLearner:
    def __init__(self, engine: ChessEngine, profiles: PlayerProfiles, games_dir: str = "games_data",
                 replay_path: str = os.path.join("data", "replay.npz"), enabled: bool = True, db=None):
        self.engine = engine
        self.db = db
        self.profiles = profiles
        self.games_dir = games_dir
        self.replay_path = replay_path
        self.enabled = enabled
        self.human_store_path = os.path.join(games_dir, "human_positions.npz")
        self.custom_path = os.path.join(engine.models_dir, "custom_players.pt")
        self.custom_vectors = self._load_custom_vectors()
        self._replay = None
        self.rng = np.random.default_rng()
        self.last_report = None
        os.makedirs(games_dir, exist_ok=True)

        self.queue: queue.Queue = queue.Queue()
        self.worker = threading.Thread(target=self._run, name="online-learner", daemon=True)
        self.worker.start()

    # ------------------------------------------------------------------
    # API
    # ------------------------------------------------------------------

    def submit(self, game: dict) -> None:
        """Encola una partida terminada (ver server.GameSession.snapshot)."""
        self.queue.put(game)

    def wait_idle(self) -> None:
        """Bloquea hasta procesar todas las partidas encoladas (útil en pruebas)."""
        self.queue.join()

    def custom_vector(self, player: str):
        return self.custom_vectors.get(player)

    # ------------------------------------------------------------------
    # Hilo de trabajo
    # ------------------------------------------------------------------

    def _run(self):
        while True:
            game = self.queue.get()
            try:
                self.last_report = self.process_game(game)
            except Exception:
                log.exception("Error aprendiendo de la partida")
            finally:
                self.queue.task_done()

    def process_game(self, game: dict) -> dict:
        report = {"saved": None, "players": {}, "general": "omitido", "custom": {}, "game_id": None}
        human_moves = self._human_samples(game)

        for name, samples in human_moves.items():
            if len(samples) >= MIN_MOVES and self.engine.trained:
                likelihood = bucket_log_likelihoods(self.engine, [s[:4] for s in samples])
                profile = self.profiles.update(name, likelihood, len(samples), game.get("difficulty", ""))
                report["players"][name] = {"elo": profile["elo"], "game_elo": profile["game_elo"],
                                           "games": profile["games"], "moves": len(samples)}
                log.info("Nivel estimado de %s: %d (esta partida: %d, %d partidas)",
                         name, profile["elo"], profile["game_elo"], profile["games"])

        report["saved"], pgn = self._save_game(game, report["players"])
        if self.db is not None:
            report["game_id"] = safe_call(self.db, "guardar la partida", self.db.record_game, game, pgn,
                                          report["players"], json_file=os.path.basename(report["saved"]))

        self._learn(game, human_moves, report)
        if self.db is not None and report.get("general_detail"):
            safe_call(self.db, "guardar el resultado del aprendizaje", self.db.record_learning,
                      report["game_id"], self.engine.base_id, report["general_detail"], report["custom"])
        return report

    def _learn(self, game: dict, human_moves: dict, report: dict) -> None:
        usable = (self.enabled and self.engine.trained and game.get("result") in RESULT_HEADERS)
        if not usable:
            return

        new_parts = {}
        for name, samples in human_moves.items():
            if len(samples) < MIN_MOVES:
                continue
            new_parts[name] = self._to_arrays(samples, self.profiles.get_bucket(name), game["result"])
        if not new_parts:
            return

        store, players = self._append_to_store(new_parts)
        new_arrays = dataset.concat(list(new_parts.values()))
        detail = self._fine_tune_general(new_arrays, store)
        report["general"] = detail["status"]
        report["general_detail"] = detail
        for name in new_parts:
            report["custom"][name] = self._fine_tune_custom(name, dataset.take(store, players == name))

    # ------------------------------------------------------------------
    # Datos de la partida
    # ------------------------------------------------------------------

    def _human_samples(self, game: dict) -> dict:
        """{jugador: [(tablero, última_jugada, jugada, cubo_rival, color)]} con las jugadas humanas."""
        humans = game.get("humans", {})
        level_bucket = elo_to_bucket(get_level(game.get("difficulty", "")).elo)
        samples = {name: [] for name in humans.values()}
        for record in game.get("records", []):
            if not record.get("human"):
                continue
            name = humans.get(record["color"])
            if name is None:
                continue
            try:
                board = chess.Board(record["fen"])
                move = chess.Move.from_uci(record["uci"])
                if move not in board.legal_moves:
                    continue
                last = chess.Move.from_uci(record["last_uci"]) if record.get("last_uci") else None
            except ValueError:
                continue
            other = humans.get("black" if record["color"] == "white" else "white")
            opp_bucket = self.profiles.get_bucket(other) if other else level_bucket
            samples[name].append((board, last, move, opp_bucket, record["color"]))
        return samples

    @staticmethod
    def _to_arrays(samples, elo_bucket: int, result: str) -> dict:
        arrays = dataset.empty_arrays(len(samples))
        for i, (board, last, move, opp_bucket, color) in enumerate(samples):
            if result == "draw":
                outcome = dataset.RESULT_DRAW
            else:
                outcome = dataset.RESULT_WIN if result == color else dataset.RESULT_LOSS
            dataset.write_position(arrays, i, board, move, elo_bucket, opp_bucket, outcome, last)
        return arrays

    def _save_game(self, game: dict, players: dict) -> str:
        pgn = chess.pgn.Game()
        pgn.headers["Event"] = "Ajedrez 3D IA"
        pgn.headers["Date"] = datetime.now().strftime("%Y.%m.%d")
        pgn.headers["White"] = game.get("white", "?")
        pgn.headers["Black"] = game.get("black", "?")
        pgn.headers["Result"] = RESULT_HEADERS.get(game.get("result"), "*")
        records = game.get("records", [])
        if game.get("consistent", True) and records:
            try:
                board = chess.Board(records[0]["fen"])
                if board.fen() != chess.STARTING_FEN:
                    pgn.setup(board)
                node = pgn
                for record in records:
                    move = chess.Move.from_uci(record["uci"])
                    if move not in board.legal_moves:
                        break
                    node = node.add_variation(move)
                    board.push(move)
            except ValueError:
                pass

        data = {
            "metadata": {
                "date": datetime.now().isoformat(timespec="seconds"),
                "player_white": game.get("white"),
                "player_black": game.get("black"),
                "result": game.get("result"),
                "difficulty": game.get("difficulty"),
                "is_pvp": game.get("is_pvp", False),
                "humans": game.get("humans", {}),
                "estimated_elo": players,
                "total_moves": len(records),
            },
            "pgn": str(pgn),
            "moves": records,
        }
        stamp = datetime.now().strftime("%Y%m%d_%H%M%S_%f")[:-3]
        path = os.path.join(self.games_dir, f"game_{stamp}.json")
        with open(path, "w", encoding="utf-8") as handle:
            json.dump(data, handle, indent=2, ensure_ascii=False)
        log.info("Partida guardada: %s", path)
        return path, str(pgn)

    # ------------------------------------------------------------------
    # Historial de posiciones humanas
    # ------------------------------------------------------------------

    def _load_store(self):
        if not os.path.exists(self.human_store_path):
            return None, np.array([], dtype=str)
        with np.load(self.human_store_path) as data:
            return {name: data[name] for name in dataset.FIELDS}, data["player"]

    def _append_to_store(self, new_parts: dict):
        store, players = self._load_store()
        parts = [store] if store is not None else []
        names = [players]
        for name, arrays in new_parts.items():
            parts.append(arrays)
            names.append(np.array([name] * dataset.size(arrays), dtype=str))
        store = dataset.concat(parts)
        players = np.concatenate(names)
        tmp = self.human_store_path + ".tmp.npz"
        np.savez_compressed(tmp, player=players, **store)
        os.replace(tmp, self.human_store_path)
        return store, players

    def _load_replay(self):
        if self._replay is None and os.path.exists(self.replay_path):
            self._replay = dataset.load_arrays(self.replay_path)
        return self._replay

    # ------------------------------------------------------------------
    # Ajuste general (todos los niveles)
    # ------------------------------------------------------------------

    def _fine_tune_general(self, new_arrays: dict, store: dict) -> dict:
        """Devuelve {"status": texto, "applied", "steps", "before", "after", "baseline"}."""
        replay = self._load_replay()
        if replay is None or dataset.size(replay) < 2 * VALIDATION_SIZE:
            log.info("Sin %s: se omite el ajuste general (solo se entrena el nivel Personalizado)",
                     self.replay_path)
            return {"status": "omitido: falta data/replay.npz", "applied": False}

        validation = dataset.take(replay, slice(0, VALIDATION_SIZE))
        replay_size = dataset.size(replay)

        with self.engine.lock:
            model = copy.deepcopy(self.engine.model)
        model.eval()  # BatchNorm congelado: con lotes tan pequeños sus estadísticas se degradarían
        before = evaluate(model, validation)["accuracy"]

        optimizer = torch.optim.AdamW(model.parameters(), lr=GENERAL_LR, weight_decay=0.0)
        n_new, n_store = dataset.size(new_arrays), dataset.size(store)
        steps = int(np.clip(n_new // 4, 4, GENERAL_MAX_STEPS))
        for _ in range(steps):
            parts = [
                dataset.take(new_arrays, self.rng.integers(0, n_new, HUMAN_PER_BATCH // 2)),
                dataset.take(store, self.rng.integers(0, n_store, HUMAN_PER_BATCH // 2)),
                dataset.take(replay, np.sort(self.rng.integers(VALIDATION_SIZE, replay_size, REPLAY_PER_BATCH))),
            ]
            batch = dataset.to_tensors(dataset.concat(parts))
            loss, _ = compute_loss(model, batch)
            optimizer.zero_grad(set_to_none=True)
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            optimizer.step()

        # La referencia es el acierto del modelo base (no el de la partida anterior),
        # para que muchas partidas seguidas no puedan degradar la red poco a poco.
        if self.engine.baseline_accuracy is None:
            self.engine.baseline_accuracy = before
        baseline = self.engine.baseline_accuracy

        after = evaluate(model, validation)["accuracy"]
        if after < baseline - MAX_ACCURACY_DROP:
            log.warning("Ajuste descartado: el acierto sobre Lichess bajaría a %.3f (modelo base: %.3f)",
                        after, baseline)
            return {"status": f"descartado ({after:.3f} < base {baseline:.3f})", "applied": False,
                    "steps": steps, "before": before, "after": after, "baseline": baseline}

        self.engine.replace_weights(model.state_dict())
        save_model(model, self.engine.online_path, base_id=self.engine.base_id, baseline_accuracy=baseline,
                   updated=datetime.now().isoformat(timespec="seconds"), human_positions=n_store)
        log.info("Modelo ajustado con la partida (%d pasos, acierto Lichess %.3f -> %.3f)", steps, before, after)
        return {"status": f"aplicado ({before:.3f} -> {after:.3f})", "applied": True,
                "steps": steps, "before": before, "after": after, "baseline": baseline}

    # ------------------------------------------------------------------
    # Ajuste personalizado (estilo del jugador)
    # ------------------------------------------------------------------

    def _load_custom_vectors(self) -> dict:
        if os.path.exists(self.custom_path):
            try:
                data = torch.load(self.custom_path, map_location="cpu", weights_only=True)
                if data.get("base_id") == self.engine.base_id:
                    return dict(data["vectors"])
            except Exception as error:
                log.warning("No se pudo cargar %s: %s", self.custom_path, error)
        return {}

    def _fine_tune_custom(self, name: str, arrays: dict) -> str:
        n = dataset.size(arrays)
        if n < MIN_MOVES:
            return "omitido"
        with self.engine.lock:
            model = copy.deepcopy(self.engine.model)
        model.eval()
        for parameter in model.parameters():
            parameter.requires_grad_(False)

        vector = self.custom_vectors.get(name)
        if vector is None:
            vector = model.emb_self.weight[self.profiles.get_bucket(name)].clone()
        vector = vector.clone().requires_grad_(True)
        optimizer = torch.optim.Adam([vector], lr=CUSTOM_LR)

        for _ in range(CUSTOM_STEPS):
            index = np.sort(self.rng.integers(0, n, min(CUSTOM_BATCH, n)))
            batch = dataset.to_tensors(arrays, index)
            loss, _ = compute_loss(model, batch, vector.unsqueeze(0).expand(len(index), -1))
            optimizer.zero_grad(set_to_none=True)
            loss.backward()
            optimizer.step()

        self.custom_vectors[name] = vector.detach()
        tmp = self.custom_path + ".tmp"
        torch.save({"base_id": self.engine.base_id, "vectors": self.custom_vectors}, tmp)
        os.replace(tmp, self.custom_path)
        log.info("Estilo personalizado de %s actualizado con %d posiciones", name, n)
        return f"actualizado ({n} posiciones)"
