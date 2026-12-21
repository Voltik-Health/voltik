"""Feature engineering and train/serving parity."""
from datetime import timedelta

import numpy as np
import pandas as pd
import pytest

from training.features import (
    FEATURE_COLUMNS,
    build_feature_matrix,
    build_feature_row,
    linear_baseline,
)


def test_train_serving_parity_exact():
    """Vectorized training features must match single-row inference features."""
    start = pd.Timestamp("2026-04-10 08:00:00")
    # 6 hours of contiguous 5-min data (72 rows)
    rows = []
    for i in range(72):
        ts = start + timedelta(minutes=5 * i)
        rows.append(
            {
                "dataset": "test_ds",
                "region": "eu_pt",
                "patient_id": "p_parity",
                "split": "train",
                "timestamp": ts,
                "cgm_mg_dl": 110.0 + 15.0 * np.sin(i / 5.0),
                "carbs_g": 45.0 if i == 40 else (20.0 if i == 50 else 0.0),
                "insulin_u": 4.0 if i == 30 else (2.5 if i == 52 else 0.0),
            }
        )
    df = pd.DataFrame(rows)
    mat = build_feature_matrix(df)
    assert not mat.empty

    # Pick timestamp index i = 56 (12:40): look back 60m (i=45..56) & forward 30m (i=62)
    target_ts = start + timedelta(minutes=5 * 56)
    row_vec = mat[mat["timestamp"] == target_ts].iloc[0]

    cgm_60m = [df.iloc[k]["cgm_mg_dl"] for k in range(45, 57)]
    carbs_events = [
        ((target_ts - df.iloc[k]["timestamp"]).total_seconds() / 60.0, df.iloc[k]["carbs_g"])
        for k in range(57)
        if df.iloc[k]["carbs_g"] > 0
    ]
    insulin_events = [
        ((target_ts - df.iloc[k]["timestamp"]).total_seconds() / 60.0, df.iloc[k]["insulin_u"])
        for k in range(57)
        if df.iloc[k]["insulin_u"] > 0
    ]
    row_single = build_feature_row(
        cgm_60m=cgm_60m,
        carbs_events=carbs_events,
        insulin_events=insulin_events,
        minute_of_day=target_ts.hour * 60 + target_ts.minute,
    )

    for col in FEATURE_COLUMNS:
        assert row_vec[col] == pytest.approx(row_single[col], abs=1e-6), f"Mismatch in {col}"

    # Off-grid events count by 5-minute slot, as in training: an event 33 minutes ago sits
    # in the slot that ends 30 minutes ago, one 36 minutes ago in the slot before it.
    assert build_feature_row(cgm_60m, [(33.0, 10.0)], [], 0)["carbs_30m"] == 10.0
    assert build_feature_row(cgm_60m, [(36.0, 10.0)], [], 0)["carbs_30m"] == 0.0

    assert row_vec["carbs_30m"] == pytest.approx(20.0)
    assert row_vec["carbs_60m"] == pytest.approx(20.0)
    assert row_vec["carbs_120m"] == pytest.approx(65.0)
    assert row_vec["insulin_60m"] == pytest.approx(2.5)
    assert row_vec["insulin_120m"] == pytest.approx(2.5)
    assert row_vec["insulin_240m"] == pytest.approx(6.5)


def test_no_cross_patient_or_gap_leakage():
    start = pd.Timestamp("2026-04-10 08:00:00")
    p1 = pd.DataFrame(
        {
            "dataset": "test_ds",
            "region": "eu_pt",
            "patient_id": "p1",
            "split": "train",
            "timestamp": [start + timedelta(minutes=5 * i) for i in range(29)],
            "cgm_mg_dl": [100.0] * 15 + [np.nan] * 7 + [130.0] * 7,
            "carbs_g": 0.0,
            "insulin_u": 0.0,
        }
    )
    p2 = pd.DataFrame(
        {
            "dataset": "test_ds",
            "region": "eu_pt",
            "patient_id": "p2",
            "split": "train",
            "timestamp": [start + timedelta(minutes=5 * i) for i in range(18)],
            "cgm_mg_dl": [180.0] * 18,
            "carbs_g": 0.0,
            "insulin_u": 0.0,
        }
    )
    mat = build_feature_matrix(pd.concat([p1, p2], ignore_index=True))
    # p1 only has 15 contiguous valid rows (< 18 needed for 12 history + 6 target) -> 0 rows
    assert (mat["patient_id"] == "p1").sum() == 0
    # p2 has 18 contiguous rows -> exactly 1 valid row (index 11 predicting index 17)
    assert (mat["patient_id"] == "p2").sum() == 1


def test_linear_baseline_clamps_to_clinical_bounds():
    assert linear_baseline(50.0, 90.0) == 20.0
    assert linear_baseline(500.0, 400.0) == 550.0
    assert linear_baseline(120.0, 100.0) == 140.0


def test_interpolated_values_are_never_origin_or_target():
    start = pd.Timestamp("2026-04-10 08:00:00")
    n = 30
    df = pd.DataFrame(
        {
            "dataset": "d", "region": "eu_pt", "patient_id": "p", "split": "train",
            "timestamp": [start + timedelta(minutes=5 * i) for i in range(n)],
            "cgm_mg_dl": [100.0 + i for i in range(n)],
            "cgm_observed": [i % 3 == 0 for i in range(n)],
            "carbs_g": 0.0, "insulin_u": 0.0,
        }
    )
    mat = build_feature_matrix(df)
    origins = ((mat["timestamp"] - start).dt.total_seconds() // 300).astype(int)
    assert len(mat) > 0 and (origins % 3 == 0).all()
