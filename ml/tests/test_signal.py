import json
from pathlib import Path

import numpy as np
import pytest

from core import io, signal

FIXTURES = Path(__file__).parent / "fixtures"


def imu(values) -> np.ndarray:
    v = np.asarray(values, np.float32)
    return np.stack([v, 0 * v, 0 * v, 0 * v, 0 * v, v], axis=1)


def test_fifty_hz_to_uniform_twenty_five():
    (grid, values), = signal.resample(1000 + np.arange(50) * 20, imu(np.arange(50)))
    assert grid.tolist() == [1000 + k * 40 for k in range(25)]
    assert values[:, 0].tolist() == [k * 2.0 for k in range(25)]


def test_interpolates_between_jittered_samples():
    (grid, values), = signal.resample(np.array([0, 100]), imu([0, 10]))
    assert grid.tolist() == [0, 40, 80]
    assert values[1, 0] == pytest.approx(4)
    assert values[2, 5] == pytest.approx(8)


def test_gap_restarts_grid_at_next_sample():
    runs = signal.resample(np.array([0, 5000, 5050]), imu([0, 1, 1]))
    assert [g.tolist() for g, _ in runs] == [[0], [5000, 5040]]


def test_rejects_unsorted_or_duplicate_times():
    with pytest.raises(ValueError):
        signal.resample(np.array([0, 0, 20]), imu([0, 1, 2]))


def test_window_size_stride_and_channels():
    n = 125 + 62 * 2
    v = np.zeros((n, 6), np.float32)
    v[:, 0], v[:, 1], v[:, 5] = 3, 4, np.arange(n)
    X, t0, t1 = signal.windows(np.arange(n) * 40, v)
    assert X.shape == (3, 8, 125) and X.dtype == np.float32
    assert t0.tolist() == [0, 62 * 40, 124 * 40]
    assert t1.tolist() == [124 * 40, 186 * 40, 248 * 40]
    assert X[-1, 6, 0] == pytest.approx(5)
    assert X[-1, 7, 0] == pytest.approx(124)
    assert X[-1, 5, 124] == pytest.approx(248)


def test_window_buffer_restarts_after_gap():
    t = np.concatenate([np.arange(200) * 40, 20_000 + np.arange(200) * 40])
    _, t0, _ = signal.windows(t, np.zeros((400, 6), np.float32))
    assert t0.tolist() == [0, 62 * 40, 20_000, 20_000 + 62 * 40]


def test_matches_kotlin_parity_fixture():
    rows = io.read(FIXTURES / "parity.csv")
    X, t0, t1 = signal.windows(rows.t, rows.imu)
    expected = json.loads((FIXTURES / "parity.json").read_text())["windows"]
    assert [w["start"] for w in expected] == t0.tolist()
    assert [w["end"] for w in expected] == t1.tolist()
    np.testing.assert_allclose(X, np.array([w["data"] for w in expected], np.float32), atol=1e-4)
