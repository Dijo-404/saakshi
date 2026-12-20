import json
import subprocess
import sys

import numpy as np
import torch

from export import convert_float, quantize_int8
from models import data, lite
from models.cnn import Net, seed_all

ML = data.ML


def test_tflite_io_contract_and_agreement(tmp_path):
    seed_all(0, 1)
    model = Net().eval()
    x = np.random.default_rng(0).normal(size=(40, 8, 125)).astype(np.float32)
    f32 = convert_float(model, tmp_path / "float32.tflite")
    with torch.no_grad():
        ref = model(torch.from_numpy(x)).numpy()
    assert np.abs(lite.logits(f32, x) - ref).max() < 1e-4
    i8 = quantize_int8(f32, x[:20], tmp_path / "int8.tflite")
    out = lite.logits(i8, x)
    assert out.shape == (40, 3) and out.dtype == np.float32
    assert i8.stat().st_size < f32.stat().st_size


def run(*args: str) -> subprocess.CompletedProcess:
    return subprocess.run([sys.executable, *args], cwd=ML, capture_output=True, text=True, check=False)


def test_cli_writes_app_files_and_guards_install(windows, cfg):
    c = data.config(cfg)
    assert run("train_cnn.py", "--config", str(cfg), "--windows", str(windows), "--run-id", "t").returncode == 0
    p = run("export.py", "--config", str(cfg), "--windows", str(windows))
    assert p.returncode == 0, p.stderr
    out = data.path(c, "export")
    meta = json.loads((out / "export.json").read_text())
    assert meta["precision"] in ("int8", "float32") and meta["synthetic"] is True
    lite.contract(out / "activity_v1.tflite")
    assert json.loads((out / "labels.json").read_text()) == ["VEHICLE", "WALKING", "STATIONARY"]
    norm = json.loads((out / "norm.json").read_text())
    assert len(norm["mean"]) == len(norm["std"]) == 8

    p = run("export.py", "--config", str(cfg), "--windows", str(windows), "--install")
    assert p.returncode != 0 and "SYNTHETIC" in p.stderr
    assert not data.path(c, "install").exists()
    p = run("export.py", "--config", str(cfg), "--windows", str(windows), "--install", "--allow-synthetic")
    assert p.returncode == 0, p.stderr
    assert sorted(f.name for f in data.path(c, "install").iterdir()) == ["activity_v1.tflite", "labels.json", "norm.json"]
