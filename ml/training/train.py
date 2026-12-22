"""Train and benchmark Voltik's 30-minute glucose forecast (DVT-81).

1. Training patients are split again, by patient, into fit and validation sets.
2. Two candidates are fitted on the fit patients: real_only (real people only) and
   hybrid_real_plus_sim (plus 24 simglucose profiles). Each is a triplet of
   HistGradientBoosting models: the forecast and the 10th/90th percentiles.
3. The candidate with the lower RMSE on the validation patients wins, and the margin of
   the predicted-low alert is chosen on them too. The test patients play no part.
4. The winner is fitted again on all training patients, scored on the test patients
   against two baselines, and saved to artifacts/model.joblib with artifacts/metrics.json.

Usage:
    uv run python -m training.train
"""
from __future__ import annotations

import json
import time
from pathlib import Path

import joblib
import numpy as np
import pandas as pd
import sklearn
from sklearn.ensemble import HistGradientBoostingRegressor

from training.evaluate import (
    alert_episode_metrics,
    clamp_and_order_predictions,
    evaluate_predictions,
    predicted_low_fires,
)
from training.features import FEATURE_COLUMNS, MONOTONIC, build_feature_matrix

ML_DIR = Path(__file__).resolve().parents[1]
DATA_PATH = ML_DIR / "data" / "processed" / "cgm_harmonized.csv.gz"
ARTIFACTS_DIR = ML_DIR / "artifacts"
MODEL_VERSION = "voltik-hgb-v1.1.0"

HGB_PARAMS = {
    "max_iter": 300,
    "learning_rate": 0.06,
    "max_leaf_nodes": 63,
    "min_samples_leaf": 50,
    "l2_regularization": 1.0,
    "early_stopping": False,  # the default holds out random rows: neighbours of the same patient
    "monotonic_cst": [MONOTONIC.get(c, 0) for c in FEATURE_COLUMNS],
    "random_state": 42,
}

# Margins (mg/dL below target_min) tried for the predicted-low alert, and the most false
# alarms per patient-day accepted when choosing one. More would teach people to ignore it.
ALERT_MARGINS = [4, 6, 8, 10, 12, 14]
MAX_FALSE_ALARMS_PER_DAY = 0.5


def fit_triplet(frame: pd.DataFrame) -> dict:
    """Fit the forecast (squared error) and its 10% and 90% quantiles."""
    X, y = frame[FEATURE_COLUMNS], frame["target_30m"].to_numpy()
    models = {
        "main": HistGradientBoostingRegressor(loss="squared_error", **HGB_PARAMS),
        "q10": HistGradientBoostingRegressor(loss="quantile", quantile=0.10, **HGB_PARAMS),
        "q90": HistGradientBoostingRegressor(loss="quantile", quantile=0.90, **HGB_PARAMS),
    }
    for model in models.values():
        model.fit(X, y)
    return models


def predict_triplet(models: dict, X: pd.DataFrame) -> tuple[np.ndarray, np.ndarray, np.ndarray]:
    """Forecast, ci_low and ci_high as the API returns them."""
    return clamp_and_order_predictions(
        models["main"].predict(X), models["q10"].predict(X), models["q90"].predict(X)
    )


def split_validation(feat: pd.DataFrame) -> pd.Series:
    """Every 5th training patient of each dataset becomes a validation patient."""
    train = feat[feat["split"] == "train"]
    val_ids = {
        pid
        for _, ids in train.groupby("dataset")["patient_id"]
        for pid in sorted(ids.unique())[2::5]
    }
    role = feat["split"].copy()
    role[(feat["split"] == "train") & feat["patient_id"].isin(val_ids)] = "validation"
    return role


def test_slices(feat: pd.DataFrame) -> dict[str, pd.DataFrame]:
    """Held-out patients: pooled, Europe, each dataset, D1NAMO and the simulator."""
    held_out = feat["role"].isin(["test", "external_eu_test"])
    real = feat[held_out & (feat["dataset"] != "simglucose")]
    slices = {
        "real_test_all": real,
        "real_test_eu": real[real["region"].str.startswith("eu_")],
    }
    for dataset, part in real.groupby("dataset"):
        slices[f"test_{dataset}"] = part
    slices["simglucose_test"] = feat[(feat["role"] == "test") & (feat["dataset"] == "simglucose")]
    return slices


