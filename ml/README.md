# ml: the shift witness model

Specs: [`docs/ml.md`](../docs/ml.md) (the pipeline diagram is in §5.4). All commands run from `ml/`. Settings, hyperparameters and gates live in `config.json`.

```bash
uv venv --python 3.12 .venv && source .venv/bin/activate
uv pip install --torch-backend cpu -r requirements.txt
python -m pytest tests -q

# Daily coverage check against the data targets (raw logs in data/raw/)
python pipeline.py --coverage

# Full pipeline: prepare -> coverage -> baseline -> train -> export -> evaluate -> gates (stages are cached; --force reruns)
python pipeline.py
python pipeline.py --synthetic        # same, on generated SYNTHETIC logs, to prove the pipeline

# Ship the model into the rider app (refuses synthetic-trained models)
python export.py --install
```

Outputs: `runs/<run-id>/` (checkpoint, metrics), `export/` (`activity_v{N}.tflite`, `norm.json`, `labels.json`), `REPORT.md`.
Stages also run alone: `python baseline.py`, `python train_cnn.py`, `python export.py`, `python evaluate.py`.
