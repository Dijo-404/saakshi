"""Session-level splits (docs/ml.md section 4.7): one person is test, 15% of the other sessions val, the rest train."""

import numpy as np

SEED = 0
VAL = 0.15


def split(session: np.ndarray, person: np.ndarray, test_person: str, val: float = VAL, seed: int = SEED) -> np.ndarray:
    """Per-window "train" / "val" / "test". Whole sessions move together so no window leaks across splits."""
    pairs = {(s, p) for s, p in zip(session.tolist(), person.tolist())}
    if len({s for s, _ in pairs}) != len(pairs):
        raise ValueError("a session belongs to more than one person")
    if test_person not in {p for _, p in pairs}:
        raise ValueError(f"no sessions for test person {test_person!r}")
    rest = np.unique(session[person != test_person])
    n_val = max(1, round(val * len(rest))) if len(rest) > 1 else 0
    chosen = np.random.default_rng(seed).permutation(rest)[:n_val]
    out = np.full(len(session), "train", dtype="<U5")
    out[np.isin(session, chosen)] = "val"
    out[person == test_person] = "test"
    return out
