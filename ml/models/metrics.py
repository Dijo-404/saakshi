from collections import Counter
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
from sklearn.metrics import confusion_matrix, f1_score, precision_recall_fscore_support

from models.data import LABELS, WINDOW_S


def macro_f1(y: np.ndarray, pred: np.ndarray) -> float:
    return float(f1_score(y, pred, labels=range(len(LABELS)), average="macro", zero_division=0))


def summary(y: np.ndarray, pred: np.ndarray) -> dict:
    p, r, _, n = precision_recall_fscore_support(y, pred, labels=range(len(LABELS)), average=None, zero_division=0)
    return {
        "macro_f1": macro_f1(y, pred),
        "precision": dict(zip(LABELS, map(float, p))),
        "recall": dict(zip(LABELS, map(float, r))),
        "support": dict(zip(LABELS, map(int, n))),
        "confusion": confusion_matrix(y, pred, labels=range(len(LABELS))).tolist(),
    }


def plot_confusion(cm: list[list[int]], title: str, out: Path) -> None:
    fig, ax = plt.subplots(figsize=(4.2, 3.8))
    ax.imshow(cm, cmap="Blues")
    ax.set_xticks(range(len(LABELS)), LABELS, rotation=30)
    ax.set_yticks(range(len(LABELS)), LABELS)
    ax.set_xlabel("predicted")
    ax.set_ylabel("labelled")
    ax.set_title(title)
    top = max(max(row) for row in cm) or 1
    for i, row in enumerate(cm):
        for j, v in enumerate(row):
            ax.text(j, i, v, ha="center", va="center", color="white" if v > top / 2 else "black")
    fig.tight_layout()
    out.parent.mkdir(parents=True, exist_ok=True)
    fig.savefig(out, dpi=110)
    plt.close(fig)


def smooth(pred: np.ndarray, votes: int = 5) -> np.ndarray:
    """Causal majority vote; ties keep the previous output, as shared/shift/Smoother.kt does."""
    out = np.empty_like(pred)
    for i in range(len(pred)):
        recent = pred[max(0, i - votes + 1) : i + 1].tolist()
        counts = Counter(recent)
        top = max(counts.values())
        tied = {k for k, v in counts.items() if v == top}
        prev = out[i - 1] if i else pred[0]
        out[i] = prev if prev in tied else next(p for p in reversed(recent) if p in tied)
    return out


def minutes(labels: np.ndarray) -> dict[str, float]:
    return {name: float((labels == i).sum() * WINDOW_S / 60) for i, name in enumerate(LABELS)}
