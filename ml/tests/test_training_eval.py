"""Unit tests for Clarke Error Grid, DB clamping, and evaluation metrics."""
import numpy as np

from training.evaluate import (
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
    # Scalar quantile crossing + out-of-range
    p, lo, hi = clamp_and_order_predictions(12.3, 45.0, 8.0)
    assert isinstance(p, int) and isinstance(lo, int) and isinstance(hi, int)
    assert 20 <= lo <= p <= hi <= 550
    assert (p, lo, hi) == (20, 20, 20)

    # Vector quantile crossing + upper bound
    p_arr, lo_arr, hi_arr = clamp_and_order_predictions(
        np.array([110.4, 600.0]),
        np.array([125.0, 510.0]),
        np.array([95.0, 590.0]),
    )
    assert np.all((20 <= lo_arr) & (lo_arr <= p_arr) & (p_arr <= hi_arr) & (hi_arr <= 550))
    assert list(p_arr) == [110, 550]
    assert list(lo_arr) == [110, 510]
    assert list(hi_arr) == [110, 550]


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
