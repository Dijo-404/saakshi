"""Load and validate logger sessions: {phoneId}_{yyyyMMdd_HHmmss}.csv plus a .json sidecar (docs/ml.md section 1)."""

import json
import re
from dataclasses import dataclass, field
from pathlib import Path

import numpy as np
import pandas as pd

HEADER = "t_ms,ax,ay,az,gx,gy,gz,speed_mps,acc_m,is_mock,label,position,vehicle"
LABELS = ("VEHICLE", "WALKING", "STATIONARY")
POSITIONS = ("POCKET", "HOLDER", "BAG", "HAND")
VEHICLES = ("BIKE", "SCOOTER", "AUTO_CAR", "BUS")
IMU = ["ax", "ay", "az", "gx", "gy", "gz"]
IMU_HZ = 50
RATE_TOLERANCE = 0.2
MAX_BAD_ROWS = 0.01
MAX_GAP_MS = 1000
NAME = re.compile(r".+_\d{8}_\d{6}")
SIDECAR = {"phoneId": str, "model": str, "android": int, "person": str, "notes": str}


class Invalid(Exception):
    def __init__(self, problems: list[str]):
        super().__init__("; ".join(problems))
        self.problems = problems


@dataclass(frozen=True)
class Rows:
    t: np.ndarray
    imu: np.ndarray
    speed: np.ndarray
    mock: np.ndarray
    label: np.ndarray
    position: np.ndarray
    vehicle: np.ndarray
    warnings: list[str] = field(default_factory=list)


@dataclass(frozen=True)
class Session:
    name: str
    phone: str
    person: str
    model: str
    android: int
    notes: str
    rows: Rows

    @property
    def synthetic(self) -> bool:
        return self.notes.upper().startswith("SYNTHETIC")


def read(path: Path) -> Rows:
    """Parse a logger CSV: sorted by t_ms, duplicate timestamps and malformed rows dropped. Raises Invalid."""
    with open(path, encoding="utf-8-sig") as f:
        header = f.readline().strip()
        lines = sum(1 for line in f if line.strip())
    if header != HEADER:
        raise Invalid([f"header is {header[:80]!r}, expected {HEADER!r}"])
    if lines == 0:
        raise Invalid(["no data rows"])
    df = pd.read_csv(path, dtype=str, keep_default_na=False, on_bad_lines="skip", encoding="utf-8-sig").fillna("")
    t = pd.to_numeric(df["t_ms"], errors="coerce").to_numpy(np.float64)
    imu = df[IMU].apply(pd.to_numeric, errors="coerce").to_numpy(np.float64)
    ok = np.isfinite(t) & (t == np.floor(t)) & np.isfinite(imu).all(axis=1)
    bad = lines - int(ok.sum())
    problems, warnings = [], []
    if bad > MAX_BAD_ROWS * lines:
        problems.append(f"{bad} of {lines} rows malformed (limit {MAX_BAD_ROWS:.0%})")
    elif bad:
        warnings.append(f"dropped {bad} malformed rows")
    df, t, imu = df[ok], t[ok].astype(np.int64), imu[ok].astype(np.float32)
    if not len(t):
        raise Invalid(problems or ["no valid rows"])
    order = np.argsort(t, kind="stable")
    if np.any(np.diff(t) < 0):
        warnings.append("rows out of time order; sorted")
    t = t[order]
    keep = np.concatenate([[True], np.diff(t) > 0])
    if not keep.all():
        warnings.append(f"dropped {int((~keep).sum())} duplicate timestamps")
    pick = order[keep]
    label, position, vehicle = (df[c].str.strip().to_numpy(str)[pick] for c in ("label", "position", "vehicle"))
    problems += _vocab("label", label, LABELS) + _vocab("position", position, POSITIONS)
    moving = label == "VEHICLE"
    problems += _vocab("vehicle on VEHICLE rows", vehicle[moving], VEHICLES)
    problems += _vocab("vehicle on non-VEHICLE rows", vehicle[~moving], ("",))
    t = t[keep]
    dt = np.diff(t)
    steady = dt[dt <= MAX_GAP_MS]
    if steady.size == 0:
        problems.append("fewer than 2 IMU rows within 1 s of each other")
    else:
        rate = 1000 * steady.size / steady.sum()
        if abs(rate - IMU_HZ) > RATE_TOLERANCE * IMU_HZ:
            problems.append(f"IMU rate {rate:.1f} Hz, expected {IMU_HZ} Hz ± {RATE_TOLERANCE:.0%}")
    if problems:
        raise Invalid(problems)
    speed = pd.to_numeric(df["speed_mps"], errors="coerce").to_numpy(np.float32)[pick]
    mock = (df["is_mock"].str.strip() == "1").to_numpy(bool)[pick]
    return Rows(t, imu[pick], speed, mock, label, position, vehicle, warnings)


def _vocab(column: str, values: np.ndarray, allowed: tuple[str, ...]) -> list[str]:
    unknown = sorted(set(values.tolist()) - set(allowed))
    return [f"{column}: unexpected values {unknown[:5]}, allowed {list(allowed)}"] if unknown else []


def sidecar(path: Path) -> dict:
    """Read and validate the .json sidecar next to a session CSV. Raises Invalid."""
    side = path.with_suffix(".json")
    if not side.exists():
        raise Invalid([f"missing sidecar {side.name}"])
    try:
        meta = json.loads(side.read_text(encoding="utf-8"))
    except (json.JSONDecodeError, UnicodeDecodeError) as e:
        raise Invalid([f"sidecar is not valid JSON: {e}"]) from e
    if not isinstance(meta, dict):
        raise Invalid(["sidecar is not a JSON object"])
    problems = [
        f"sidecar field {key!r} missing or not {kind.__name__}"
        for key, kind in SIDECAR.items()
        if not isinstance(meta.get(key), kind) or isinstance(meta.get(key), bool)
    ]
    problems += [f"sidecar field {key!r} is empty" for key in ("phoneId", "person") if meta.get(key) == ""]
    if problems:
        raise Invalid(problems)
    return meta


def load(path: Path) -> Session:
    """Load one session with every problem collected into a single Invalid."""
    problems = [] if NAME.fullmatch(path.stem) else [f"file name {path.name!r} is not {{phoneId}}_{{yyyyMMdd_HHmmss}}.csv"]
    try:
        meta = sidecar(path)
    except Invalid as e:
        problems += e.problems
    try:
        rows = read(path)
    except Invalid as e:
        problems += e.problems
    if problems:
        raise Invalid(problems)
    return Session(path.stem, meta["phoneId"], meta["person"], meta["model"], meta["android"], meta["notes"], rows)


def load_dir(root: Path) -> tuple[list[Session], dict[str, list[str]]]:
    """Load every CSV under root; a bad file is skipped and its problems returned, never raised."""
    sessions, errors = [], {}
    for path in sorted(root.rglob("*.csv")):
        key = str(path.relative_to(root))
        try:
            sessions.append(load(path))
        except Invalid as e:
            errors[key] = e.problems
        except (OSError, UnicodeDecodeError, ValueError, pd.errors.ParserError) as e:
            errors[key] = [f"unreadable: {e}"]
    return sessions, errors
