"""One command for the activity model: [synth] -> prepare -> coverage -> baseline -> train -> export -> evaluate -> gates -> [install].

Each stage is skipped when the hash of its inputs (files, code, config section) matches its last successful run.
Exits non-zero on any failed stage or check. Coverage targets and the F1 gate only warn on synthetic data.
"""

import argparse
import hashlib
import json
import subprocess
import sys
import time
from pathlib import Path

import numpy as np

from models import data

ML = data.ML


def digest(paths: list[Path], extra: object = None) -> str:
    h = hashlib.sha256(json.dumps(extra, sort_keys=True).encode())
    for p in paths:
        files = sorted(f for f in p.rglob("*") if f.is_file() and "__pycache__" not in f.parts) if p.is_dir() else [p]
        for f in files:
            h.update(str(f.relative_to(ML) if f.is_relative_to(ML) else f.name).encode())
            h.update(f.read_bytes() if f.exists() else b"<missing>")
    return h.hexdigest()


def coverage(d: dict[str, np.ndarray], cfg: dict) -> list[tuple[bool, bool, str]]:
    """Returns (passed, hard, message) per check; hard checks fail even on synthetic data."""
    g, s = cfg["gates"], cfg["split"]
    checks = []
    try:
        idx = data.split(d, s["test_person"], s["val_fraction"], cfg["seed"])
        for name, i in idx.items():
            counts = np.bincount(d["y"][i], minlength=len(data.LABELS))
            for label, n in zip(data.LABELS, counts):
                checks.append((n >= g["min_windows_per_split"], True, f"{name} {label}: {n} windows (min {g['min_windows_per_split']})"))
    except ValueError as err:
        checks.append((False, True, f"split: {err}"))

    # The data side (prepare.py, core/) is only needed once a prepare stage has run.
    from core.coverage import targets
    from prepare import frame

    checks += [(ok, False, f"{label} {target}: {actual}") for label, target, actual, ok in targets(frame(d))]
    return checks


