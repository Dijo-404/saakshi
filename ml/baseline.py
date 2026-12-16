"""Gradient-boosted trees on handcrafted window features (docs/ml.md 5.1): the bar the CNN must beat."""

import argparse
import json
from pathlib import Path

import numpy as np

from models import data
from models.features import features
from models.metrics import macro_f1, summary


def fit(X: np.ndarray, y: np.ndarray, cfg: dict, seed: int):
    b = cfg["baseline"]
    try:
        from lightgbm import LGBMClassifier

        model = LGBMClassifier(
            n_estimators=b["n_estimators"], learning_rate=b["learning_rate"], num_leaves=b["num_leaves"],
            class_weight="balanced", random_state=seed, deterministic=True, force_col_wise=True, verbose=-1,
        )
    except ImportError:
        from sklearn.ensemble import HistGradientBoostingClassifier

        model = HistGradientBoostingClassifier(
            max_iter=b["n_estimators"], learning_rate=b["learning_rate"], max_leaf_nodes=b["num_leaves"],
            class_weight="balanced", random_state=seed,
        )
    return model.fit(X, y)


def predict(d: dict[str, np.ndarray], idx: dict[str, np.ndarray], cfg: dict) -> dict[str, np.ndarray]:
    F = features(d["X"], d["speed"])
    model = fit(F[idx["train"]], d["y"][idx["train"]], cfg, cfg["seed"])
    return {k: model.predict(F[v]).astype(np.int64) for k, v in idx.items() if k != "train"}


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--config", type=Path)
    ap.add_argument("--windows", type=Path)
    ap.add_argument("--out", type=Path)
    args = ap.parse_args()
    cfg = data.config(args.config)
    d = data.windows(args.windows or data.path(cfg, "windows"))
    s = cfg["split"]
    idx = data.split(d, s["test_person"], s["val_fraction"], cfg["seed"])
    pred = predict(d, idx, cfg)
    result = {
        "synthetic": data.synthetic(d),
        "val_macro_f1": macro_f1(d["y"][idx["val"]], pred["val"]),
        "test": summary(d["y"][idx["test"]], pred["test"]),
    }
    out = args.out or data.path(cfg, "runs") / "baseline.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(result, indent=2))
    print(f"GBT val macro F1 {result['val_macro_f1']:.3f}, test macro F1 {result['test']['macro_f1']:.3f} -> {out}")


if __name__ == "__main__":
    main()
