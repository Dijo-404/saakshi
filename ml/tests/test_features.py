import numpy as np

from models.features import BANDS, NAMES, features


def window(**channels: np.ndarray) -> np.ndarray:
    order = ["ax", "ay", "az", "gx", "gy", "gz", "a", "g"]
    X = np.zeros((1, 8, 125), np.float32)
    for name, values in channels.items():
        X[0, order.index(name)] = values
    return X


def test_shape_matches_names():
    F = features(np.zeros((3, 8, 125), np.float32), np.full(3, np.nan, np.float32))
    assert F.shape == (3, len(NAMES)) == (3, 8 * 8 + 2 * len(BANDS) + 1)


def test_stats_on_a_ramp():
    ramp = np.arange(125, dtype=np.float32)
    F = dict(zip(NAMES, features(window(ax=ramp), np.array([4.2], np.float32))[0]))
    assert F["ax_mean"] == 62
    assert F["ax_min"] == 0 and F["ax_max"] == 124
    assert np.isclose(F["ax_p10"], 12.4) and np.isclose(F["ax_p50"], 62) and np.isclose(F["ax_p90"], 111.6)
    assert np.isclose(F["ax_std"], ramp.std())
    assert np.isclose(F["ax_zcr"], 1 / 124)
    assert np.isclose(F["speed"], 4.2)


def test_constant_signal_has_no_motion():
    F = dict(zip(NAMES, features(window(a=np.full(125, 9.81)), np.array([np.nan], np.float32))[0]))
    assert np.isclose(F["a_std"], 0, atol=1e-5) and F["a_zcr"] == 0
    assert all(np.isclose(F[f"a_fft_{lo}_{hi}"], 0, atol=1e-8) for lo, hi in BANDS)
    assert np.isnan(F["speed"])


def test_two_hertz_lands_in_the_1_3_band():
    t = np.arange(125) / 25
    F = dict(zip(NAMES, features(window(a=9.81 + np.sin(2 * np.pi * 2 * t), g=np.sin(2 * np.pi * 8 * t)), np.array([0.0], np.float32))[0]))
    a = [F[f"a_fft_{lo}_{hi}"] for lo, hi in BANDS]
    g = [F[f"g_fft_{lo}_{hi}"] for lo, hi in BANDS]
    assert np.argmax(a) == 1 and a[1] > 0.99 * sum(a)
    assert np.argmax(g) == 3 and g[3] > 0.99 * sum(g)
    assert np.isclose(F["a_zcr"], 20 / 124, atol=1 / 124)
