"""Unit tests for Clarke Error Grid, DB clamping, and evaluation metrics."""
import numpy as np

import pandas as pd

from training.evaluate import (
    alert_episode_metrics,
    clamp_and_order_predictions,
    clarke_error_grid_zones,
    evaluate_predictions,
)


def test_clarke_error_grid_all_zones():
    # (ref, pred) points representative of Zones A, B, C, D, E
    refs = np.array([100.0, 60.0, 200.0, 100.0, 40.0, 260.0, 50.0, 220.0])
    preds = np.array([105.0, 68.0, 300.0, 250.0, 120.0, 120.0, 220.0, 55.0])
    res = clarke_error_grid_zones(refs, preds)

    assert res["counts"]["A"] == 2  # (100,105), (60,68)
    assert res["counts"]["B"] == 1  # (200,300)
    assert res["counts"]["C"] == 1  # (100,250)
    assert res["counts"]["D"] == 2  # (40,120), (260,120)
    assert res["counts"]["E"] == 2  # (50,220), (220,55)
    assert sum(res["counts"].values()) == len(refs)


def test_clamp_and_order_predictions_enforces_db_invariants():
    p, lo, hi = clamp_and_order_predictions(
        np.array([12.3, 110.4, 600.0]),
        np.array([45.0, 125.0, 510.0]),
        np.array([8.0, 95.0, 590.0]),
    )
    assert np.all((20 <= lo) & (lo <= p) & (p <= hi) & (hi <= 550))
    assert list(p) == [20, 110, 550]
    assert list(lo) == [20, 110, 510]
    assert list(hi) == [20, 110, 550]


def test_evaluate_predictions_reports_coverage_and_hypo_metrics():
    y_true = np.array([60.0, 100.0, 140.0, 200.0])
    y_pred = np.array([65.0, 102.0, 138.0, 195.0])
    ci_lo = np.array([50.0, 90.0, 120.0, 180.0])
    ci_hi = np.array([80.0, 115.0, 155.0, 210.0])

    out = evaluate_predictions(y_true, y_pred, ci_lo, ci_hi)
    assert out["samples"] == 4
    assert out["clarke_pct"]["A"] == 100.0
    assert out["ci_80_coverage_pct"] == 100.0
    assert out["hypo_lt_70"]["recall_pct"] == 100.0
    assert out["hypo_lt_70"]["precision_pct"] == 100.0


def test_alert_episode_metrics_counts_warnings_lead_and_false_alarms():
    # 1 day at 5 minutes: a fall to 60 at 10:00, and a false alarm at 15:00
    t = pd.date_range("2026-01-01", periods=288, freq="5min")
    cgm = np.full(288, 120.0)
    cgm[120:126] = 60.0
    fires = np.zeros(288, dtype=bool)
    fires[[114, 116, 180]] = True  # 09:30, 09:40 (suppressed: < 30 min), 15:00
    out = alert_episode_metrics(
        pd.DataFrame({"patient_id": "p", "timestamp": t, "cgm_lag_0": cgm}), fires
    )
    assert out["episodes"] == 1
    assert out["warned_before_pct"] == 100.0
    assert out["median_lead_minutes"] == 30.0
    assert out["alerts"] == 2
    assert out["false_alarms_per_day"] == 1.0


def test_alert_episode_metrics_reads_15_minute_sensors_the_same_way():
    # The same day as a Libre gives it: one reading every 15 minutes
    t = pd.date_range("2026-01-01", periods=96, freq="15min")
    cgm = np.full(96, 120.0)
    cgm[40:42] = 60.0  # 10:00 and 10:15
    fires = np.zeros(96, dtype=bool)
    fires[[38, 60]] = True  # 09:30, 15:00
    out = alert_episode_metrics(
        pd.DataFrame({"patient_id": "p", "timestamp": t, "cgm_lag_0": cgm}), fires
    )
    assert out["patient_days"] == 1.0
    assert out["episodes"] == 1
    assert out["median_lead_minutes"] == 30.0
    assert out["false_alarms_per_day"] == 1.0


def test_alert_episode_metrics_ignores_lows_after_a_gap():
    t = pd.date_range("2026-01-01", periods=288, freq="5min").delete(range(100, 120))
    cgm = np.full(len(t), 120.0)
    cgm[100:106] = 60.0  # the first readings after a 100-minute gap
    out = alert_episode_metrics(
        pd.DataFrame({"patient_id": "p", "timestamp": t, "cgm_lag_0": cgm}),
        np.zeros(len(t), dtype=bool),
    )
    assert out["episodes"] == 0