def score(frame: pd.DataFrame, models: dict, margin: float) -> dict:
    """Accuracy of the model and of the two baselines, and of the alerts, on one slice."""
    y = frame["target_30m"].to_numpy()
    pred, lo, hi = predict_triplet(models, frame[FEATURE_COLUMNS])
    linear = np.rint(frame["baseline_30m"].to_numpy())
    now = frame["cgm_lag_0"].to_numpy()
    return {
        "patients": int(frame["patient_id"].nunique()),
        "last_value": evaluate_predictions(y, now),
        "baseline_linear": evaluate_predictions(y, linear),
        "model": evaluate_predictions(y, pred, lo, hi),
        "alert_model": alert_episode_metrics(frame, predicted_low_fires(now, lo, margin)),
        "alert_baseline_linear": alert_episode_metrics(frame, (now >= 70) & (linear < 70)),
    }


def run_training(data_path: Path = DATA_PATH, out_dir: Path = ARTIFACTS_DIR) -> dict:
    print(f"Loading {data_path} ...")
    feat = build_feature_matrix(pd.read_csv(data_path, parse_dates=["timestamp"]))
    feat["role"] = split_validation(feat)
    counts = feat["role"].value_counts().items()
    print(f"{len(feat):,} rows: " + ", ".join(f"{k} {v:,}" for k, v in counts))

    fit = feat[feat["role"] == "train"]
    val = feat[(feat["role"] == "validation") & (feat["dataset"] != "simglucose")]
    candidates = {
        "real_only": fit[fit["dataset"] != "simglucose"],
        "hybrid_real_plus_sim": fit,
    }
    selection = {}
    fitted = {}
    for name, rows in candidates.items():
        t0 = time.time()
        fitted[name] = fit_triplet(rows)
        pred, _, _ = predict_triplet(fitted[name], val[FEATURE_COLUMNS])
        selection[name] = {
            "fit_rows": int(len(rows)),
            "validation": evaluate_predictions(val["target_30m"].to_numpy(), pred),
            "seconds": round(time.time() - t0, 1),
        }
        print(f"  {name}: validation RMSE {selection[name]['validation']['rmse_mg_dl']}")
    winner = min(selection, key=lambda n: selection[n]["validation"]["rmse_mg_dl"])

    _, val_lo, _ = predict_triplet(fitted[winner], val[FEATURE_COLUMNS])
    margins = {
        m: alert_episode_metrics(val, predicted_low_fires(val["cgm_lag_0"].to_numpy(), val_lo, m))
        for m in ALERT_MARGINS
    }
    allowed = [
        m for m in ALERT_MARGINS if margins[m]["false_alarms_per_day"] <= MAX_FALSE_ALARMS_PER_DAY
    ]
    if allowed:
        margin = max(allowed, key=lambda m: margins[m]["warned_before_pct"])
    else:
        margin = max(ALERT_MARGINS)
    print(f"Winner {winner}; predicted-low margin {margin} mg/dL")

    train_all = feat[feat["role"].isin(["train", "validation"])]
    if winner == "real_only":
        train_all = train_all[train_all["dataset"] != "simglucose"]
    final = fit_triplet(train_all)

    out_dir.mkdir(parents=True, exist_ok=True)
    model_path = out_dir / "model.joblib"
    joblib.dump(
        {
            "model_version": MODEL_VERSION,
            "sklearn_version": sklearn.__version__,
            "feature_columns": FEATURE_COLUMNS,
            **final,
        },
        model_path,
        compress=3,
    )
    report = {
        "model_version": MODEL_VERSION,
        "sklearn_version": sklearn.__version__,
        "selected_candidate": winner,
        "selection_on_validation_patients": selection,
        "predicted_low_margin_mg_dl": margin,
        "predicted_low_margin_search": {str(m): v for m, v in margins.items()},
        "final_train_rows": int(len(train_all)),
        "model_size_mb": round(model_path.stat().st_size / 1e6, 2),
        "evaluation": {
            name: score(rows, final, margin)
            for name, rows in test_slices(feat).items()
            if len(rows)
        },
    }
    (out_dir / "metrics.json").write_text(json.dumps(report, indent=2) + "\n")
    print(f"Saved {model_path} ({report['model_size_mb']} MB) and metrics.json")
    return report


if __name__ == "__main__":
    run_training()
