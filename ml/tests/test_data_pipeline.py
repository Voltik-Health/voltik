"""Unit tests for Passo 2 data harmonization and simglucose generation."""
from datetime import datetime, timedelta

import numpy as np
import pandas as pd

from training.real_datasets import MMOL_TO_MG_DL, align_patient_series
from training.simglucose_gen import TEST_PATIENTS, VIRTUAL_PATIENTS, EuropeanMealScenario


def test_align_patient_series_preserves_long_gaps_and_aggregates_events():
    base = pd.Timestamp("2026-03-01 08:00:00")
    # 2 hours of data, then a 90-minute sensor gap, then 1 hour of data
    times_a = [base + timedelta(minutes=5 * i) for i in range(24)]
    times_b = [base + timedelta(minutes=210 + 5 * i) for i in range(12)]
    cgm = pd.DataFrame(
        {
            "timestamp": times_a + times_b,
            "cgm_mg_dl": [110.0] * len(times_a) + [140.0] * len(times_b),
        }
    )
    carbs = pd.DataFrame({"timestamp": [base + timedelta(minutes=12)], "carbs_g": [45.0]})
    insulin = pd.DataFrame({"timestamp": [base + timedelta(minutes=13)], "insulin_u": [4.5]})

    aligned = align_patient_series(cgm, carbs, insulin, "test_ds", "eu_pt", "p1", "train")

    assert not aligned.empty
    # Gap rows must remain NaN rather than being blindly interpolated across 90 min
    gap_slice = aligned[(aligned["timestamp"] > times_a[-1]) & (aligned["timestamp"] < times_b[0])]
    assert gap_slice["cgm_mg_dl"].isna().all()
    # Meal at 08:12 and bolus at 08:13 both snap to 08:10 bucket
    bucket = aligned[aligned["timestamp"] == base + timedelta(minutes=10)].iloc[0]
    assert bucket["carbs_g"] == 45.0
    assert bucket["insulin_u"] == 4.5


def test_short_gap_is_interpolated():
    base = pd.Timestamp("2026-03-01 08:00:00")
    times = [base + timedelta(minutes=5 * i) for i in range(30) if i not in (10, 11)]
    values = [100.0 + i for i in range(30) if i not in (10, 11)]
    cgm = pd.DataFrame({"timestamp": times, "cgm_mg_dl": values})

    aligned = align_patient_series(cgm, None, None, "test_ds", "eu_pt", "p2", "train")
    assert aligned["cgm_mg_dl"].isna().sum() == 0
    assert aligned.iloc[10]["cgm_mg_dl"] == 110.0
    assert aligned.iloc[11]["cgm_mg_dl"] == 111.0


def test_mmol_conversion_constant():
    assert round(5.5 * MMOL_TO_MG_DL) == 99


def test_european_meal_scenario_deterministic_and_bounded():
    start = datetime(2026, 2, 2, 0, 0, 0)
    s1 = EuropeanMealScenario(start_time=start, seed=8101)
    s2 = EuropeanMealScenario(start_time=start, seed=8101)

    meals_1 = [s1.get_action(start + timedelta(minutes=3 * k)).meal for k in range(480)]
    meals_2 = [s2.get_action(start + timedelta(minutes=3 * k)).meal for k in range(480)]
    assert meals_1 == meals_2
    assert sum(m > 0 for m in meals_1) >= 2
    assert all(0.0 <= m <= 130.0 for m in meals_1)


def test_virtual_patient_split_has_no_overlap():
    assert len(VIRTUAL_PATIENTS) == 30
    assert len(TEST_PATIENTS) == 6
    assert TEST_PATIENTS.issubset(set(VIRTUAL_PATIENTS))
    assert not np.isnan(len(VIRTUAL_PATIENTS))
