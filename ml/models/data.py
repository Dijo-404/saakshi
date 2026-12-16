import json
from pathlib import Path

import numpy as np

from core.split import split as core_split

ML = Path(__file__).resolve().parent.parent
LABELS = ["VEHICLE", "WALKING", "STATIONARY"]
WINDOW_S = 62 / 25
KEYS = ("X", "y", "session", "person", "phone", "position", "vehicle", "speed", "t0")


def config(path: Path | None = None) -> dict:
    return json.loads((path or ML / "config.json").read_text())


def path(cfg: dict, key: str) -> Path:
    return ML / cfg["paths"][key]


def windows(file: Path) -> dict[str, np.ndarray]:
    with np.load(file, allow_pickle=False) as z:
        missing = [k for k in KEYS if k not in z]
        if missing:
            raise ValueError(f"{file}: missing keys {missing}")
        d = {k: z[k] for k in KEYS}
    n = len(d["y"])
    if d["X"].ndim != 3 or d["X"].shape[1:] != (8, 125):
        raise ValueError(f"{file}: X has shape {d['X'].shape}, expected [N, 8, 125]")
    if any(len(v) != n for v in d.values()):
        raise ValueError(f"{file}: arrays differ in length")
    if n and (d["y"].min() < 0 or d["y"].max() >= len(LABELS)):
        raise ValueError(f"{file}: labels outside 0..{len(LABELS) - 1}")
    d["X"] = d["X"].astype(np.float32)
    d["speed"] = d["speed"].astype(np.float32)
    return d


def synthetic(d: dict[str, np.ndarray]) -> bool:
    return any("synth" in s.lower() for s in np.concatenate([d["phone"], d["session"]]))


def split(d: dict[str, np.ndarray], test_person: str, val_fraction: float, seed: int) -> dict[str, np.ndarray]:
    rest = set(d["session"][d["person"] != test_person])
    if len(rest) < 2:
        raise ValueError(f"need >= 2 sessions outside {test_person} for train and val, found {len(rest)}")
    part = core_split(d["session"], d["person"], test_person, val_fraction, seed)
    return {k: np.flatnonzero(part == k) for k in ("train", "val", "test")}


def latest_run(runs: Path) -> Path:
    found = sorted(runs.glob("*/model.pt"), key=lambda p: p.stat().st_mtime)
    if not found:
        raise FileNotFoundError(f"no trained run in {runs}; run train_cnn.py first")
    return found[-1].parent
