"""Train the 1D-CNN activity model (docs/ml.md 5.2); writes model.pt, norm.json and metrics.json to runs/<run-id>/."""

import argparse
import copy
import json
import time
from pathlib import Path

import numpy as np
import torch
from torch import nn

from models import data
from models.cnn import Net, augment, norm, seed_all, standardise
from models.metrics import macro_f1


def predict(model: nn.Module, x: np.ndarray) -> np.ndarray:
    model.eval()
    with torch.no_grad():
        return np.concatenate([model(b).argmax(1).numpy() for b in torch.from_numpy(x).split(1024)])


def train(d: dict[str, np.ndarray], idx: dict[str, np.ndarray], cfg: dict, log=print) -> tuple[Net, np.ndarray, np.ndarray, dict]:
    c = cfg["cnn"]
    seed_all(cfg["seed"], c["threads"])
    gen = torch.Generator().manual_seed(cfg["seed"])
    tr, va = idx["train"], idx["val"]
    mean, std = norm(d["X"][tr])
    m, s = torch.from_numpy(mean)[None, :, None], torch.from_numpy(std)[None, :, None]
    raw, y = torch.from_numpy(d["X"][tr]), torch.from_numpy(d["y"][tr])
    xval, yval = standardise(d["X"][va], mean, std), d["y"][va]
    counts = np.bincount(d["y"][tr], minlength=len(data.LABELS))
    weights = torch.tensor(len(tr) / (len(counts) * np.maximum(counts, 1)), dtype=torch.float32)

    model = Net(len(data.LABELS), c["dropout"])
    opt = torch.optim.AdamW(model.parameters(), lr=c["lr"], weight_decay=c["weight_decay"])
    sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=c["epochs"])
    loss_fn = nn.CrossEntropyLoss(weight=weights)
    best, best_epoch, state, history = (-1.0, 0.0), 0, None, []
    for epoch in range(c["epochs"]):
        model.train()
        total = 0.0
        for b in torch.randperm(len(y), generator=gen).split(c["batch_size"]):
            x = (augment(raw[b], gen, tuple(c["scale"]), c["max_shift"]) - m) / s
            x = x + c["jitter"] * torch.randn(x.shape, generator=gen)
            opt.zero_grad()
            loss = loss_fn(model(x), y[b])
            loss.backward()
            opt.step()
            total += loss.item() * len(b)
        sched.step()
        model.eval()
        with torch.no_grad():
            out = model(torch.from_numpy(xval))
        f1, val_loss = macro_f1(yval, out.argmax(1).numpy()), loss_fn(out, torch.from_numpy(yval)).item()
        history.append({"epoch": epoch + 1, "loss": total / len(y), "val_loss": val_loss, "val_macro_f1": f1})
        log(f"epoch {epoch + 1:2d} loss {total / len(y):.4f} val loss {val_loss:.4f} val macro F1 {f1:.3f}")
        # Val loss breaks F1 ties, which are common once F1 saturates.
        if (f1, -val_loss) > best:
            best, best_epoch, state = (f1, -val_loss), epoch + 1, copy.deepcopy(model.state_dict())
        elif epoch + 1 - best_epoch >= c["patience"]:
            log(f"early stop: no val gain for {c['patience']} epochs")
            break
    model.load_state_dict(state)
    model.eval()
    return model, mean, std, {"val_macro_f1": best[0], "best_epoch": best_epoch, "history": history}


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--config", type=Path)
    ap.add_argument("--windows", type=Path)
    ap.add_argument("--run-id", default=time.strftime("%Y%m%d-%H%M%S"))
    ap.add_argument("--synthetic", action="store_true", help="mark the run as trained on synthetic data")
    args = ap.parse_args()
    cfg = data.config(args.config)
    d = data.windows(args.windows or data.path(cfg, "windows"))
    s = cfg["split"]
    idx = data.split(d, s["test_person"], s["val_fraction"], cfg["seed"])
    model, mean, std, result = train(d, idx, cfg)
    out = data.path(cfg, "runs") / args.run_id
    out.mkdir(parents=True, exist_ok=True)
    torch.save(model.state_dict(), out / "model.pt")
    (out / "norm.json").write_text(json.dumps({"mean": mean.tolist(), "std": std.tolist()}))
    result |= {
        "run_id": args.run_id,
        "synthetic": args.synthetic or data.synthetic(d),
        "windows": {k: int(len(v)) for k, v in idx.items()},
        "cnn": cfg["cnn"],
        "seed": cfg["seed"],
    }
    (out / "metrics.json").write_text(json.dumps(result, indent=2))
    print(f"CNN val macro F1 {result['val_macro_f1']:.3f} (epoch {result['best_epoch']}) -> {out}")


if __name__ == "__main__":
    main()
