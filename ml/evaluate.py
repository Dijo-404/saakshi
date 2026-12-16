"""Evaluate the GBT, the float CNN and the shipped LiteRT model; leave-one-person-out; end-to-end minutes on one
held-out session. Writes evaluation.json into the run and the generated part of REPORT.md (hand-filled on-device
numbers outside the generated markers are kept)."""

import argparse
import datetime
import json
import os
from pathlib import Path

import numpy as np
import torch

import baseline
from models import data, lite
from models.cnn import Net, standardise
from models.metrics import macro_f1, minutes, plot_confusion, smooth, summary
from train_cnn import predict, train

START, END = "<!-- generated:start -->", "<!-- generated:end -->"
ON_DEVICE = """
## On-device numbers (measured in the rider app's HUD, filled in by hand)

| Metric | Value | Phone | Notes |
|---|---|---|---|
| Classifier latency per window, NPU | _TBD_ | | |
| Classifier latency per window, GPU | _TBD_ | | |
| Classifier latency per window, CPU | _TBD_ | | |
| Parser accuracy, regex path | _TBD_ | | `samples/notifications.json` |
| Parser accuracy, LLM path | _TBD_ | | |
| Share handled by regex | _TBD_ | | |
| LLM median latency | _TBD_ | | |
| LLM tokens/s | _TBD_ | | |
| Battery drain per hour of shift | _TBD_ | | |
"""


def lopo(d: dict[str, np.ndarray], cfg: dict) -> list[dict]:
    rows = []
    for person in sorted(set(d["person"]) & set(cfg["split"]["persons"])):
        try:
            idx = data.split(d, person, cfg["split"]["val_fraction"], cfg["seed"])
        except ValueError as err:
            rows.append({"person": person, "skipped": str(err)})
            continue
        y = d["y"][idx["test"]]
        model, mean, std, _ = train(d, idx, cfg, log=lambda _: None)
        rows.append({
            "person": person,
            "gbt": macro_f1(y, baseline.predict(d, idx, cfg)["test"]),
            "cnn": macro_f1(y, predict(model, standardise(d["X"][idx["test"]], mean, std))),
        })
        print(f"LOPO {person}: GBT {rows[-1]['gbt']:.3f}, CNN {rows[-1]['cnn']:.3f}")
    return rows


def end_to_end(d: dict[str, np.ndarray], test: np.ndarray, pred: np.ndarray, votes: int) -> dict:
    sessions, counts = np.unique(d["session"][test], return_counts=True)
    session = sessions[counts.argmax()]
    mine = d["session"][test] == session
    order = np.argsort(d["t0"][test][mine])
    raw = pred[mine][order]
    return {
        "session": str(session),
        "labelled": minutes(d["y"][test][mine]),
        "predicted": minutes(raw),
        "smoothed": minutes(smooth(raw, votes)),
    }


def evaluate(cfg: dict, d: dict[str, np.ndarray], run: Path, shipped: Path) -> dict:
    trained = json.loads((run / "metrics.json").read_text())
    exported = json.loads((shipped.parent / "export.json").read_text())
    if exported["run_id"] != trained["run_id"]:
        raise SystemExit(f"{shipped.parent} holds run {exported['run_id']}, not {trained['run_id']}; run export.py --run {run} first")
    s = cfg["split"]
    idx = data.split(d, s["test_person"], s["val_fraction"], cfg["seed"])
    norm = json.loads((run / "norm.json").read_text())
    model = Net(len(data.LABELS), trained["cnn"]["dropout"])
    model.load_state_dict(torch.load(run / "model.pt", weights_only=True))
    xtest = standardise(d["X"][idx["test"]], np.array(norm["mean"], np.float32), np.array(norm["std"], np.float32))
    ship_norm = json.loads((shipped.parent / "norm.json").read_text())
    xship = standardise(d["X"][idx["test"]], np.array(ship_norm["mean"], np.float32), np.array(ship_norm["std"], np.float32))
    shipped_pred = lite.logits(shipped, xship).argmax(1)
    preds = {
        "GBT": baseline.predict(d, idx, cfg)["test"],
        "CNN float32 (torch)": predict(model, xtest),
        f"LiteRT {exported['precision']} (shipped)": shipped_pred,
    }
    y = d["y"][idx["test"]]
    figures = data.path(cfg, "figures")
    models = {}
    for i, (name, pred) in enumerate(preds.items()):
        models[name] = summary(y, pred)
        fig = figures / f"confusion_{i}.png"
        plot_confusion(models[name]["confusion"], name, fig)
        models[name]["figure"] = str(fig)
        print(f"{name}: test macro F1 {models[name]['macro_f1']:.3f}")
    return {
        "generated": datetime.datetime.now().isoformat(timespec="seconds"),
        "run_id": trained["run_id"],
        "synthetic": trained["synthetic"] or data.synthetic(d),
        "test_person": s["test_person"],
        "data": dataset(d, idx),
        "models": models,
        "export": exported,
        "lopo": lopo(d, cfg) if cfg["evaluate"]["lopo"] else [],
        "end_to_end": end_to_end(d, idx["test"], shipped_pred, cfg["evaluate"]["smooth_votes"]),
    }


