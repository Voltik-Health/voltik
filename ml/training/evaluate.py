"""Clinical evaluation metrics and DB-safe post-processing (DVT-81)."""
from __future__ import annotations

import numpy as np

from training.features import MAX_GLUCOSE_MG_DL, MIN_GLUCOSE_MG_DL


def clamp_and_order_predictions(
    pred: np.ndarray | float,
    ci_low: np.ndarray | float,
    ci_high: np.ndarray | float,
) -> tuple[np.ndarray, np.ndarray, np.ndarray] | tuple[int, int, int]:
    """Clamp forecasts to [20, 550] ints and resolve any quantile crossing.

    PostgreSQL glucose_predictions requires:
      - predicted_mg_dl, ci_low_mg_dl, ci_high_mg_dl BETWEEN 20 AND 550
      - ck_prediction_interval: ci_low_mg_dl <= predicted_mg_dl <= ci_high_mg_dl
    """
    scalar = np.ndim(pred) == 0
    p = np.clip(np.rint(np.asarray(pred, dtype=np.float64)), MIN_GLUCOSE_MG_DL, MAX_GLUCOSE_MG_DL)
    lo = np.clip(
        np.rint(np.asarray(ci_low, dtype=np.float64)), MIN_GLUCOSE_MG_DL, MAX_GLUCOSE_MG_DL
    )
    hi = np.clip(
        np.rint(np.asarray(ci_high, dtype=np.float64)), MIN_GLUCOSE_MG_DL, MAX_GLUCOSE_MG_DL
    )

    lo = np.minimum(lo, p)
    hi = np.maximum(hi, p)

    p_int = p.astype(np.int64)
    lo_int = lo.astype(np.int64)
    hi_int = hi.astype(np.int64)

    if scalar:
        return int(p_int.item()), int(lo_int.item()), int(hi_int.item())
    return p_int, lo_int, hi_int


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
