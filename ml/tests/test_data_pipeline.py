"""Data harmonization: the 5-minute grid, interpolation, event cleaning and HUPA-UCM."""
from datetime import datetime, timedelta

import numpy as np
import pandas as pd

from training.real_datasets import (
    MMOL_TO_MG_DL,
    _hupa_carbs_grams,
    _hupa_sensor_readings,
    align_patient_series,
)
from training.simglucose_gen import TEST_PATIENTS, VIRTUAL_PATIENTS, EuropeanMealScenario

BASE = pd.Timestamp("2026-03-01 08:00:00")


def test_align_keeps_long_gaps_and_puts_events_in_the_slot_that_ends_after_them():
    # 2 hours of data, a 90-minute sensor gap, then 1 hour of data
    times_a = [BASE + timedelta(minutes=5 * i) for i in range(24)]
    times_b = [BASE + timedelta(minutes=210 + 5 * i) for i in range(12)]
    cgm = pd.DataFrame(
        {"timestamp": times_a + times_b, "cgm_mg_dl": [110.0] * 24 + [140.0] * 12}
    )
    carbs = pd.DataFrame({"timestamp": [BASE + timedelta(minutes=12)], "carbs_g": [45.0]})
    insulin = pd.DataFrame({"timestamp": [BASE + timedelta(minutes=13)], "insulin_u": [4.5]})

    aligned = align_patient_series(cgm, carbs, insulin, "test_ds", "eu_pt", "p1", "train")

    gap = aligned[(aligned["timestamp"] > times_a[-1]) & (aligned["timestamp"] < times_b[0])]
    assert gap["cgm_mg_dl"].isna().all()
    # 08:12 and 08:13 happened before 08:15, not before 08:10
    slot = aligned.set_index("timestamp").loc[BASE + timedelta(minutes=15)]
    assert slot["carbs_g"] == 45.0 and slot["insulin_u"] == 4.5
    assert aligned.set_index("timestamp").loc[BASE + timedelta(minutes=10), "carbs_g"] == 0.0


def test_short_gap_is_interpolated_and_marked_as_not_observed():
    times = [BASE + timedelta(minutes=5 * i) for i in range(30) if i not in (10, 11)]
    values = [100.0 + i for i in range(30) if i not in (10, 11)]
    cgm = pd.DataFrame({"timestamp": times, "cgm_mg_dl": values})
    aligned = align_patient_series(cgm, None, None, "d", "eu_pt", "p2", "train")
    assert aligned["cgm_mg_dl"].isna().sum() == 0
    assert list(aligned["cgm_mg_dl"].iloc[10:12]) == [110.0, 111.0]
    assert list(aligned["cgm_observed"].iloc[9:13]) == [True, False, False, True]


def test_implausible_log_entries_are_dropped():
    times = [BASE + timedelta(minutes=5 * i) for i in range(30)]
    cgm = pd.DataFrame({"timestamp": times, "cgm_mg_dl": 120.0})
    carbs = pd.DataFrame({"timestamp": times[2:4], "carbs_g": [60.0, 1430.0]})
    insulin = pd.DataFrame({"timestamp": times[2:4], "insulin_u": [6.0, 476.0]})
    aligned = align_patient_series(cgm, carbs, insulin, "d", "us", "p3", "train")
    assert aligned["carbs_g"].sum() == 60.0
    assert aligned["insulin_u"].sum() == 6.0


def test_hupa_keeps_only_the_libre_readings_of_a_15_minute_patient():
    time = pd.Series([BASE + timedelta(minutes=5 * i) for i in range(60)])
    knots = 100 + 20 * np.sin(np.arange(20))
    glucose = pd.Series(np.interp(np.arange(60), np.arange(0, 60, 3), knots))
    kept = _hupa_sensor_readings(time, glucose)
    assert kept.notna().sum() == 20
    assert (kept.dropna().index % 3 == 0).all()

    noisy = pd.Series(100 + 20 * np.sin(np.arange(60) * 1.3))
    assert _hupa_sensor_readings(time, noisy).notna().all()


def test_hupa_carbohydrate_portions_become_grams():
    assert list(_hupa_carbs_grams(pd.Series([0.0, 3.0, 5.0, 2.0]))) == [0.0, 30.0, 50.0, 20.0]
    assert list(_hupa_carbs_grams(pd.Series([0.0, 45.0, 80.0]))) == [0.0, 45.0, 80.0]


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
