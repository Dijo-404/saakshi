import numpy as np

HZ = 25
CHANNELS = ["ax", "ay", "az", "gx", "gy", "gz", "a", "g"]
STATS = ["mean", "std", "min", "max", "p10", "p50", "p90", "zcr"]
BANDS = [(0, 1), (1, 3), (3, 6), (6, 12.5)]
NAMES = (
    [f"{c}_{s}" for c in CHANNELS for s in STATS]
    + [f"{c}_fft_{lo}_{hi}" for c in ("a", "g") for lo, hi in BANDS]
    + ["speed"]
)


def features(X: np.ndarray, speed: np.ndarray) -> np.ndarray:
    mean = X.mean(axis=2)
    centred = X - mean[..., None]
    p10, p50, p90 = np.percentile(X, [10, 50, 90], axis=2)
    zcr = (np.diff(np.signbit(centred), axis=2) != 0).mean(axis=2)
    stats = np.stack([mean, X.std(axis=2), X.min(axis=2), X.max(axis=2), p10, p50, p90, zcr], axis=2)
    freqs = np.fft.rfftfreq(X.shape[2], 1 / HZ)
    power = np.abs(np.fft.rfft(centred[:, 6:8], axis=2)) ** 2 / X.shape[2]
    last = len(BANDS) - 1
    bands = [
        power[:, :, (freqs >= lo) & ((freqs < hi) if i < last else (freqs <= hi))].sum(axis=2)
        for i, (lo, hi) in enumerate(BANDS)
    ]
    fft = np.stack(bands, axis=2)
    return np.concatenate([stats.reshape(len(X), -1), fft.reshape(len(X), -1), speed[:, None]], axis=1).astype(np.float32)
