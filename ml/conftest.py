import json
from pathlib import Path

import numpy as np
import pytest

ML = Path(__file__).parent


def fake_windows(path: Path, per_session: int = 24, seed: int = 0) -> Path:
    """Small separable SYNTHETIC windows in the windows.npz contract: 3 persons x 3 sessions x 3 classes."""
    rng = np.random.default_rng(seed)
    t = np.arange(125) / 25
    rows = []
    for p in ("P1", "P2", "P3"):
        for s in range(3):
            for label in range(3):
                for k in range(per_session):
                    amp, hz, noise = [(0.5, 1.3, 0.6), (3.0, 1.9, 0.4), (0.0, 0.0, 0.05)][label]
                    wave = amp * np.sin(2 * np.pi * hz * t + rng.uniform(0, 6))
                    acc = np.array([0.4, 9.7, 1.2])[:, None] + wave + rng.normal(0, noise, (3, 125))
                    gyr = rng.normal(0, [0.12, 0.8, 0.02][label], (3, 125))
                    X = np.concatenate([acc, gyr, np.linalg.norm(acc, axis=0)[None], np.linalg.norm(gyr, axis=0)[None]])
                    speed = [7.5, 1.3, 0.1][label] if k % 2 else np.nan
                    rows.append((X, label, f"synth-{p}-{s}", p, f"synth-{p}", "POCKET", "BIKE" if label == 0 else "", speed, (label * per_session + k) * 2480))
    cols = list(zip(*rows))
    np.savez(
        path,
        X=np.stack(cols[0]).astype(np.float32), y=np.array(cols[1], np.int64), session=np.array(cols[2]),
        person=np.array(cols[3]), phone=np.array(cols[4]), position=np.array(cols[5]), vehicle=np.array(cols[6]),
        speed=np.array(cols[7], np.float32), t0=np.array(cols[8], np.int64),
    )
    return path


@pytest.fixture
def windows(tmp_path: Path) -> Path:
    return fake_windows(tmp_path / "windows.npz")


@pytest.fixture
def cfg(tmp_path: Path) -> Path:
    """A fast config writing everything under tmp_path."""
    c = json.loads((ML / "config.json").read_text())
    c["paths"] = {k: str(tmp_path / Path(v).name) for k, v in c["paths"].items()}
    c["cnn"] |= {"epochs": 3, "patience": 3}
    c["baseline"]["n_estimators"] = 30
    c["export"]["representative"] = 20
    c["evaluate"]["lopo"] = False
    out = tmp_path / "config.json"
    out.write_text(json.dumps(c))
    return out
