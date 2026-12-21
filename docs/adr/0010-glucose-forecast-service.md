# 0010 — 30-minute glucose forecast as a separate service

- **Status:** accepted
- **Date:** 2026-12-21

## Context
DVT-81 asks for the glucose 30 minutes ahead and a warning when a low is coming. The model is scikit-learn, trained in Python on public CGM cohorts. The API is Go and owns the database (SRS). A forecast is advice: it must never block a reading, and a wrong one must not wake the patient for nothing.

## Decision
**A small Python service with no database.** `ml/` serves `POST /predict` with FastAPI: it gets the last hour of sensor readings, the recent carbs and rapid insulin, and answers the forecast and its 10–90% interval. It has no identifiers, no secrets and no outbound network, so it runs read-only, with no capabilities, and only on the Docker network (no published port).

**The API decides everything else** (`internal/prediction`):
- it asks after each new sensor reading, never for manual or fingerstick ones: a fingerstick mixed into the CGM window gives a false low;
- one forecast at a time per patient (up to 8 patients at once, 4 s each); a reading during a forecast runs one more after it;
- the forecast is saved with the time of the reading it starts from (`based_on_measured_at`). `GET /v1/me/predictions/latest` serves it for 15 minutes, then answers 204;
- `predicted_low` is raised when the glucose is in range now and the lower end of the interval is below the range by more than the margin chosen in training (see `docs/prediction.md`). Delivery rules are in [ADR 0008](0008-alerts-push-and-escalation.md);
- forecasts are kept 7 days, except those an alert points to.

**Training is offline** (`ml/training`): a gradient-boosting model with monotonic constraints (more carbs never lowers the forecast, more insulin never raises it), chosen on validation patients, and checked on test patients it never saw, per dataset and per hypo episode. The image ships the trained `model.joblib`; it refuses to start with another scikit-learn version.

## Consequences
- **The forecast is optional.** Without `ML_SERVICE_URL`, or with the service down, readings, alerts and the app work as before; the card is hidden.
- **One container, not blue/green.** A deploy restarts it for a few seconds; `rollback.sh production ml` restores the previous image recorded by `backup.sh`.
- **It is labelled experimental** in the app. It is not a medical device, and the warning never suggests a dose.
- **Retraining is manual:** prepare the data, run `python -m training.train`, review `metrics.json`, and update the margin in `internal/domain/prediction.go` and in the contract if it changed.
