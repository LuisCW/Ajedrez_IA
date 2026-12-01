"""
Red neuronal: ResNet pequeña condicionada por Elo.

Entrada : planos de la posición + cubo de Elo de quien mueve + cubo de Elo del rival.
Salidas : política (4096 = origen x destino), pieza de promoción (4) y
          resultado esperado para quien mueve (derrota / tablas / victoria).

El Elo se inyecta en cada bloque residual con FiLM (escala y sesgo por canal),
de modo que la misma red juega "como un 900" o "como un 2000" según se le pida.
"""

from __future__ import annotations

import os
import uuid

import torch
import torch.nn as nn
import torch.nn.functional as F

from .encoding import NUM_ELO_TOKENS, NUM_PLANES, POLICY_SIZE

DEFAULT_CONFIG = {
    "planes": NUM_PLANES,
    "channels": 96,
    "blocks": 6,
    "elo_tokens": NUM_ELO_TOKENS,
    "elo_dim": 32,
    "cond_dim": 64,
}


class FiLMResidualBlock(nn.Module):
    def __init__(self, channels: int, cond_dim: int):
        super().__init__()
        self.conv1 = nn.Conv2d(channels, channels, 3, padding=1, bias=False)
        self.bn1 = nn.BatchNorm2d(channels)
        self.conv2 = nn.Conv2d(channels, channels, 3, padding=1, bias=False)
        self.bn2 = nn.BatchNorm2d(channels)
        self.film = nn.Linear(cond_dim, 2 * channels)
        nn.init.zeros_(self.film.weight)
        nn.init.zeros_(self.film.bias)

    def forward(self, x, cond):
        out = F.relu(self.bn1(self.conv1(x)))
        out = self.bn2(self.conv2(out))
        gamma, beta = self.film(cond).chunk(2, dim=1)
        out = out * (1.0 + gamma[:, :, None, None]) + beta[:, :, None, None]
        return F.relu(out + x)


class HumanChessNet(nn.Module):
    def __init__(self, config: dict | None = None):
        super().__init__()
        self.config = {**DEFAULT_CONFIG, **(config or {})}
        c = self.config
        ch = c["channels"]

        self.emb_self = nn.Embedding(c["elo_tokens"], c["elo_dim"])
        self.emb_opp = nn.Embedding(c["elo_tokens"], c["elo_dim"])
        self.cond = nn.Sequential(
            nn.Linear(2 * c["elo_dim"], c["cond_dim"]),
            nn.ReLU(),
            nn.Linear(c["cond_dim"], c["cond_dim"]),
            nn.ReLU(),
        )

        self.stem = nn.Sequential(
            nn.Conv2d(c["planes"], ch, 3, padding=1, bias=False),
            nn.BatchNorm2d(ch),
            nn.ReLU(),
        )
        self.blocks = nn.ModuleList(FiLMResidualBlock(ch, c["cond_dim"]) for _ in range(c["blocks"]))

        # Política totalmente convolucional: 64 planos "destino" sobre 64 casillas "origen"
        self.policy_head = nn.Sequential(
            nn.Conv2d(ch, ch, 3, padding=1, bias=False),
            nn.BatchNorm2d(ch),
            nn.ReLU(),
            nn.Conv2d(ch, 64, 1),
        )
        self.promo_head = nn.Sequential(
            nn.Conv2d(ch, 8, 1, bias=False),
            nn.BatchNorm2d(8),
            nn.ReLU(),
            nn.Flatten(),
            nn.Linear(8 * 64, 4),
        )
        self.value_head = nn.Sequential(
            nn.Conv2d(ch, 8, 1, bias=False),
            nn.BatchNorm2d(8),
            nn.ReLU(),
            nn.Flatten(),
            nn.Linear(8 * 64, 128),
            nn.ReLU(),
            nn.Linear(128, 3),
        )

    def condition(self, elo_self, elo_opp, self_vector=None):
        """Vector de condicionamiento. `self_vector` sustituye al embedding propio (nivel Personalizado)."""
        e_self = self.emb_self(elo_self) if self_vector is None else self_vector
        return self.cond(torch.cat([e_self, self.emb_opp(elo_opp)], dim=1))

    def forward(self, planes, elo_self, elo_opp, self_vector=None):
        """
        planes   : float [N, 20, 8, 8]
        elo_self : long  [N] cubo de Elo de quien mueve
        elo_opp  : long  [N] cubo de Elo del rival
        Devuelve (política [N, 4096], promoción [N, 4], valor [N, 3]) como logits.
        """
        cond = self.condition(elo_self, elo_opp, self_vector)
        x = self.stem(planes)
        for block in self.blocks:
            x = block(x, cond)

        n = planes.shape[0]
        # [N, destino, origen] -> [N, origen, destino] -> índice origen*64 + destino
        policy = self.policy_head(x).view(n, 64, 64).transpose(1, 2).reshape(n, POLICY_SIZE)
        return policy, self.promo_head(x), self.value_head(x)


# --------------------------------------------------------------------------
# Guardar / cargar
# --------------------------------------------------------------------------

def new_model_id() -> str:
    return uuid.uuid4().hex[:12]


def save_model(model: HumanChessNet, path: str, **extra) -> None:
    """Guarda pesos + configuración de forma atómica (escribe a un temporal y renombra)."""
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    payload = {"config": model.config, "state_dict": model.state_dict(), **extra}
    tmp = f"{path}.tmp"
    torch.save(payload, tmp)
    os.replace(tmp, path)


def load_checkpoint(path: str) -> dict:
    return torch.load(path, map_location="cpu", weights_only=True)


def load_model(path: str, device="cpu"):
    """Devuelve (modelo en modo eval, metadatos del checkpoint)."""
    checkpoint = load_checkpoint(path)
    model = HumanChessNet(checkpoint["config"])
    model.load_state_dict(checkpoint["state_dict"])
    model.to(device).eval()
    meta = {k: v for k, v in checkpoint.items() if k != "state_dict"}
    return model, meta


def count_parameters(model: nn.Module) -> int:
    return sum(p.numel() for p in model.parameters())
