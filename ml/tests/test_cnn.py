import numpy as np
import torch

from models import data
from models.cnn import Net, augment, norm, rotations, seed_all, standardise
from train_cnn import train


def test_forward_shape():
    seed_all(0, 1)
    assert Net().eval()(torch.zeros(4, 8, 125)).shape == (4, 3)


def test_same_seed_same_model():
    x = torch.randn(2, 8, 125, generator=torch.Generator().manual_seed(1))
    outs = []
    for _ in range(2):
        seed_all(7, 1)
        outs.append(Net().eval()(x))
    assert torch.equal(*outs)


def test_rotations_are_proper():
    r = rotations(16, torch.Generator().manual_seed(0))
    assert torch.allclose(r @ r.transpose(1, 2), torch.eye(3).expand(16, 3, 3), atol=1e-5)
    assert torch.allclose(torch.linalg.det(r), torch.ones(16), atol=1e-5)


def test_augment_keeps_magnitudes_consistent():
    raw = torch.randn(8, 8, 125, generator=torch.Generator().manual_seed(2))
    raw[:, 6] = raw[:, 0:3].norm(dim=1)
    raw[:, 7] = raw[:, 3:6].norm(dim=1)
    out = augment(raw, torch.Generator().manual_seed(3), (0.9, 1.1), 12)
    assert out.shape == raw.shape
    assert torch.allclose(out[:, 6], out[:, 0:3].norm(dim=1), atol=1e-5)
    assert torch.allclose(out[:, 7], out[:, 3:6].norm(dim=1), atol=1e-5)
    ratio = out[:, 6].sum(1) / raw[:, 6].sum(1)
    assert ((ratio > 0.89) & (ratio < 1.11)).all()


def test_norm_standardises_per_channel():
    X = np.random.default_rng(0).normal(5, 3, (50, 8, 125)).astype(np.float32)
    X[:, 7] = 1.0
    mean, std = norm(X)
    Z = standardise(X, mean, std)
    assert np.allclose(Z[:, :7].mean(axis=(0, 2)), 0, atol=1e-4) and np.allclose(Z[:, :7].std(axis=(0, 2)), 1, atol=1e-3)
    assert std[7] == 1.0 and np.all(Z[:, 7] == 0)


def test_training_is_deterministic(windows, cfg):
    c = data.config(cfg)
    c["cnn"]["epochs"] = 2
    d = data.windows(windows)
    idx = data.split(d, "P3", 0.15, c["seed"])
    runs = [train(d, idx, c, log=lambda _: None) for _ in range(2)]
    assert np.array_equal(runs[0][2], runs[1][2])
    for a, b in zip(runs[0][0].state_dict().values(), runs[1][0].state_dict().values()):
        assert torch.equal(a, b)
    assert runs[0][3]["history"] == runs[1][3]["history"]
