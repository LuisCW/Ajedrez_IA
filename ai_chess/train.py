"""
Entrenamiento de la red con shards de Lichess (pensado para GPU en Colab/Kaggle,
aunque funciona en CPU para pruebas pequeñas).

Uso:
    python -m ai_chess.train --shards data/shards --out models/chess_human_base.pt --epochs 3

Se puede interrumpir y relanzar con el mismo comando: continúa desde `--checkpoint`.
"""

from __future__ import annotations

import argparse
import math
import os
import time

import numpy as np
import torch
import torch.nn.functional as F

from . import dataset
from .encoding import NUM_ELO_BUCKETS, bucket_label, planes_from_packed
from .model import HumanChessNet, count_parameters, new_model_id, save_model

VALUE_WEIGHT = 0.5
PROMO_WEIGHT = 0.25


def forward_batch(model, batch, self_vector=None):
    planes = planes_from_packed(batch["bb"], batch["meta"])
    return model(planes, batch["elo_self"], batch["elo_opp"], self_vector)


def compute_loss(model, batch, self_vector=None):
    """Pérdida total y nº de aciertos de la jugada humana en el lote."""
    policy, promo, value = forward_batch(model, batch, self_vector)
    loss = F.cross_entropy(policy.float(), batch["move"])
    loss = loss + VALUE_WEIGHT * F.cross_entropy(value.float(), batch["result"])
    is_promo = batch["promo"] >= 0
    if is_promo.any():
        loss = loss + PROMO_WEIGHT * F.cross_entropy(promo.float()[is_promo], batch["promo"][is_promo])
    correct = (policy.argmax(dim=1) == batch["move"]).sum()
    return loss, correct


@torch.no_grad()
def evaluate(model, arrays, device="cpu", batch_size=2048):
    """
    Acierto de la jugada humana (top-1) global y por cubo de Elo.
    Devuelve {"accuracy": float, "per_bucket": [float|None]*18, "n": int}.
    """
    was_training = model.training
    model.eval()
    n = dataset.size(arrays)
    hits = np.zeros(NUM_ELO_BUCKETS)
    totals = np.zeros(NUM_ELO_BUCKETS)
    for start in range(0, n, batch_size):
        batch = dataset.to_tensors(arrays, slice(start, start + batch_size), device)
        policy, _, _ = forward_batch(model, batch)
        correct = (policy.argmax(dim=1) == batch["move"]).cpu().numpy()
        buckets = np.clip(batch["elo_self"].cpu().numpy(), 0, NUM_ELO_BUCKETS - 1)
        np.add.at(hits, buckets, correct)
        np.add.at(totals, buckets, 1)
    model.train(was_training)
    return {
        "accuracy": float(hits.sum() / max(totals.sum(), 1)),
        "per_bucket": [float(h / t) if t else None for h, t in zip(hits, totals)],
        "n": int(n),
    }


def print_accuracy_table(metrics: dict) -> None:
    print(f"Acierto de la jugada humana (validación, {metrics['n']:,} posiciones): "
          f"{100 * metrics['accuracy']:.1f} %")
    for bucket, acc in enumerate(metrics["per_bucket"]):
        if acc is not None:
            print(f"  Elo {bucket_label(bucket):>10}: {100 * acc:5.1f} %")


def _learning_rate(step: int, total_steps: int, base_lr: float, warmup: int) -> float:
    if step < warmup:
        return base_lr * (step + 1) / warmup
    progress = min(1.0, (step - warmup) / max(1, total_steps - warmup))
    return base_lr * (0.05 + 0.95 * 0.5 * (1 + math.cos(math.pi * progress)))


def _count_positions(paths) -> int:
    total = 0
    for path in paths:
        with np.load(path) as data:
            total += len(data["move"])
    return total