class Runner:
    def __init__(self, cfg: dict, force: bool):
        self.cfg, self.force = cfg, force
        self.state_file = data.path(self.cfg, "runs") / "pipeline.json"
        self.state = json.loads(self.state_file.read_text()) if self.state_file.exists() else {}
        self.summary: list[tuple[str, str, float]] = []

    def stage(self, name: str, cmd: list[str], key: str, outputs: list[Path]) -> None:
        start = time.time()
        if not self.force and self.state.get(name) == key and all(o.exists() for o in outputs):
            print(f"[{name}] cached ({key[:12]})", flush=True)
            self.summary.append((name, "cached", 0.0))
            return
        if not (ML / cmd[0]).exists():
            self.summary.append((name, "FAILED", 0.0))
            self.finish(f"stage {name} needs ml/{cmd[0]}, which does not exist")
        print(f"[{name}] running: {' '.join(cmd)}", flush=True)
        code = subprocess.run([sys.executable, *cmd], cwd=ML, check=False).returncode
        if code:
            self.summary.append((name, f"FAILED (exit {code})", time.time() - start))
            self.finish(f"stage {name} failed with exit code {code}")
        self.state[name] = key
        self.state_file.parent.mkdir(parents=True, exist_ok=True)
        self.state_file.write_text(json.dumps(self.state, indent=2))
        self.summary.append((name, "ok", time.time() - start))
        print(f"[{name}] ok in {time.time() - start:.1f}s", flush=True)

    def check(self, name: str, checks: list[tuple[bool, bool, str]], synthetic: bool) -> None:
        failed = False
        for ok, hard, msg in checks:
            fatal = not ok and (hard or not synthetic)
            failed |= fatal
            print(f"[{name}] {'ok  ' if ok else 'FAIL' if fatal else 'warn'} {msg}")
        self.summary.append((name, "FAILED" if failed else "ok", 0.0))
        if failed:
            self.finish(f"{name} check failed")

    def finish(self, error: str | None = None) -> None:
        print("\nstage      result          time")
        for name, result, took in self.summary:
            print(f"{name:<10} {result:<15} {took:6.1f}s")
        if error:
            sys.exit(f"pipeline failed: {error}")
        print("pipeline ok")


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--config", type=Path)
    ap.add_argument("--synthetic", action="store_true", help="generate SYNTHETIC raw logs first and train on them")
    ap.add_argument("--coverage", action="store_true", help="stop after prepare and the coverage check")
    ap.add_argument("--force", action="store_true", help="ignore the stage cache")
    ap.add_argument("--install", action="store_true", help="install the exported model into the rider app")
    ap.add_argument("--allow-synthetic", action="store_true", help="with --install, allow a synthetic-trained model")
    args = ap.parse_args()
    cfg = data.config(args.config)
    r = Runner(cfg, args.force)
    raw = data.path(cfg, "synthetic" if args.synthetic else "raw")
    windows = data.path(cfg, "windows")
    if args.synthetic:
        windows = windows.with_name(f"{windows.stem}-synthetic{windows.suffix}")
    fill = lambda cmd: [c.format(raw=raw, windows=windows) for c in cmd]
    code = lambda *names: [ML / n for n in names]
    mine = lambda *cmd: [*cmd, *(["--config", str(args.config.resolve())] if args.config else [])]

    if args.synthetic:
        r.stage("synth", fill(cfg["commands"]["synth"]), digest(code("synth.py"), cfg["seed"]), [raw])
    elif not raw.exists():
        r.finish(f"no raw logs in {raw} (use --synthetic to prove the pipeline without real data)")
    r.stage("prepare", fill(cfg["commands"]["prepare"]), digest([raw, *code("prepare.py", "core")], cfg["commands"]["prepare"]), [windows])
    try:
        d = data.windows(windows)
    except ValueError as err:
        r.finish(str(err))
    synthetic = args.synthetic or data.synthetic(d)
    r.check("coverage", coverage(d, cfg), synthetic)
    if args.coverage:
        return r.finish()

    split = {k: cfg[k] for k in ("seed", "split")}
    run_id = digest([windows, *code("train_cnn.py", "models", "core")], split | {"cnn": cfg["cnn"]})[:12]
    run = data.path(cfg, "runs") / run_id
    trained = [run / f for f in ("model.pt", "norm.json", "metrics.json")]
    r.stage("baseline", mine("baseline.py", "--windows", str(windows), "--out", str(run / "baseline.json")),
            digest([windows, *code("baseline.py", "models", "core")], split | {"baseline": cfg["baseline"]}), [run / "baseline.json"])
    r.stage("train", mine("train_cnn.py", "--windows", str(windows), "--run-id", run_id, *(["--synthetic"] if synthetic else [])),
            run_id, trained)
    out = data.path(cfg, "export")
    r.stage("export", mine("export.py", "--run", str(run), "--windows", str(windows)),
            digest([run / "model.pt", run / "norm.json", *code("export.py", "models")], {"export": cfg["export"]}),
            [out / f"activity_v{cfg['export']['version']}.tflite", out / "norm.json", out / "labels.json", out / "export.json"])
    r.stage("evaluate", mine("evaluate.py", "--run", str(run), "--windows", str(windows)),
            digest([windows, *trained, out, *code("evaluate.py", "baseline.py", "models", "core")], {k: cfg[k] for k in ("seed", "split", "baseline", "cnn", "evaluate")}),
            [run / "evaluation.json", data.path(cfg, "report")])

    result = json.loads((run / "evaluation.json").read_text())
    gate = cfg["gates"]["min_macro_f1"]
    shipped = next(m for name, m in result["models"].items() if "shipped" in name)
    gbt = result["models"]["GBT"]["macro_f1"]
    r.check("gates", [
        (shipped["macro_f1"] >= gate, False, f"shipped model test macro F1 {shipped['macro_f1']:.3f} (gate {gate})"),
        (shipped["macro_f1"] >= gbt, False, f"shipped model vs GBT baseline: {shipped['macro_f1']:.3f} vs {gbt:.3f}"),
    ], synthetic)
    if args.install:
        flags = ["--install", *(["--allow-synthetic"] if args.allow_synthetic else [])]
        dest = data.path(cfg, "install")
        r.stage("install", mine("export.py", "--run", str(run), "--windows", str(windows), *flags),
                digest([run / "model.pt", run / "norm.json", *code("export.py", "models")], {"export": cfg["export"], "install": flags}),
                [dest / f"activity_v{cfg['export']['version']}.tflite", dest / "norm.json", dest / "labels.json"])
    r.finish()


if __name__ == "__main__":
    main()
