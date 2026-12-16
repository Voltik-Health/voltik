"""Feature engineering shared between training and real-time inference (DVT-81).

Both the vectorized batch builder (used on cgm_harmonized.csv.gz) and the
single-request builder (used by FastAPI POST /predict in Part B) share the same
feature definitions and helpers so training and serving never drift apart.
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

FEATURE_COLUMNS: list[str] = CGM_LAG_COLUMNS + [
    "delta_5",
    "delta_15",
    "delta_30",
    "delta_55",
    "slope_15",
    "slope_30",
    "accel_15",
    "std_60",
    "carbs_30m",
    "carbs_60m",
    "carbs_120m",
    "insulin_60m",
    "insulin_120m",
    "insulin_240m",
    "hour_sin",
    "hour_cos",
]


def linear_baseline(cgm_now: float | np.ndarray, cgm_30m_ago: float | np.ndarray):
    """30-minute linear extrapolation baseline clamped to [20, 550] mg/dL."""
    raw = cgm_now + (cgm_now - cgm_30m_ago)
    return np.clip(raw, MIN_GLUCOSE_MG_DL, MAX_GLUCOSE_MG_DL)


def _window_sum(events: Sequence[tuple[float, float]], max_minutes_ago: float) -> float:
    return float(
        sum(val for mins_ago, val in events if 0.0 <= mins_ago <= max_minutes_ago and val > 0)
    )


def build_feature_row(
    cgm_60m: Sequence[float],
    carbs_events: Sequence[tuple[float, float]],
    insulin_events: Sequence[tuple[float, float]],
    minute_of_day: float,
) -> dict[str, float]:
    """Build one feature dictionary from relative-time inputs (no IDs/PII).

    Args:
        cgm_60m: 12 glucose readings ordered oldest (t-55m) to newest (t) in mg/dL.
        carbs_events: Sequence of (minutes_ago, grams) covering up to 120 min ago.
        insulin_events: Sequence of (minutes_ago, units) covering up to 240 min ago.
        minute_of_day: Minutes elapsed since local midnight in [0, 1440).
    """
    if len(cgm_60m) != CGM_STEPS:
        raise ValueError(f"Expected {CGM_STEPS} CGM readings, got {len(cgm_60m)}")

    arr = np.asarray(cgm_60m, dtype=np.float64)
    if np.any(np.isnan(arr)):
        raise ValueError("cgm_60m cannot contain NaN")

    # Reverse so index 0 is t (lag 0) and index 11 is t-55m (lag 55)
    lags = arr[::-1]
    g0 = float(lags[0])
    g5 = float(lags[1])
    g15 = float(lags[3])
    g30 = float(lags[6])
    g55 = float(lags[11])

    angle = 2.0 * math.pi * (float(minute_of_day) % 1440.0) / 1440.0

    row: dict[str, float] = {
        f"cgm_lag_{i * STEP_MINUTES}": float(lags[i]) for i in range(CGM_STEPS)
    }
    row.update(
        {
            "delta_5": g0 - g5,
            "delta_15": g0 - g15,
            "delta_30": g0 - g30,
            "delta_55": g0 - g55,
            "slope_15": (g0 - g15) / 15.0,
            "slope_30": (g0 - g30) / 30.0,
            "accel_15": (g0 - g15) - (g15 - g30),
            "std_60": float(np.std(lags, ddof=0)),
            "carbs_30m": _window_sum(carbs_events, 30.0),
            "carbs_60m": _window_sum(carbs_events, 60.0),
            "carbs_120m": _window_sum(carbs_events, 120.0),
            "insulin_60m": _window_sum(insulin_events, 60.0),
            "insulin_120m": _window_sum(insulin_events, 120.0),
            "insulin_240m": _window_sum(insulin_events, 240.0),
            "hour_sin": math.sin(angle),
            "hour_cos": math.cos(angle),
        }
    )
    return row


def _patient_features(grp: pd.DataFrame) -> pd.DataFrame:
    """Compute lagged features and +30m target for one contiguous 5-min patient."""
    g = grp.sort_values("timestamp").reset_index(drop=True)
    ts = pd.to_datetime(g["timestamp"])
    cgm = g["cgm_mg_dl"].astype("float64")
    carbs = g["carbs_g"].astype("float64")
    insulin = g["insulin_u"].astype("float64")

    out = pd.DataFrame(
        {
            "dataset": g["dataset"],
            "region": g["region"],
            "patient_id": g["patient_id"],
            "split": g["split"],
            "timestamp": ts,
        }
    )

    for i in range(CGM_STEPS):
        out[f"cgm_lag_{i * STEP_MINUTES}"] = cgm.shift(i)

    out["delta_5"] = out["cgm_lag_0"] - out["cgm_lag_5"]
    out["delta_15"] = out["cgm_lag_0"] - out["cgm_lag_15"]
    out["delta_30"] = out["cgm_lag_0"] - out["cgm_lag_30"]
    out["delta_55"] = out["cgm_lag_0"] - out["cgm_lag_55"]
    out["slope_15"] = out["delta_15"] / 15.0
    out["slope_30"] = out["delta_30"] / 30.0
    out["accel_15"] = (out["cgm_lag_0"] - out["cgm_lag_15"]) - (
        out["cgm_lag_15"] - out["cgm_lag_30"]
    )
    out["std_60"] = cgm.rolling(window=CGM_STEPS, min_periods=CGM_STEPS).std(ddof=0)

    # 7 steps = [t-30m .. t], 13 = [t-60m .. t], 25 = [t-120m .. t], 49 = [t-240m .. t]
    out["carbs_30m"] = carbs.rolling(window=7, min_periods=1).sum()
    out["carbs_60m"] = carbs.rolling(window=13, min_periods=1).sum()
    out["carbs_120m"] = carbs.rolling(window=25, min_periods=1).sum()

    out["insulin_60m"] = insulin.rolling(window=13, min_periods=1).sum()
    out["insulin_120m"] = insulin.rolling(window=25, min_periods=1).sum()
    out["insulin_240m"] = insulin.rolling(window=49, min_periods=1).sum()

    minute_of_day = ts.dt.hour * 60.0 + ts.dt.minute
    angle = 2.0 * np.pi * (minute_of_day / 1440.0)
    out["hour_sin"] = np.sin(angle)
    out["hour_cos"] = np.cos(angle)

    out["target_30m"] = cgm.shift(-HORIZON_STEPS)
    out["baseline_30m"] = linear_baseline(out["cgm_lag_0"], out["cgm_lag_30"])

    # Require exact 55-min backward span and 30-min forward span with zero missing CGM values
    span_back_ok = (ts - ts.shift(CGM_STEPS - 1)).dt.total_seconds() == 55 * 60
    span_fwd_ok = (ts.shift(-HORIZON_STEPS) - ts).dt.total_seconds() == 30 * 60
    required = CGM_LAG_COLUMNS + ["target_30m"]
    valid_mask = span_back_ok & span_fwd_ok & out[required].notna().all(axis=1)
    return out.loc[valid_mask].reset_index(drop=True)


def build_feature_matrix(df: pd.DataFrame) -> pd.DataFrame:
    """Build supervised (X, y, baseline) rows across all patients without cross-leakage."""
    if df.empty:
        return pd.DataFrame()
    frames = [_patient_features(grp) for _, grp in df.groupby("patient_id", sort=False)]
    frames = [f for f in frames if not f.empty]
    return pd.concat(frames, ignore_index=True) if frames else pd.DataFrame()
