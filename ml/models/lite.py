from pathlib import Path

import numpy as np
from ai_edge_litert.interpreter import Interpreter

INPUT = [1, 8, 125]
OUTPUT = [1, 3]


def contract(path: Path) -> Interpreter:
    """Opens a model and checks the I/O the app's Cnn.kt relies on: float32 [1,8,125] in, float32 [1,3] out."""
    it = Interpreter(model_path=str(path))
    it.allocate_tensors()
    ins, outs = it.get_input_details(), it.get_output_details()
    got = [(d["shape"].tolist(), np.dtype(d["dtype"]).name) for d in ins + outs]
    if got != [(INPUT, "float32"), (OUTPUT, "float32")]:
        raise ValueError(f"{path.name}: I/O {got}, expected float32 {INPUT} -> float32 {OUTPUT}")
    return it


def logits(path: Path, x: np.ndarray) -> np.ndarray:
    it = contract(path)
    i, o = it.get_input_details()[0]["index"], it.get_output_details()[0]["index"]
    out = np.empty((len(x), OUTPUT[1]), np.float32)
    for n, w in enumerate(x):
        it.set_tensor(i, w[None])
        it.invoke()
        out[n] = it.get_tensor(o)[0]
    return out
