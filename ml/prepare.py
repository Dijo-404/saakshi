"""Turn logger sessions into training windows (docs/ml.md section 4) and a data coverage report.

python ml/prepare.py --raw ml/data/raw --out ml/data/windows.npz --report ml/data/coverage.md
"""

import argparse
import sys
from pathlib import Path

import numpy as np
import pandas as pd

from core import coverage, io, signal

GUARD_MS = 3000
EDGE_MS = 5000
TEXT = ("session", "person", "phone", "position", "vehicle")


def session_windows(s: io.Session) -> dict[str, np.ndarray]:
    """Clean single-label windows: none within 3 s of a label, position or vehicle change or 5 s of either end."""
    r = s.rows
    X, t0, t1 = signal.windows(r.t, r.imu)
    changed = (r.label[1:] != r.label[:-1]) | (r.position[1:] != r.position[:-1]) | (r.vehicle[1:] != r.vehicle[:-1])
    change = r.t[1:][changed]
    near = np.searchsorted(change, t1 + GUARD_MS, "left") - np.searchsorted(change, t0 - GUARD_MS, "right")
    keep = (near == 0) & (t0 >= r.t[0] + EDGE_MS) & (t1 <= r.t[-1] - EDGE_MS)
    X, t0, t1 = X[keep], t0[keep], t1[keep]
    row = np.searchsorted(r.t, t0, "right") - 1
    fix = np.isfinite(r.speed) & ~r.mock
    ft, fs = r.t[fix], r.speed[fix]
    lo, hi = np.searchsorted(ft, t0, "left"), np.searchsorted(ft, t1, "right")
    n = len(t0)
    return {
        "X": X,
        "y": np.array([io.LABELS.index(v) for v in r.label[row]], np.int64),
        "session": np.full(n, s.name),
        "person": np.full(n, s.person),
        "phone": np.full(n, s.phone),
        "position": r.position[row],
        "vehicle": r.vehicle[row],
        "speed": np.array([np.median(fs[a:b]) if b > a else np.nan for a, b in zip(lo, hi)], np.float32),
        "t0": t0.astype(np.int64),
    }


def prepare(raw: Path) -> tuple[dict[str, np.ndarray], list[io.Session], dict[str, list[str]]]:
    sessions, errors = io.load_dir(raw)
    parts = [session_windows(s) for s in sessions]
    empty = {
        "X": np.zeros((0, len(signal.CHANNELS), signal.SIZE), np.float32),
        "y": np.zeros(0, np.int64),
        "speed": np.zeros(0, np.float32),
        "t0": np.zeros(0, np.int64),
        **{k: np.zeros(0, str) for k in TEXT},
    }
    data = {k: np.concatenate([p[k] for p in parts] + [v]) for k, v in empty.items()}
    return data, sessions, errors


def frame(data: dict[str, np.ndarray]) -> pd.DataFrame:
    return pd.DataFrame({"label": np.array(io.LABELS)[data["y"]], **{k: data[k] for k in TEXT}})


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--raw", type=Path, required=True, help="directory of logger CSVs with .json sidecars")
    parser.add_argument("--out", type=Path, default=Path(__file__).parent / "data" / "windows.npz")
    parser.add_argument("--report", type=Path, help="also write the coverage report here")
    args = parser.parse_args()
    if not args.raw.is_dir():
        sys.exit(f"--raw {args.raw} is not a directory")

    data, sessions, errors = prepare(args.raw)
    for s in sessions:
        for w in s.rows.warnings:
            print(f"warning {s.name}: {w}", file=sys.stderr)
    for name, problems in errors.items():
        print(f"skipped {name}: " + "; ".join(problems), file=sys.stderr)
    synthetic = sum(s.synthetic for s in sessions)
    text = coverage.report(frame(data), str(args.raw), len(sessions), synthetic, errors)
    print(text)
    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(text)
    if len(data["y"]) == 0:
        sys.exit("no usable windows; nothing written")
    args.out.parent.mkdir(parents=True, exist_ok=True)
    np.savez_compressed(args.out, **data)
    tag = f" ({synthetic} of {len(sessions)} sessions SYNTHETIC)" if synthetic else ""
    print(f"wrote {len(data['y'])} windows from {len(sessions)} sessions to {args.out}{tag}")


if __name__ == "__main__":
    main()
