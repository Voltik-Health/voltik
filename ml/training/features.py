"""Features of the 30-minute glucose forecast, shared by training and the API (DVT-81).

Training builds them for every row of cgm_harmonized.csv.gz (build_feature_matrix);
the prediction service builds one row per request (build_feature_row). Both use the
same helpers, and tests/test_features.py checks that they give the same numbers.
"""
from __future__ import annotations

import math
from typing import Sequence

import numpy as np
import pandas as pd

MIN_GLUCOSE_MG_DL = 20.0
MAX_GLUCOSE_MG_DL = 550.0
CGM_STEPS = 12          # 12 points * 5 min = 60 min history (t-55 .. t)
HORIZON_STEPS = 6       # 6 * 5 min = +30 min forecast target
STEP_MINUTES = 5

CGM_LAG_COLUMNS: list[str] = [f"cgm_lag_{i * STEP_MINUTES}" for i in range(CGM_STEPS)]

# Event windows, in minutes before t: (feature name, input column, window).
EVENT_WINDOWS: list[tuple[str, str, int]] = [
    ("carbs_30m", "carbs_g", 30),
    ("carbs_60m", "carbs_g", 60),
    ("carbs_120m", "carbs_g", 120),
    ("insulin_60m", "insulin_u", 60),
    ("insulin_120m", "insulin_u", 120),
    ("insulin_240m", "insulin_u", 240),
]

FEATURE_COLUMNS: list[str] = CGM_LAG_COLUMNS + [
    "delta_5",
    "delta_15",
    "delta_30",
    "delta_55",
    "accel_15",
    "std_60",
    *[name for name, _, _ in EVENT_WINDOWS],
    "hour_sin",
    "hour_cos",
]

# More carbohydrate can only raise the forecast and more insulin only lower it. Without
# this the model learns the opposite from the data (boluses come with meals).
MONOTONIC: dict[str, int] = {
    name: (1 if column == "carbs_g" else -1) for name, column, _ in EVENT_WINDOWS
}


def linear_baseline(cgm_now, cgm_30m_ago):
    """30-minute linear extrapolation baseline clamped to [20, 550] mg/dL."""
    raw = cgm_now + (cgm_now - cgm_30m_ago)
    return np.clip(raw, MIN_GLUCOSE_MG_DL, MAX_GLUCOSE_MG_DL)


def _dynamics(g0, g5, g15, g30, g55) -> dict:
    """Trend features from the readings at t, t-5, t-15, t-30 and t-55 (numbers or columns)."""
    return {
        "delta_5": g0 - g5,
        "delta_15": g0 - g15,
        "delta_30": g0 - g30,
        "delta_55": g0 - g55,
        "accel_15": (g0 - g15) - (g15 - g30),
    }


def _time_of_day(minute_of_day) -> dict:
    angle = 2.0 * np.pi * (np.asarray(minute_of_day, dtype=np.float64) % 1440.0) / 1440.0
    return {"hour_sin": np.sin(angle), "hour_cos": np.cos(angle)}


def build_feature_row(
    cgm_60m: Sequence[float],
    carbs_events: Sequence[tuple[float, float]],
    insulin_events: Sequence[tuple[float, float]],
    minute_of_day: float,
) -> dict[str, float]:
    """Build one feature row from relative times only (no identifiers).

    Args:
        cgm_60m: 12 glucose readings, oldest (t-55) to newest (t), in mg/dL.
        carbs_events: (minutes_ago, grams) pairs.
        insulin_events: (minutes_ago, units) pairs, rapid-acting boluses only.
        minute_of_day: minutes since local midnight at t.
    """
    if len(cgm_60m) != CGM_STEPS:
        raise ValueError(f"Expected {CGM_STEPS} CGM readings, got {len(cgm_60m)}")
    lags = [float(v) for v in reversed(cgm_60m)]  # lags[i] is the reading at t - 5*i

    events = {"carbs_g": carbs_events, "insulin_u": insulin_events}
    row: dict[str, float] = dict(zip(CGM_LAG_COLUMNS, lags))
    row.update(_dynamics(lags[0], lags[1], lags[3], lags[6], lags[11]))
    row["std_60"] = float(np.std(lags))
    for name, column, window in EVENT_WINDOWS:
        # Training puts each event in the 5-minute slot that ends at or after it, so it
        # looks up to 5 minutes more recent: count minutes_ago the same way.
        row[name] = float(
            sum(
                value
                for ago, value in events[column]
                if value > 0 and 0 <= STEP_MINUTES * math.floor(ago / STEP_MINUTES) <= window
            )
        )
    row.update({k: float(v) for k, v in _time_of_day(minute_of_day).items()})
    return row


def _patient_features(grp: pd.DataFrame) -> pd.DataFrame:
    """Feature rows and the +30 min target for one patient on a 5-minute grid."""
    g = grp.sort_values("timestamp").reset_index(drop=True)
    ts = pd.to_datetime(g["timestamp"])
    cgm = g["cgm_mg_dl"].astype("float64")

    out = g[["dataset", "region", "patient_id", "split"]].copy()
    out["timestamp"] = ts
    for i, col in enumerate(CGM_LAG_COLUMNS):
        out[col] = cgm.shift(i)
    out = out.assign(
        **_dynamics(
            out["cgm_lag_0"], out["cgm_lag_5"], out["cgm_lag_15"],
            out["cgm_lag_30"], out["cgm_lag_55"],
        )
    )
    out["std_60"] = cgm.rolling(window=CGM_STEPS, min_periods=CGM_STEPS).std(ddof=0)
    for name, column, window in EVENT_WINDOWS:
        steps = window // STEP_MINUTES + 1  # e.g. 30 min = slots t-30 .. t
        out[name] = g[column].astype("float64").rolling(window=steps, min_periods=1).sum()
    out = out.assign(**_time_of_day(ts.dt.hour * 60.0 + ts.dt.minute))

    out["target_30m"] = cgm.shift(-HORIZON_STEPS)
    out["baseline_30m"] = linear_baseline(out["cgm_lag_0"], out["cgm_lag_30"])

    # A full 55-minute history and a 30-minute target with no hole longer than the
    # interpolation limit. The origin and the target must be real sensor readings, as
    # in the API, where t is always the newest reading.
    span_back_ok = (ts - ts.shift(CGM_STEPS - 1)).dt.total_seconds() == 55 * 60
    span_fwd_ok = (ts.shift(-HORIZON_STEPS) - ts).dt.total_seconds() == 30 * 60
    valid = span_back_ok & span_fwd_ok & out[CGM_LAG_COLUMNS + ["target_30m"]].notna().all(axis=1)
    if "cgm_observed" in g:
        observed = g["cgm_observed"].astype(bool)
        valid &= observed & observed.shift(-HORIZON_STEPS, fill_value=False)
    return out.loc[valid].reset_index(drop=True)


def build_feature_matrix(df: pd.DataFrame) -> pd.DataFrame:
    """Feature rows of every patient, never mixing two patients in one window."""
    frames = [_patient_features(grp) for _, grp in df.groupby("patient_id", sort=False)]
    frames = [f for f in frames if not f.empty]
    return pd.concat(frames, ignore_index=True) if frames else pd.DataFrame()