def train(shards_dir: str, out_path: str, epochs: int = 3, batch_size: int = 1024, lr: float = 2e-3,
          weight_decay: float = 1e-4, channels: int = 96, blocks: int = 6, checkpoint_path: str | None = None,
          init_path: str | None = None, max_steps: int = 0, device: str | None = None,
          log_every: int = 200, seed: int = 0, max_minutes: float = 0, checkpoint_minutes: float = 10) -> dict:
    device = device or ("cuda" if torch.cuda.is_available() else "cpu")
    use_amp = device == "cuda"
    checkpoint_path = checkpoint_path or os.path.splitext(out_path)[0] + ".checkpoint.pt"

    train_shards = dataset.list_shards(shards_dir, "train")
    val_shards = dataset.list_shards(shards_dir, "val")
    if not train_shards:
        raise FileNotFoundError(f"No hay shards train_*.npz en {shards_dir}")

    positions = _count_positions(train_shards)
    total_steps = epochs * math.ceil(positions / batch_size)
    if max_steps:
        total_steps = min(total_steps, max_steps)
    warmup = max(1, min(1000, total_steps // 20))

    torch.manual_seed(seed)
    model = HumanChessNet({"channels": channels, "blocks": blocks})
    state = {"epoch": 0, "shard": 0, "step": 0, "model_id": new_model_id()}

    resumed = False
    if os.path.exists(checkpoint_path):
        checkpoint = torch.load(checkpoint_path, map_location="cpu", weights_only=True)
        model = HumanChessNet(checkpoint["config"])
        model.load_state_dict(checkpoint["state_dict"])
        state = checkpoint["train_state"]
        resumed = True
    elif init_path:
        checkpoint = torch.load(init_path, map_location="cpu", weights_only=True)
        model = HumanChessNet(checkpoint["config"])
        model.load_state_dict(checkpoint["state_dict"])

    model.to(device).train()
    optimizer = torch.optim.AdamW(model.parameters(), lr=lr, weight_decay=weight_decay)
    scaler = torch.amp.GradScaler(enabled=use_amp)
    if resumed:
        optimizer.load_state_dict(checkpoint["optimizer"])
        print(f"Reanudando desde {checkpoint_path}: época {state['epoch'] + 1}, paso {state['step']:,}")

    print(f"Dispositivo: {device} | parámetros: {count_parameters(model):,}")
    print(f"Posiciones: {positions:,} en {len(train_shards)} shards | pasos totales: {total_steps:,}")

    def save_checkpoint():
        save_model(model, checkpoint_path, optimizer=optimizer.state_dict(), train_state=state)

    window_loss = window_hits = window_n = 0
    started = time.time()
    run_started = last_save = time.time()
    finished = state["step"] >= total_steps
    stopped_by_time = False

    while state["epoch"] < epochs and not finished:
        order = np.random.default_rng(seed + state["epoch"]).permutation(len(train_shards))
        while state["shard"] < len(order) and not finished:
            arrays = dataset.load_arrays(train_shards[order[state["shard"]]])
            n = dataset.size(arrays)
            permutation = np.random.default_rng(seed + 1000 * state["epoch"] + state["shard"]).permutation(n)

            # "offset" permite reanudar a mitad de un shard (en CPU un shard puede llevar horas)
            first = state.get("offset", 0)
            for start in range(first, n - batch_size + 1 if n >= batch_size else 1, batch_size):
                index = np.sort(permutation[start:start + batch_size])
                batch = dataset.to_tensors(arrays, index, device)

                for group in optimizer.param_groups:
                    group["lr"] = _learning_rate(state["step"], total_steps, lr, warmup)

                with torch.autocast(device_type=device, dtype=torch.float16, enabled=use_amp):
                    loss, correct = compute_loss(model, batch)
                optimizer.zero_grad(set_to_none=True)
                scaler.scale(loss).backward()
                scaler.unscale_(optimizer)
                torch.nn.utils.clip_grad_norm_(model.parameters(), 5.0)
                scaler.step(optimizer)
                scaler.update()

                state["step"] += 1
                state["offset"] = start + batch_size
                window_loss += loss.item()
                window_hits += correct.item()
                window_n += len(index)

                if state["step"] % log_every == 0:
                    rate = window_n / max(time.time() - started, 1e-6)
                    print(f"época {state['epoch'] + 1}/{epochs} | paso {state['step']:,}/{total_steps:,} | "
                          f"pérdida {window_loss / log_every:.3f} | acierto {100 * window_hits / window_n:.1f} % | "
                          f"{rate:,.0f} pos/s", flush=True)
                    window_loss = window_hits = window_n = 0
                    started = time.time()

                if state["step"] >= total_steps:
                    finished = True
                    break
                if max_minutes and time.time() - run_started >= 60 * max_minutes:
                    print(f"Límite de {max_minutes:g} min alcanzado en el paso {state['step']:,}; "
                          "se puede continuar relanzando el mismo comando.", flush=True)
                    finished = stopped_by_time = True
                    break
                if checkpoint_minutes and time.time() - last_save >= 60 * checkpoint_minutes:
                    save_checkpoint()
                    last_save = time.time()

            if stopped_by_time:
                save_checkpoint()
                break
            state["shard"] += 1
            state["offset"] = 0
            save_checkpoint()
            last_save = time.time()

        if not stopped_by_time and (not finished or state["shard"] >= len(order)):
            state["epoch"] += 1
            state["shard"] = 0
            state["offset"] = 0
            save_checkpoint()

    metrics = None
    if val_shards:
        val = dataset.concat([dataset.load_arrays(path) for path in val_shards])
        metrics = evaluate(model, val, device)
        print()
        print_accuracy_table(metrics)

    model.cpu().eval()
    export_id = _export_id(shards_dir)
    save_model(model, out_path, model_id=state["model_id"], metrics=metrics,
               trained_steps=state["step"], trained_positions=state["step"] * batch_size,
               export_id=export_id)
    print(f"\nModelo guardado en: {out_path}")
    _record_run(state["model_id"], out_path, export_id, metrics, state["step"], state["step"] * batch_size,
                {"epochs": epochs, "batch_size": batch_size, "lr": lr, "channels": model.config.get("channels"),
                 "blocks": model.config.get("blocks"), "shards": os.path.abspath(shards_dir), "device": device})
    return {"metrics": metrics, "steps": state["step"], "out": out_path}


def _export_id(shards_dir: str):
    """Exportación de la base de datos que generó los shards (export_info.json), si la hay."""
    from .lichess_catalog import read_export_id

    return read_export_id(shards_dir)


def _record_run(model_id, out_path, export_id, metrics, steps, positions, params) -> None:
    """Registra el entrenamiento en PostgreSQL si está configurado (en Colab normalmente no)."""
    try:
        import psycopg  # noqa: F401

        from .db import Database, database_url, safe_call
    except ImportError:
        return
    if not database_url():
        return
    db = Database.from_env()
    run_id = safe_call(db, "registrar el entrenamiento", db.record_run, "train", metrics, model_id=model_id,
                       model_path=os.path.abspath(out_path), export_id=export_id, steps=steps,
                       positions=positions, params=params)
    if run_id:
        print(f"Entrenamiento registrado en PostgreSQL (#{run_id})")


def main(argv=None):
    parser = argparse.ArgumentParser(description="Entrena la red con shards de Lichess")
    parser.add_argument("--shards", default="data/shards")
    parser.add_argument("--out", default="models/chess_human_base.pt")
    parser.add_argument("--epochs", type=int, default=3)
    parser.add_argument("--batch-size", type=int, default=1024)
    parser.add_argument("--lr", type=float, default=2e-3)
    parser.add_argument("--channels", type=int, default=96)
    parser.add_argument("--blocks", type=int, default=6)
    parser.add_argument("--checkpoint", default=None, help="Archivo para reanudar (por defecto junto a --out)")
    parser.add_argument("--init", default=None, help="Modelo existente del que partir")
    parser.add_argument("--max-steps", type=int, default=0)
    parser.add_argument("--device", default=None)
    parser.add_argument("--log-every", type=int, default=200)
    parser.add_argument("--max-minutes", type=float, default=0,
                        help="Detener (guardando) tras N minutos; relanzar el comando continúa (0 = sin límite)")
    parser.add_argument("--checkpoint-minutes", type=float, default=10, help="Guardar el progreso cada N minutos")
    args = parser.parse_args(argv)
    train(args.shards, args.out, args.epochs, args.batch_size, args.lr, channels=args.channels,
          blocks=args.blocks, checkpoint_path=args.checkpoint, init_path=args.init,
          max_steps=args.max_steps, device=args.device, log_every=args.log_every,
          max_minutes=args.max_minutes, checkpoint_minutes=args.checkpoint_minutes)


if __name__ == "__main__":
    main()