def dataset(d: dict[str, np.ndarray], idx: dict[str, np.ndarray]) -> dict:
    return {
        k: {
            "windows": int(len(v)),
            "sessions": int(len(set(d["session"][v]))),
            "persons": sorted(set(d["person"][v].tolist())),
            "minutes": minutes(d["y"][v]),
        }
        for k, v in idx.items()
    }


def render(r: dict, report: Path) -> str:
    rel = lambda p: os.path.relpath(p, report.parent)
    out = [
        "# ML report: shift witness model",
        "",
        f"Generated by `ml/evaluate.py` at {r['generated']} from run `{r['run_id']}`. Do not edit between the markers.",
        "",
    ]
    if r["synthetic"]:
        out += ["> **SYNTHETIC DATA.** These numbers only prove the pipeline runs end to end. They say nothing about accuracy on real rides.", ""]
    out += ["## Data", "", "| Split | Windows | Sessions | Persons | " + " | ".join(f"{c} min" for c in data.LABELS) + " |", "|---|---|---|---|" + "---|" * len(data.LABELS)]
    for k, v in r["data"].items():
        out.append(f"| {k} | {v['windows']} | {v['sessions']} | {', '.join(v['persons'])} | " + " | ".join(f"{m:.1f}" for m in v["minutes"].values()) + " |")
    out += ["", f"## Held-out person {r['test_person']}", "", "| Model | Macro F1 | " + " | ".join(f"{c} P / R" for c in data.LABELS) + " |", "|---|---|" + "---|" * len(data.LABELS)]
    for name, m in r["models"].items():
        out.append(f"| {name} | {m['macro_f1']:.3f} | " + " | ".join(f"{m['precision'][c]:.2f} / {m['recall'][c]:.2f}" for c in data.LABELS) + " |")
    out += [""] + [f"![{name}]({rel(m['figure'])})" for name, m in r["models"].items()]
    e = r["export"]
    out += [
        "", "## Export", "",
        f"Shipped `{e['model']}` as **{e['precision']}** ({e['bytes'] / 1024:.0f} KB). "
        f"Val macro F1: " + ", ".join(f"{k} {v:.3f}" for k, v in e["val_macro_f1"].items()) + ". "
        f"Float32 LiteRT vs torch: max logit difference {e['float32_max_diff']:.1e}, argmax agreement {e['float32_agreement']:.4f}.",
    ]
    if e["int8_error"]:
        out.append(f"int8 conversion failed: `{e['int8_error']}`.")
    out += ["", "## Leave-one-person-out", ""]
    done = [row for row in r["lopo"] if "skipped" not in row]
    if r["lopo"]:
        out += ["| Test person | GBT macro F1 | CNN macro F1 |", "|---|---|---|"]
        for row in r["lopo"]:
            out.append(f"| {row['person']} | skipped: {row['skipped']} | |" if "skipped" in row else f"| {row['person']} | {row['gbt']:.3f} | {row['cnn']:.3f} |")
        if done:
            out.append(f"| **mean** | {np.mean([x['gbt'] for x in done]):.3f} | {np.mean([x['cnn'] for x in done]):.3f} |")
    else:
        out.append("Not run (`evaluate.lopo` is false in `config.json`).")
    t = r["end_to_end"]
    out += [
        "", f"## End to end: session `{t['session']}`", "",
        "Shipped model on every kept window of the held-out session (mixed-label windows are dropped by `prepare.py`).", "",
        "| Class | Labelled min | Predicted min | After 5-window majority min |", "|---|---|---|---|",
    ]
    out += [f"| {c} | {t['labelled'][c]:.1f} | {t['predicted'][c]:.1f} | {t['smoothed'][c]:.1f} |" for c in data.LABELS]
    return "\n".join(out)


def write_report(text: str, report: Path) -> None:
    old = report.read_text() if report.exists() else ""
    if START in old and END in old:
        head, rest = old.split(START, 1)
        tail = rest.split(END, 1)[1]
    else:
        head, tail = "", "\n" + (old or ON_DEVICE)
    report.write_text(f"{head}{START}\n{text}\n{END}{tail}")


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--config", type=Path)
    ap.add_argument("--run", type=Path, help="run directory (default: newest under runs/)")
    ap.add_argument("--windows", type=Path)
    args = ap.parse_args()
    cfg = data.config(args.config)
    run = args.run or data.latest_run(data.path(cfg, "runs"))
    d = data.windows(args.windows or data.path(cfg, "windows"))
    shipped = next(data.path(cfg, "export").glob("activity_v*.tflite"), None)
    if shipped is None:
        raise SystemExit("no exported model; run export.py first")
    result = evaluate(cfg, d, run, shipped)
    (run / "evaluation.json").write_text(json.dumps(result, indent=2))
    report = data.path(cfg, "report")
    write_report(render(result, report), report)
    print(f"wrote {report} and {run / 'evaluation.json'}")


if __name__ == "__main__":
    main()
