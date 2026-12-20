"""Convert a trained run to LiteRT, quantise to int8, verify both, and write the shipped model to export/.

litert-torch converts the float32 model. Its own PT2E int8 path makes the model's input and output int8, which
breaks the app (Cnn.kt writes floats), so int8 uses litert-quantizer (static int8, float32 input and output kept).
"""

import argparse
import json
import shutil
import sys
from pathlib import Path

import numpy as np
import torch

from models import data, lite
from models.cnn import Net, standardise
from models.metrics import macro_f1
from train_cnn import predict


def convert_float(model: Net, out: Path) -> Path:
    import litert_torch

    litert_torch.convert(model.eval(), (torch.zeros(lite.INPUT),)).export(str(out))
    return out


def quantize_int8(float_model: Path, calibration: np.ndarray, out: Path) -> Path:
    from litert_quantizer import qtyping, quantizer, recipe_manager
    from litert_quantizer.algorithm_manager import AlgorithmName

    rm = recipe_manager.RecipeManager()
    rm.add_static_config(".*", qtyping.TFLOperationName.ALL_SUPPORTED, activation_num_bits=8, weight_num_bits=8)
    for op in (qtyping.TFLOperationName.INPUT, qtyping.TFLOperationName.OUTPUT):
        rm.add_quantization_config(".*", op, algorithm_key=AlgorithmName.NO_QUANTIZE)
    q = quantizer.Quantizer(str(float_model), rm.get_quantization_recipe())
    name = lite.contract(float_model).get_signature_list()["serving_default"]["inputs"][0]
    calib = q.calibrate({"serving_default": [{name: w[None]} for w in calibration]})
    out.write_bytes(q.quantize(calib, enable_progress_report=False).quantized_model)
    return out


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--config", type=Path)
    ap.add_argument("--run", type=Path, help="run directory (default: newest under runs/)")
    ap.add_argument("--windows", type=Path)
    ap.add_argument("--install", action="store_true", help="copy the shipped files into the rider app assets")
    ap.add_argument("--allow-synthetic", action="store_true", help="let --install ship a model trained on synthetic data")
    args = ap.parse_args()
    cfg = data.config(args.config)
    e = cfg["export"]
    run = args.run or data.latest_run(data.path(cfg, "runs"))
    trained = json.loads((run / "metrics.json").read_text())
    if args.install and trained["synthetic"] and not args.allow_synthetic:
        sys.exit(f"refusing to install {run.name}: trained on SYNTHETIC data (pass --allow-synthetic to override)")
    norm = json.loads((run / "norm.json").read_text())
    mean, std = np.array(norm["mean"], np.float32), np.array(norm["std"], np.float32)
    model = Net(len(data.LABELS), trained["cnn"]["dropout"])
    model.load_state_dict(torch.load(run / "model.pt", weights_only=True))
    model.eval()

    d = data.windows(args.windows or data.path(cfg, "windows"))
    s = cfg["split"]
    idx = data.split(d, s["test_person"], s["val_fraction"], cfg["seed"])
    xval, yval = standardise(d["X"][idx["val"]], mean, std), d["y"][idx["val"]]
    xtrain = d["X"][idx["train"]]
    pick = np.random.default_rng(cfg["seed"]).choice(len(xtrain), min(e["representative"], len(xtrain)), replace=False)
    calibration = standardise(xtrain[np.sort(pick)], mean, std)

    with torch.no_grad():
        ref = model(torch.from_numpy(xval)).numpy()
    f32 = convert_float(model, run / "float32.tflite")
    out32 = lite.logits(f32, xval)
    diff = float(np.abs(out32 - ref).max())
    agreement = float((out32.argmax(1) == ref.argmax(1)).mean())
    print(f"float32: max |tflite - torch| {diff:.2e}, argmax agreement {agreement:.4f}")
    if diff > e["max_float_diff"] or agreement < e["min_agreement"]:
        sys.exit(f"float32 tflite disagrees with torch (limits: diff {e['max_float_diff']}, agreement {e['min_agreement']})")

    f1 = {"torch": macro_f1(yval, predict(model, xval)), "float32": macro_f1(yval, out32.argmax(1))}
    int8_error = None
    try:
        i8 = quantize_int8(f32, calibration, run / "int8.tflite")
        f1["int8"] = macro_f1(yval, lite.logits(i8, xval).argmax(1))
    except Exception as err:  # noqa: BLE001 - any int8 failure falls back to float32
        int8_error = f"{type(err).__name__}: {err}"
        print(f"int8 failed, shipping float32: {int8_error}")
    precision = "int8" if "int8" in f1 and f1["float32"] - f1["int8"] <= e["int8_max_drop"] else "float32"
    print(f"val macro F1 {f1}; shipping {precision}")

    out = data.path(cfg, "export")
    out.mkdir(parents=True, exist_ok=True)
    for old in out.glob("activity_v*.tflite"):
        old.unlink()
    name = f"activity_v{e['version']}.tflite"
    shutil.copyfile(run / f"{precision}.tflite", out / name)
    (out / "norm.json").write_text(json.dumps(norm))
    (out / "labels.json").write_text(json.dumps(data.LABELS))
    meta = {
        "model": name, "precision": precision, "run_id": trained["run_id"], "synthetic": trained["synthetic"],
        "val_macro_f1": f1, "float32_max_diff": diff, "float32_agreement": agreement, "int8_error": int8_error,
        "bytes": (out / name).stat().st_size, "calibration_windows": len(calibration),
    }
    (out / "export.json").write_text(json.dumps(meta, indent=2))
    print(f"wrote {name} ({meta['bytes']} bytes), norm.json, labels.json -> {out}")

    if args.install:
        dest = data.path(cfg, "install")
        dest.mkdir(parents=True, exist_ok=True)
        newer = [p.name for p in dest.glob("activity_v*.tflite") if int(p.stem.split("_v")[1]) > e["version"]]
        if newer:
            sys.exit(f"refusing to install v{e['version']}: {newer} already in {dest} and the app loads the highest version")
        for f in (name, "norm.json", "labels.json"):
            shutil.copyfile(out / f, dest / f)
        print(f"installed into {dest}")


if __name__ == "__main__":
    main()
