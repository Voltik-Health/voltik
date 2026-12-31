# 0010 — 30-minute glucose forecast as a separate service

- **Status:** accepted
- **Date:** 2026-12-21, amended on 2026-12-22 after the review of PR #19

## Context
DVT-81 asks for the glucose 30 minutes ahead and a warning when a low is coming. The model is scikit-learn, trained in Python on public CGM cohorts. The API is Go and owns the database (SRS). A forecast is advice: it must never block a reading, and a wrong one must not wake the patient for nothing.

## Decision
**A small Python service with no database.** `ml/` serves `POST /predict` with FastAPI: it gets the last hour of sensor readings, the recent carbs and rapid insulin, and answers the forecast and its 10–90% interval. It has no identifiers and no secrets, and needs no outbound network, so it runs read-only, with no capabilities, and only on the Docker network (no published port). `voltik-net` does let containers reach the internet; a network without that would be stricter.

**The API decides everything else** (`internal/prediction`):
- it asks after each new sensor reading, never for fingerstick ones (`manual_fingerstick`, also when synced from a health platform): a fingerstick mixed into the CGM window gives a false low, and redoing the last forecast would keep it showing longer;
- readings up to 17.5 minutes apart are interpolated, as in training: a Libre reads every 15 minutes, sometimes a few seconds late;
- one forecast at a time per patient (up to 8 patients at once, 4 s each); a reading during a forecast runs one more after it. A crash in one forecast is logged and stops only that one; a forecast under way when the API stops still finishes, with its warning;
- the forecast is saved with the time of the reading it starts from (`based_on_measured_at`). `GET /v1/me/predictions/latest` serves it for 15 minutes, then answers 204;
- `predicted_low` is raised when the glucose is not low yet (at or above `target_min`) and the lower end of the interval is below `target_min` by more than the margin chosen in training (see `docs/prediction.md`). Never while a `critical_low` is pending. A job resolves the warnings nobody handled once their forecast time has passed. Delivery rules are in [ADR 0008](0008-alerts-push-and-escalation.md);
- forecasts are kept 7 days, except those an alert points to.

**Training is offline** (`ml/training`): a gradient-boosting model with monotonic constraints (more carbs never lowers the forecast, more insulin never raises it), chosen on validation patients, and checked on test patients it never saw, per dataset and per hypo episode. The image ships the trained `model.joblib`; it refuses to start with another scikit-learn version.

## Consequences
- **The forecast is optional.** Without `ML_SERVICE_URL`, or with the service down, readings, alerts and the app work as before; the card is hidden.
- **One container, not blue/green.** A deploy restarts it for a few seconds; `rollback.sh production ml` restores the previous image recorded by `backup.sh`.
- **It is labelled experimental** in the app, which says not to use it to decide doses (SRS UC113); the warning never suggests one. It is not a certified medical device: using it with real patients needs that question settled first (EU MDR, rule 11).
- **Retraining is manual:** prepare the data, run `python -m training.train`, review `metrics.json`, and update the margin in `internal/domain/prediction.go` and in the contract if it changed.

## Differences from the SRS
DVT-81 asks for the 30-minute forecast and `predicted_low`. The SRS describes more; these parts are not done yet, and the SRS is to be updated to match:

| In the SRS | In DVT-81 |
|---|---|
| Forecasts at 15, 30, 45 and 60 minutes (UC112) | 30 minutes only |
| A new forecast also after a meal, a dose or an activity (UC112) | After sensor readings only |
| The last hour of activity feeds the forecast (UC112) | Not used |
| A `predicted_high` alert (UC112, UC115) | The risk is saved (`imminent_hyperglycemia`), but no alert is raised |
| The forecast line and band on the glucose chart (UC113) | The card only; the line shows in the example data only |
| Caregivers and clinicians see the forecast (UC113) | The patient, and caregivers whose level includes the values (since DVT-88); not the clinicians yet |
| `glucose_predictions` is insert-only (chapter 7) | Forecasts are deleted after 7 days, except those an alert points to |
