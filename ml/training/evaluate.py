"""Clinical evaluation metrics and DB-safe post-processing (DVT-81)."""
from __future__ import annotations

import numpy as np

from training.features import MAX_GLUCOSE_MG_DL, MIN_GLUCOSE_MG_DL


def clamp_and_order_predictions(
    pred: np.ndarray, ci_low: np.ndarray, ci_high: np.ndarray
) -> tuple[np.ndarray, np.ndarray, np.ndarray]:
    """Round to ints in [20, 550] and fix quantile crossing (ci_low <= pred <= ci_high).

    These are the CHECK constraints of glucose_predictions in PostgreSQL.
    """
    def clip(a):
        rounded = np.rint(np.asarray(a, dtype=np.float64))
        return np.clip(rounded, MIN_GLUCOSE_MG_DL, MAX_GLUCOSE_MG_DL).astype(np.int64)

    p, lo, hi = clip(pred), clip(ci_low), clip(ci_high)
    return p, np.minimum(lo, p), np.maximum(hi, p)


def clarke_error_grid_zones(
    ref_mg_dl: np.ndarray, pred_mg_dl: np.ndarray
) -> dict[str, dict[str, float | int]]:
    """Classify (reference, predicted) pairs into Clarke Error Grid zones A-E (1987)."""
    ref = np.asarray(ref_mg_dl, dtype=np.float64)
    pred = np.asarray(pred_mg_dl, dtype=np.float64)
    n = len(ref)
    if n == 0:
        raise ValueError("Cannot compute Clarke Error Grid on empty arrays")

    zone_a = ((ref <= 70.0) & (pred <= 70.0)) | ((pred <= 1.2 * ref) & (pred >= 0.8 * ref))
    zone_e = ((ref >= 180.0) & (pred <= 70.0)) | ((ref <= 70.0) & (pred >= 180.0))
    zone_c = (((ref >= 70.0) & (ref <= 290.0)) & (pred >= ref + 110.0)) | (
        ((ref >= 130.0) & (ref <= 180.0)) & (pred <= (7.0 / 5.0) * ref - 182.0)
    )
    zone_d = (
        ((ref >= 240.0) & (pred >= 70.0) & (pred <= 180.0))
        | ((ref <= 175.0 / 3.0) & (pred <= 180.0) & (pred >= 70.0))
        | ((ref >= 175.0 / 3.0) & (ref <= 70.0) & (pred >= 1.2 * ref))
    )

    labels = np.select([zone_a, zone_e, zone_c, zone_d], ["A", "E", "C", "D"], default="B")
    counts = {z: int(np.sum(labels == z)) for z in ("A", "B", "C", "D", "E")}
    pcts = {z: round(counts[z] / n * 100.0, 2) for z in ("A", "B", "C", "D", "E")}
    return {"counts": counts, "pct": pcts}


def hypo_alert_metrics(
    y_true: np.ndarray, y_pred: np.ndarray, threshold: float = 70.0
) -> dict[str, float | int]:
    """Compute precision and recall for predicting hypoglycaemia (< threshold)."""
    t_hypo = np.asarray(y_true) < threshold
    p_hypo = np.asarray(y_pred) < threshold
    tp = int(np.sum(t_hypo & p_hypo))
    fp = int(np.sum(~t_hypo & p_hypo))
    fn = int(np.sum(t_hypo & ~p_hypo))
    precision = tp / (tp + fp) if (tp + fp) > 0 else 0.0
    recall = tp / (tp + fn) if (tp + fn) > 0 else 0.0
    return {
        "true_hypo_count": int(np.sum(t_hypo)),
        "pred_hypo_count": int(np.sum(p_hypo)),
        "precision_pct": round(precision * 100.0, 2),
        "recall_pct": round(recall * 100.0, 2),
    }


def evaluate_predictions(
    y_true: np.ndarray,
    y_pred: np.ndarray,
    ci_low: np.ndarray | None = None,
    ci_high: np.ndarray | None = None,
) -> dict:
    """Compute RMSE, MAE, Clarke Error Grid zones, hypo recall, and CI coverage."""
    yt = np.asarray(y_true, dtype=np.float64)
    yp = np.asarray(y_pred, dtype=np.float64)
    err = yp - yt
    rmse = float(np.sqrt(np.mean(err ** 2)))
    mae = float(np.mean(np.abs(err)))
    clarke = clarke_error_grid_zones(yt, yp)

    result: dict = {
        "samples": int(len(yt)),
        "rmse_mg_dl": round(rmse, 2),
        "mae_mg_dl": round(mae, 2),
        "clarke_pct": clarke["pct"],
        "clarke_ab_pct": round(clarke["pct"]["A"] + clarke["pct"]["B"], 2),
        "hypo_lt_70": hypo_alert_metrics(yt, yp, threshold=70.0),
    }
    if ci_low is not None and ci_high is not None:
        lo = np.asarray(ci_low, dtype=np.float64)
        hi = np.asarray(ci_high, dtype=np.float64)
        cov = float(np.mean((yt >= lo) & (yt <= hi)) * 100.0)
        width = float(np.mean(hi - lo))
        result["ci_80_coverage_pct"] = round(cov, 2)
        result["ci_mean_width_mg_dl"] = round(width, 2)
    return result


