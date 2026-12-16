"""Resampling and windowing that match shared/.../shift/{Resampler,Windower}.kt and the gap reset in rider Pipeline.kt.

All arithmetic is float32 in the same operation order as the Kotlin code, so windows agree to float rounding.
"""

import numpy as np

HZ = 25
MAX_GAP_MS = 1000
SIZE = 125
STRIDE = 62
CHANNELS = ("ax", "ay", "az", "gx", "gy", "gz", "|a|", "|g|")


def resample(t: np.ndarray, imu: np.ndarray, hz: int = HZ) -> list[tuple[np.ndarray, np.ndarray]]:
    """Strictly increasing t (ms) and imu [n,6] -> one (grid ms int64, values float32 [m,6]) per gap-free run."""
    if np.any(np.diff(t) <= 0):
        raise ValueError("timestamps must be strictly increasing")
    cuts = np.flatnonzero(np.diff(t) > MAX_GAP_MS) + 1
    return [_grid(a, b.astype(np.float32), hz) for a, b in zip(np.split(t, cuts), np.split(imu, cuts))]


def _grid(t: np.ndarray, v: np.ndarray, hz: int) -> tuple[np.ndarray, np.ndarray]:
    index = np.arange(1, (t[-1] - t[0]) * hz // 1000 + 2, dtype=np.int64)
    grid = t[0] + index * 1000 // hz
    grid = grid[grid <= t[-1]]
    b = np.searchsorted(t, grid, side="left")
    a = b - 1
    f = (grid - t[a]).astype(np.float32) / (t[b] - t[a]).astype(np.float32)
    values = v[a] + (v[b] - v[a]) * f[:, None]
    return np.concatenate([t[:1], grid]), np.concatenate([v[:1], values])


def channels(values: np.ndarray) -> np.ndarray:
    """[m,6] -> [8,m]: ax, ay, az, gx, gy, gz, |a|, |g|."""
    c = values.T
    acc = np.sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2])
    gyr = np.sqrt(c[3] * c[3] + c[4] * c[4] + c[5] * c[5])
    return np.concatenate([c, acc[None], gyr[None]]).astype(np.float32)


def windows(t: np.ndarray, imu: np.ndarray) -> tuple[np.ndarray, np.ndarray, np.ndarray]:
    """Every window the app classifies: X float32 [N,8,125], first and last sample ms. The buffer restarts at each gap."""
    xs, starts, ends = [], [], []
    for grid, values in resample(t, imu):
        first = np.arange(0, len(grid) - SIZE + 1, STRIDE)
        if first.size == 0:
            continue
        view = np.lib.stride_tricks.sliding_window_view(channels(values), SIZE, axis=1)
        xs.append(view[:, first].transpose(1, 0, 2))
        starts.append(grid[first])
        ends.append(grid[first + SIZE - 1])
    if not xs:
        return np.zeros((0, len(CHANNELS), SIZE), np.float32), np.zeros(0, np.int64), np.zeros(0, np.int64)
    return np.ascontiguousarray(np.concatenate(xs)), np.concatenate(starts), np.concatenate(ends)
