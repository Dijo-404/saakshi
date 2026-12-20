import json
import subprocess
import sys
from pathlib import Path

import pytest

import pipeline as pl
from models import data
from pipeline import coverage, digest

ML = data.ML


def pipeline(cfg, *args: str) -> subprocess.CompletedProcess:
    return subprocess.run([sys.executable, "pipeline.py", "--config", str(cfg), *args], cwd=ML, capture_output=True, text=True, check=False)


def test_digest_tracks_content_and_config(tmp_path):
    f = tmp_path / "a.csv"
    f.write_text("1")
    first = digest([tmp_path], {"k": 1})
    assert digest([tmp_path], {"k": 1}) == first
    assert digest([tmp_path], {"k": 2}) != first
    f.write_text("2")
    assert digest([tmp_path], {"k": 1}) != first


def test_missing_raw_logs_fail(cfg):
    p = pipeline(cfg)
    assert p.returncode != 0 and "no raw logs" in p.stderr


def test_coverage_flags_a_class_missing_from_a_split(windows, cfg):
    pytest.importorskip("core.coverage", reason="ml/core/ (data side) not present in this checkout")
    d = data.windows(windows)
    keep = ~((d["person"] == "P3") & (d["y"] == 1))
    d = {k: v[keep] for k, v in d.items()}
    failed = [msg for ok, hard, msg in coverage(d, data.config(cfg)) if hard and not ok]
    assert failed == ["test WALKING: 0 windows (min 5)"]


def test_synthetic_end_to_end_then_cached(cfg):
    if not (ML / "prepare.py").exists() or "--dataset" not in (ML / "synth.py").read_text():
        pytest.skip("needs the data side (prepare.py, core/, synth.py --dataset) merged into ml/")
    p = pipeline(cfg, "--synthetic")
    assert p.returncode == 0, p.stdout[-3000:] + p.stderr[-3000:]
    print(p.stdout[p.stdout.index("stage      result"):])
    assert "SYNTHETIC DATA" in data.path(data.config(cfg), "report").read_text()
    again = pipeline(cfg, "--synthetic")
    assert again.returncode == 0
    for stage in ("synth", "prepare", "baseline", "train", "export", "evaluate"):
        assert f"[{stage}] cached" in again.stdout


@pytest.mark.parametrize("f1, installs", [(0.5, False), (0.95, True)])
def test_install_runs_only_after_gates_pass(cfg, windows, monkeypatch, f1, installs):
    c = data.config(cfg)
    data.path(c, "raw").mkdir()
    calls = {}

    def stage(self, name, cmd, key, outputs):
        calls[name] = cmd
        if name == "evaluate":
            run = Path(cmd[cmd.index("--run") + 1])
            run.mkdir(parents=True)
            (run / "evaluation.json").write_text(json.dumps({"models": {"GBT": {"macro_f1": 0.9}, "LiteRT int8 (shipped)": {"macro_f1": f1}}}))

    monkeypatch.setattr(pl.Runner, "stage", stage)
    monkeypatch.setattr(pl, "coverage", lambda d, cfg: [])
    monkeypatch.setattr(data, "synthetic", lambda d: False)
    monkeypatch.setattr(sys, "argv", ["pipeline.py", "--config", str(cfg), "--install"])
    if installs:
        pl.main()
    else:
        with pytest.raises(SystemExit, match="gates check failed"):
            pl.main()
    assert "--install" not in calls["export"]
    assert ("install" in calls) == installs
    if installs:
        assert calls["install"][0] == "export.py" and "--install" in calls["install"]
