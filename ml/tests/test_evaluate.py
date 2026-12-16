import json

import numpy as np
import pytest

from evaluate import END, START, evaluate, write_report
from models.metrics import minutes, plot_confusion, smooth, summary


def test_summary_on_fixed_predictions():
    y = np.array([0, 0, 0, 0, 1, 1, 2, 2])
    pred = np.array([0, 0, 0, 1, 1, 1, 2, 0])
    s = summary(y, pred)
    assert s["confusion"] == [[3, 1, 0], [0, 2, 0], [1, 0, 1]]
    assert s["precision"] == {"VEHICLE": 0.75, "WALKING": 2 / 3, "STATIONARY": 1.0}
    assert s["recall"] == {"VEHICLE": 0.75, "WALKING": 1.0, "STATIONARY": 0.5}
    assert np.isclose(s["macro_f1"], (0.75 + 0.8 + 2 / 3) / 3)


def test_absent_class_scores_zero_not_nan():
    s = summary(np.array([0, 0]), np.array([0, 0]))
    assert s["recall"]["WALKING"] == 0.0 and np.isclose(s["macro_f1"], 1 / 3)


def test_smooth_drops_short_blips_and_keeps_ties():
    pred = np.array([0, 0, 0, 2, 0, 0, 1, 1, 1, 1, 1])
    assert smooth(pred).tolist() == [0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1]
    assert smooth(np.array([0, 1])).tolist() == [0, 0]


def test_minutes_per_class():
    m = minutes(np.array([0] * 48 + [2] * 24))
    assert np.isclose(m["VEHICLE"], 48 * 62 / 25 / 60) and m["WALKING"] == 0 and np.isclose(m["STATIONARY"], 24 * 62 / 25 / 60)


def test_report_keeps_hand_filled_numbers(tmp_path):
    report = tmp_path / "REPORT.md"
    write_report("first", report)
    text = report.read_text()
    assert text.startswith(f"{START}\nfirst\n{END}") and "_TBD_" in text
    report.write_text(text.replace("| Classifier latency per window, NPU | _TBD_", "| Classifier latency per window, NPU | 1.2 ms"))
    write_report("second", report)
    text = report.read_text()
    assert "second" in text and "first" not in text and "1.2 ms" in text


def test_confusion_png(tmp_path):
    out = tmp_path / "cm.png"
    plot_confusion([[3, 1, 0], [0, 2, 0], [1, 0, 1]], "test", out)
    assert out.read_bytes()[:4] == b"\x89PNG"


def test_refuses_an_export_from_another_run(tmp_path):
    (tmp_path / "metrics.json").write_text(json.dumps({"run_id": "aaa"}))
    (tmp_path / "export.json").write_text(json.dumps({"run_id": "bbb"}))
    with pytest.raises(SystemExit, match="holds run bbb, not aaa"):
        evaluate({}, {}, tmp_path, tmp_path / "activity_v1.tflite")
