# ml — 30-minute glucose forecast (DVT-81)

The forecast service (`app/`) and the pipeline that trains its model (`training/`).
How the model was built, what it was tested on and how well it does:
[docs/prediction.md](../docs/prediction.md). Why it is a separate service:
[ADR 0010](../docs/adr/0010-glucose-forecast-service.md).

## The service

`POST /predict` takes the last hour of sensor readings (12 values, oldest first), the
minute of the day, and the carbs and rapid insulin of the last hours (minutes ago and
amount). It answers the forecast for 30 minutes later and its 10–90% interval. It has no
database, no identifiers and no secrets: the API sends only numbers.

`GET /health` answers `{"status": "ok", "model_version": ...}`. The service loads
`artifacts/model.joblib` at start-up and refuses to start if the model was trained with
other features or another scikit-learn version.

```bash
cd ml
uv sync
uv run uvicorn app.main:app --port 5000      # then ML_SERVICE_URL=http://localhost:5000 in the API
```

## Checks

```bash
cd ml
uv run flake8 .
uv run pytest
```

## Training again

1. Put the dataset archives in `ml/data/raw/` (ignored by Git):
   - `hupa_ucm.zip` — HUPA-UCM, Madrid (CC BY 4.0)
   - `bris_t1d_open.zip` — BrisT1D-Open, Bristol (CC BY 4.0)
   - `t1d_uom.zip` — T1D-UOM, Manchester (CC BY 4.0)
   - `azt1d.zip` — AZT1D, Arizona (CC BY 4.0)
   - `d1namo_diabetes.zip` — D1NAMO, Switzerland (CC BY-SA 4.0; test only, never trained on)
2. Prepare the data. It also simulates 30 virtual patients with `simglucose`
   (seeds 8101–8130, apart from the staging simulator's 7901–7904); this takes about
   40 minutes on two cores:

   ```bash
   uv run python -m training.prepare_data
   ```

3. Train. About 30 minutes on two cores. It writes `artifacts/model.joblib` and
   `artifacts/metrics.json`:

   ```bash
   uv run python -m training.train
   ```

4. Read `metrics.json` before shipping. If `predicted_low_margin_mg_dl` changed, update
   `PredictedLowMarginMgDl` in `backend/internal/domain/prediction.go` and the margin in
   the `PredictionRisk` description of `api/openapi.yaml`, then regenerate the API code.
   If the features changed, bump `MODEL_VERSION` in `training/train.py`.

`simglucose` 0.2.11 needs `setuptools<81` on Python 3.12 (it imports `pkg_resources`);
the `dev` group pins it, and `training/simglucose_gen.py` imports `setuptools` first.
