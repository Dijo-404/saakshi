import json
from pathlib import Path

import numpy as np
import pytest

from core import io

META = {"phoneId": "test-phone", "model": "Test", "android": 34, "person": "P1", "notes": ""}


def session(tmp: Path, rows: list[str] | None = None, meta: dict | None = META, name="test-phone_20261216_100000"):
    if rows is None:
        rows = [f"{1000 + i * 20},0.1,9.8,0.2,0.0,0.0,0.0,,,,STATIONARY,POCKET," for i in range(500)]
        rows[250] = rows[250].replace(",,,,", ",1.5,6.0,1,")
    path = tmp / f"{name}.csv"
    path.write_text("\n".join([io.HEADER] + rows) + "\n")
    if meta is not None:
        path.with_suffix(".json").write_text(json.dumps(meta))
    return path


def problems(path: Path) -> str:
    with pytest.raises(io.Invalid) as e:
        io.load(path)
    return " | ".join(e.value.problems)


def test_loads_valid_session(tmp_path):
    s = io.load(session(tmp_path))
    assert (s.name, s.phone, s.person, s.android, s.synthetic) == ("test-phone_20261216_100000", "test-phone", "P1", 34, False)
    r = s.rows
    assert r.t.dtype == np.int64 and r.imu.shape == (500, 6) and r.imu.dtype == np.float32
    assert np.isnan(r.speed).sum() == 499 and r.speed[250] == pytest.approx(1.5) and r.mock[250]
    assert set(r.label) == {"STATIONARY"} and r.warnings == []


def test_sorts_and_drops_duplicates_and_few_bad_rows(tmp_path):
    rows = [f"{1000 + i * 20},0.1,9.8,0.2,0.0,0.0,0.0,,,,WALKING,HAND," for i in range(500)]
    rows[10], rows[11] = rows[11], rows[10]
    rows.insert(20, rows[20])
    rows.insert(30, "1000600,x,9.8,0.2,0.0,0.0,0.0,,,,WALKING,HAND,")
    r = io.load(session(tmp_path, rows)).rows
    assert len(r.t) == 500 and np.all(np.diff(r.t) > 0)
    assert r.warnings == ["dropped 1 malformed rows", "rows out of time order; sorted", "dropped 1 duplicate timestamps"]


def test_rejects_wrong_header(tmp_path):
    path = session(tmp_path)
    path.write_text(path.read_text().replace("t_ms,", "time,", 1))
    assert "header is" in problems(path)


def test_rejects_unknown_vocabulary(tmp_path):
    rows = [f"{1000 + i * 20},0,9.8,0,0,0,0,,,,RUNNING,DESK,BIKE" for i in range(100)]
    text = problems(session(tmp_path, rows))
    assert "label: unexpected values ['RUNNING']" in text
    assert "position: unexpected values ['DESK']" in text
    assert "vehicle on non-VEHICLE rows: unexpected values ['BIKE']" in text


def test_vehicle_rows_need_a_vehicle(tmp_path):
    rows = [f"{1000 + i * 20},0,9.8,0,0,0,0,,,,VEHICLE,HOLDER," for i in range(100)]
    assert "vehicle on VEHICLE rows: unexpected values ['']" in problems(session(tmp_path, rows))


def test_rejects_wrong_rate(tmp_path):
    rows = [f"{1000 + i * 10},0,9.8,0,0,0,0,,,,WALKING,BAG," for i in range(100)]
    assert "IMU rate 100.0 Hz" in problems(session(tmp_path, rows))


def test_rejects_many_malformed_rows(tmp_path):
    rows = [f"{1000 + i * 20},0,9.8,0,0,0,{'nan' if i % 10 == 0 else 0},,,,WALKING,BAG," for i in range(100)]
    assert "10 of 100 rows malformed" in problems(session(tmp_path, rows))


def test_sidecar_and_name_problems_are_collected(tmp_path):
    assert "missing sidecar" in problems(session(tmp_path, meta=None))
    text = problems(session(tmp_path, meta={**META, "android": "14", "person": ""}, name="badname"))
    assert "file name 'badname.csv'" in text
    assert "'android' missing or not int" in text
    assert "'person' is empty" in text


def test_load_dir_skips_and_reports_bad_files(tmp_path):
    session(tmp_path)
    session(tmp_path, meta=None, name="other_20261216_110000")
    (tmp_path / "junk_20261216_120000.csv").write_bytes(b"\xff\xfe\x00garbage")
    sessions, errors = io.load_dir(tmp_path)
    assert [s.name for s in sessions] == ["test-phone_20261216_100000"]
    assert sorted(errors) == ["junk_20261216_120000.csv", "other_20261216_110000.csv"]


def test_load_dir_reports_a_file_with_only_garbage_rows(tmp_path):
    session(tmp_path)
    session(tmp_path, ["x,y,z"] * 50, name="garbage_20261216_130000")
    sessions, errors = io.load_dir(tmp_path)
    assert [s.name for s in sessions] == ["test-phone_20261216_100000"]
    assert errors == {"garbage_20261216_130000.csv": ["50 of 50 rows malformed (limit 1%)"]}
