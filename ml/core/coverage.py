"""Coverage of prepared windows against the data targets in docs/ml.md section 3, as Markdown."""

import pandas as pd

from core import io, signal

WINDOW_HOURS = signal.STRIDE / signal.HZ / 3600
MIN_HOURS = 0.25


def table(df: pd.DataFrame) -> pd.DataFrame:
    """Hours per class, phone, position and vehicle."""
    return (
        df.groupby(["label", "phone", "position", "vehicle"])
        .agg(sessions=("session", "nunique"), hours=("session", "size"))
        .assign(hours=lambda t: t.hours * WINDOW_HOURS)
        .reset_index()
    )


def targets(df: pd.DataFrame) -> list[tuple[str, str, str, bool]]:
    """(class, target, actual, met) per docs/ml.md section 3."""
    rows = []

    def hours(label: str, target: str, need: float, **match: str):
        d = df[df.label == label]
        for key, value in match.items():
            d = d[d[key] == value]
        h = len(d) * WINDOW_HOURS
        rows.append((label, target, f"{h:.2f} h", h >= need))

    def spread(label: str, target: str, need: int, key: str):
        per = df[df.label == label].groupby(key).size() * WINDOW_HOURS
        n = int((per >= MIN_HOURS).sum())
        rows.append((label, target, str(n), n >= need))

    for label, total, positions in (("VEHICLE", 6, None), ("WALKING", 2, 2), ("STATIONARY", 3, len(io.POSITIONS))):
        hours(label, f"≥ {total} h total", total)
        spread(label, "≥ 3 phones", 3, "phone")
        if positions:
            spread(label, f"≥ {positions} positions", positions, "position")
    for position in ("POCKET", "HOLDER"):
        hours("VEHICLE", f"{position} ≥ 1.5 h", 1.5, position=position)
    spread("VEHICLE", "≥ 2 vehicle types", 2, "vehicle")
    return rows


def report(df: pd.DataFrame, raw: str, sessions: int, synthetic: int, errors: dict[str, list[str]]) -> str:
    """df has one row per window with columns label, session, person, phone, position, vehicle."""
    lines = [
        "# Data coverage",
        "",
        f"From `{raw}`: {sessions} sessions ({synthetic} SYNTHETIC), {len(df)} windows, {len(errors)} files skipped.",
        (
            f"Hours are usable windows × {signal.STRIDE / signal.HZ:.2f} s after trimming. A phone, position or vehicle "
            f"counts toward a target once it has ≥ {MIN_HOURS * 60:.0f} min of that class."
        ),
        "",
        "## Targets (docs/ml.md §3)",
        "",
        "| Class | Target | Actual | Status |",
        "|---|---|---|---|",
    ]
    lines += [f"| {c} | {t} | {a} | {'PASS' if ok else 'SHORT'} |" for c, t, a, ok in targets(df)]
    lines += ["", "## Hours by class, phone, position, vehicle", "", "| Class | Phone | Position | Vehicle | Sessions | Hours |"]
    lines += ["|---|---|---|---|---|---|"]
    lines += [
        f"| {r.label} | {r.phone} | {r.position} | {r.vehicle or '-'} | {r.sessions} | {r.hours:.2f} |"
        for r in table(df).itertuples()
    ]
    by_person = df.groupby(["person", "label"]).size().unstack(fill_value=0).reindex(columns=list(io.LABELS), fill_value=0)
    lines += ["", "## Hours by person", "", "| Person | " + " | ".join(io.LABELS) + " |", "|---" * (len(io.LABELS) + 1) + "|"]
    lines += [f"| {p} | " + " | ".join(f"{n * WINDOW_HOURS:.2f}" for n in row) + " |" for p, row in by_person.iterrows()]
    if errors:
        lines += ["", "## Skipped files", ""]
        lines += [f"- `{name}`: " + "; ".join(problems) for name, problems in errors.items()]
    return "\n".join(lines) + "\n"
