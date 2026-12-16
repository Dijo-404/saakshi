import random

import numpy as np
import torch
from torch import nn


class Net(nn.Module):
    def __init__(self, classes: int = 3, dropout: float = 0.3):
        super().__init__()

        def block(i: int, o: int, k: int, pool: bool) -> list[nn.Module]:
            return [nn.Conv1d(i, o, k), nn.BatchNorm1d(o), nn.ReLU()] + ([nn.MaxPool1d(2)] if pool else [])

        self.features = nn.Sequential(*block(8, 32, 5, True), *block(32, 64, 5, True), *block(64, 64, 3, False))
        self.head = nn.Sequential(nn.Dropout(dropout), nn.Linear(64, classes))

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        return self.head(self.features(x).mean(dim=2))


def seed_all(seed: int, threads: int) -> None:
    torch.set_num_threads(threads)
    random.seed(seed)
    np.random.seed(seed)
    torch.manual_seed(seed)
    torch.use_deterministic_algorithms(True)


def norm(X: np.ndarray) -> tuple[np.ndarray, np.ndarray]:
    mean = X.mean(axis=(0, 2))
    std = X.std(axis=(0, 2))
    return mean.astype(np.float32), np.where(std < 1e-6, 1.0, std).astype(np.float32)


def standardise(X: np.ndarray, mean: np.ndarray, std: np.ndarray) -> np.ndarray:
    return ((X - mean[None, :, None]) / std[None, :, None]).astype(np.float32)


def rotations(n: int, gen: torch.Generator) -> torch.Tensor:
    q = torch.randn(n, 4, generator=gen)
    w, x, y, z = (q / q.norm(dim=1, keepdim=True)).unbind(1)
    return torch.stack([
        1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w),
        2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w),
        2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y),
    ], dim=1).view(n, 3, 3)


def augment(raw: torch.Tensor, gen: torch.Generator, scale: tuple[float, float], max_shift: int) -> torch.Tensor:
    n = len(raw)
    r = rotations(n, gen)
    k = torch.empty(n, 1, 1).uniform_(*scale, generator=gen)
    acc = k * (r @ raw[:, 0:3])
    gyr = k * (r @ raw[:, 3:6])
    out = torch.cat([acc, gyr, acc.norm(dim=1, keepdim=True), gyr.norm(dim=1, keepdim=True)], dim=1)
    shifts = torch.randint(-max_shift, max_shift + 1, (n, 1), generator=gen)
    t = (torch.arange(out.shape[2]) - shifts) % out.shape[2]
    return out.gather(2, t[:, None, :].expand_as(out))