# --- The predicted-low alert, per hypoglycaemia episode ------------------------------
# The rule mirrors backend/internal/domain/prediction.go: warn when the lower end of the
# 80% interval falls below (target_min - margin) while glucose is still at or above
# target_min. Repeats within 30 minutes are suppressed, as the API does.
HYPO_MG_DL = 70.0
REPEAT_MINUTES = 30
EPISODE_WINDOW_MINUTES = 60   # a warning counts if it came at most this long before the low
FALSE_ALARM_MINUTES = 45      # an alarm is false if glucose stays >= 70 this long after it
MAX_STEP_MINUTES = 15         # readings further apart than this are a gap


def predicted_low_fires(cgm_now: np.ndarray, ci_low: np.ndarray, margin: float) -> np.ndarray:
    """Where the predicted-low rule fires, for target_min = 70 mg/dL."""
    return (np.asarray(cgm_now) >= HYPO_MG_DL) & (np.asarray(ci_low) < HYPO_MG_DL - margin)


def alert_episode_metrics(frame, fires: np.ndarray) -> dict:
    """Score an alert rule on whole patients, the way a patient lives it.

    frame needs patient_id, timestamp and cgm_lag_0, with rows 5 or 15 minutes apart
    (HUPA-UCM keeps only the Libre's real readings, every 15 minutes). Readings more than
    MAX_STEP_MINUTES apart are a gap: time and episodes are not counted across it.
    An episode starts at a reading below 70 after at least 15 minutes at or above 70, and
    stays below 70 for at least 10 minutes after it. It is warned when an alert came 5 to
    60 minutes before it.
    """
    df = frame[["patient_id", "timestamp", "cgm_lag_0"]].copy()
    df["fires"] = np.asarray(fires, dtype=bool)
    episodes = warned = false_alarms = alerts = 0
    leads: list[float] = []
    minutes = 0.0
    for _, g in df.groupby("patient_id", sort=False):
        g = g.sort_values("timestamp")
        t = g["timestamp"].to_numpy("datetime64[m]").astype(np.int64)
        low = g["cgm_lag_0"].to_numpy() < HYPO_MG_DL
        step = np.diff(t)
        joined = step <= MAX_STEP_MINUTES  # joined[i]: row i+1 follows row i without a gap
        # each reading stands for the time until the next one; the last for one usual step
        usual = float(np.median(step)) if len(step) else 5.0
        minutes += float(np.minimum(step, MAX_STEP_MINUTES).sum()) + min(usual, MAX_STEP_MINUTES)

        sent, last = [], None
        for i in np.flatnonzero(g["fires"].to_numpy()):
            if last is None or t[i] - last >= REPEAT_MINUTES:
                sent.append(i)
                last = t[i]
        sent = np.asarray(sent, dtype=int)
        alerts += len(sent)
        low_times = t[low]
        for i in sent:
            k = np.searchsorted(low_times, t[i], side="right")
            if k >= len(low_times) or low_times[k] - t[i] > FALSE_ALARM_MINUTES:
                false_alarms += 1

        for i in np.flatnonzero(low[1:] & ~low[:-1] & joined) + 1:
            j = i - 1  # earliest reading of the unbroken stretch >= 70 before the low
            while j > 0 and joined[j - 1] and not low[j - 1]:
                j -= 1
            k = i  # last reading of the unbroken stretch < 70
            while k + 1 < len(t) and joined[k] and low[k + 1]:
                k += 1
            if t[i] - t[j] < 15 or t[k] - t[i] < 10:
                continue
            episodes += 1
            ahead = t[i] - t[sent] if len(sent) else np.array([])
            ahead = ahead[(ahead > 0) & (ahead <= EPISODE_WINDOW_MINUTES)]
            if len(ahead):
                warned += 1
                leads.append(float(ahead.max()))
    patient_days = minutes / 1440
    return {
        "patients": int(df["patient_id"].nunique()),
        "patient_days": round(patient_days, 1),
        "episodes": episodes,
        "warned_before_pct": round(100.0 * warned / episodes, 1) if episodes else 0.0,
        "median_lead_minutes": float(np.median(leads)) if leads else 0.0,
        "alerts": alerts,
        "false_alarms_per_day": round(false_alarms / patient_days, 2) if patient_days else 0.0,
    }
