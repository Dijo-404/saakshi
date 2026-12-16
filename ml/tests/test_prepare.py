import hashlib
import json
import subprocess
import sys
from pathlib import Path

import numpy as np
import pandas as pd
import pytest

import prepare
import synth
from core import coverage, io, signal

ML = Path(__file__).parents[1]


@pytest.fixture(scope="module")
def raw(tmp_path_factory) -> Path:
    root = tmp_path_factory.mktemp("raw")
    synth.dataset(root, persons=2, phones=2)
    return root


def test_synth_default_is_the_committed_demo_ride():
    committed = (ML / "data" / "sample" / "demo-ride.csv").read_bytes()
    assert hashlib.sha256(synth.demo().encode()).hexdigest() == hashlib.sha256(committed).hexdigest()


def test_synth_dataset_is_labelled_synthetic_and_valid(raw):
    sessions, errors = io.load_dir(raw)
    assert errors == {} and len(sessions) == 4
    assert all(s.synthetic and s.phone.startswith("synth-") for s in sessions)
    assert {s.person for s in sessions} == {"P1", "P2"}
    assert len({s.rows.position[0] for s in sessions}) > 1


def test_windows_match_contract(raw):
    data, sessions, _ = prepare.prepare(raw)
    n = len(data["y"])
    assert n > 0 and data["X"].shape == (n, 8, 125) and data["X"].dtype == np.float32
    assert data["y"].dtype == np.int64 and set(data["y"]) == {0, 1, 2}
    assert data["speed"].dtype == np.float32 and data["t0"].dtype == np.int64
    for key in prepare.TEXT:
        assert data[key].dtype.kind == "U" and len(data[key]) == n
    walking = data["y"] == io.LABELS.index("WALKING")
    assert np.nanmedian(data["speed"][walking]) < np.nanmedian(data["speed"][data["y"] == 0])


def test_windows_skip_edges_and_label_changes(tmp_path):
    rows = []
    for i in range(60 * 50):
        label = "VEHICLE" if i < 30 * 50 else "STATIONARY"
        gps = "8.0,5.0,0" if i % 250 == 0 else ",,"
        rows.append(f"{i * 20},0.1,9.8,0.2,0.0,0.0,0.0,{gps},{label},POCKET,{'BUS' if label == 'VEHICLE' else ''}")
    path = tmp_path / "p_20261216_100000.csv"
    path.write_text("\n".join([io.HEADER] + rows) + "\n")
    path.with_suffix(".json").write_text(json.dumps({"phoneId": "p", "model": "m", "android": 34, "person": "P1", "notes": ""}))
    w = prepare.session_windows(io.load(path))
    t0, t1 = w["t0"], w["t0"] + (signal.SIZE - 1) * 1000 // signal.HZ
    assert t0.min() >= 5000 and t1.max() <= 59_980 - 5000
    assert not np.any((t0 < 30_000 + 3000) & (t1 > 30_000 - 3000))
    assert set(w["y"][t1 < 30_000]) == {0} and set(w["y"][t0 > 30_000]) == {2}
    assert set(w["vehicle"][w["y"] == 0]) == {"BUS"}
    assert np.all(w["speed"][~np.isnan(w["speed"])] == 8.0)


def test_coverage_report_targets(raw):
    data, sessions, _ = prepare.prepare(raw)
    text = coverage.report(prepare.frame(data), "raw", len(sessions), 4, {"bad.csv": ["missing sidecar bad.json"]})
    assert "4 sessions (4 SYNTHETIC)" in text
    assert "| VEHICLE | ≥ 6 h total |" in text and "SHORT" in text
    assert "- `bad.csv`: missing sidecar bad.json" in text


def test_targets_pass_with_enough_spread():
    rows = []
    for phone in ("a", "b", "c"):
        for position in io.POSITIONS:
            rows += [("VEHICLE", phone, position, "BIKE" if position != "BAG" else "BUS")] * 1500
            rows += [("WALKING", phone, position, "")] * 800
            rows += [("STATIONARY", phone, position, "")] * 1000
    df = pd.DataFrame(rows, columns=["label", "phone", "position", "vehicle"]).assign(session="s", person="P1")
    assert [t for t in coverage.targets(df) if not t[3]] == []


def test_cli_writes_npz_and_report(raw, tmp_path):
    out, report = tmp_path / "windows.npz", tmp_path / "coverage.md"
    done = subprocess.run(
        [sys.executable, str(ML / "prepare.py"), "--raw", str(raw), "--out", str(out), "--report", str(report)],
        capture_output=True, text=True, check=True,
    )
    assert "SYNTHETIC" in done.stdout
    with np.load(out) as d:
        assert sorted(d.files) == sorted(["X", "y", "session", "person", "phone", "position", "vehicle", "speed", "t0"])
    assert report.read_text().startswith("# Data coverage")
