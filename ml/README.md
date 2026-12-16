# ml — Glucose Prediction Service (DVT-81)

Python 3.12 training pipeline and model artifacts for Voltik's 30-minute glucose forecast (`voltik-hgb-v1.0.0`). See [`docs/prediction.md`](../docs/prediction.md) for datasets, feature definitions, and benchmark metrics.

## Environment Setup (`uv` + Python 3.12)

This module is managed with [`uv`](https://docs.astral.sh/uv/) and requires **Python 3.12**.

> **Note on `simglucose` compatibility:** `simglucose==0.2.11` depends on `gym==0.9.4`, which expects `distutils` and `pkg_resources`. On Python 3.12, `pyproject.toml` pins `'setuptools<81'` in the `dev` dependency group (`setuptools==80.10.2`), and [`training/simglucose_gen.py`](training/simglucose_gen.py) imports `setuptools` before `simglucose` so standalone scripts activate the `distutils` shim cleanly.

```bash
cd ml
uv sync
```

## Checks & Tests

```bash
cd ml
uv run flake8 .
uv run pytest -v
```

## Reproducing Data Preparation & Training

1. Place raw open-access dataset archives in `ml/data/raw/` (ignored by Git):
   - `hupa_ucm.zip` (HUPA-UCM, Madrid, Spain)
   - `bris_t1d_open.zip` (Bris-T1D Open, Bristol, UK)
   - `t1d_uom.zip` (T1D-UOM, Manchester, UK)
   - `azt1d.zip` (AZT1D, Arizona, USA)
   - `d1namo_diabetes.zip` (D1NAMO, Switzerland — `external_eu_test` only)
2. Harmonize real datasets and generate the 30-profile `simglucose` comparison cohort (**seeds `8101–8130`**, completely separate from DVT-79's staging simulator seeds `7901–7904` in `tools/cgm-traces/generate.py`):

```bash
cd ml
uv run python -m training.prepare_data
```

3. Train and benchmark candidate models (`real_only` vs `hybrid_real_plus_sim` vs linear baseline), writing [`artifacts/model.joblib`](artifacts/model.joblib) and [`artifacts/metrics.json`](artifacts/metrics.json):

```bash
cd ml
uv run python -m training.train
```
