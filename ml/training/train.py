"""Train and benchmark Voltik's 30-minute glucose prediction models (DVT-81).

Trains two candidate HistGradientBoosting ensembles (each with main + q10 + q90):
  1. real_only: trained strictly on the 70 real human training patients
  2. hybrid_real_plus_sim: trained on real humans + 24 simglucose virtual profiles

Both are compared against the 30-minute linear extrapolation baseline across
unseen real patients (overall, EU-only, Spain-only, Switzerland external) and
unseen simglucose patients. The best model on real unseen patients is saved to
ml/artifacts/model.joblib.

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
from sklearn.ensemble import HistGradientBoostingRegressor

from training.evaluate import clamp_and_order_predictions, evaluate_predictions
from training.features import FEATURE_COLUMNS, build_feature_matrix

ML_DIR = Path(__file__).resolve().parents[1]
DATA_PATH = ML_DIR / "data" / "processed" / "cgm_harmonized.csv.gz"
ARTIFACTS_DIR = ML_DIR / "artifacts"
MODEL_VERSION = "voltik-hgb-v1.0.0"

HGB_PARAMS = {
    "max_iter": 300,
    "learning_rate": 0.06,
    "max_leaf_nodes": 63,
    "min_samples_leaf": 50,
    "l2_regularization": 1.0,
    "random_state": 42,
}


def train_quantile_triplet(X_train: pd.DataFrame, y_train: np.ndarray) -> dict:
    """Fit main (squared_error) and 10%/90% quantile regressors."""
    t0 = time.time()
    main_model = HistGradientBoostingRegressor(loss="squared_error", **HGB_PARAMS)
    main_model.fit(X_train, y_train)

    q10_model = HistGradientBoostingRegressor(loss="quantile", quantile=0.10, **HGB_PARAMS)
    q10_model.fit(X_train, y_train)

    q90_model = HistGradientBoostingRegressor(loss="quantile", quantile=0.90, **HGB_PARAMS)
    q90_model.fit(X_train, y_train)

    return {
        "main": main_model,
        "q10": q10_model,
        "q90": q90_model,
        "train_seconds": round(time.time() - t0, 2),
    }


def predict_triplet(bundle: dict, X: pd.DataFrame) -> tuple[np.ndarray, np.ndarray, np.ndarray]:
    """Predict clamped, ordered integer values (pred, ci_low, ci_high)."""
    raw_pred = bundle["main"].predict(X)
    raw_lo = bundle["q10"].predict(X)
    raw_hi = bundle["q90"].predict(X)
    return clamp_and_order_predictions(raw_pred, raw_lo, raw_hi)


def evaluation_slices(feat_df: pd.DataFrame) -> dict[str, pd.DataFrame]:
    """Build non-overlapping held-out evaluation slices."""
    real_test = feat_df[(feat_df["split"] == "test") & (feat_df["dataset"] != "simglucose")]
    eu_test = real_test[real_test["region"].str.startswith("eu_")]
    hupa_test = real_test[real_test["dataset"] == "hupa_ucm"]
    d1namo_ext = feat_df[feat_df["split"] == "external_eu_test"]
    sim_test = feat_df[(feat_df["split"] == "test") & (feat_df["dataset"] == "simglucose")]
    return {
        "real_test_all": real_test,
        "real_test_eu": eu_test,
        "real_test_es_hupa": hupa_test,
        "d1namo_external_ch": d1namo_ext,
        "simglucose_test": sim_test,
    }


def run_training(data_path: Path = DATA_PATH, out_dir: Path = ARTIFACTS_DIR) -> dict:
    """Load dataset, train real_only vs hybrid, benchmark against baseline, and save."""
    print(f"Loading harmonized dataset from {data_path}...")
    raw_df = pd.read_csv(data_path)
    feat_df = build_feature_matrix(raw_df)
    print(f"Total supervised samples: {len(feat_df):,}")

    train_all = feat_df[feat_df["split"] == "train"]
    train_real = train_all[train_all["dataset"] != "simglucose"]

    print(f"Training 'real_only' on {len(train_real):,} real samples...")
    real_bundle = train_quantile_triplet(
        train_real[FEATURE_COLUMNS], train_real["target_30m"].to_numpy()
    )
    print(f"  done in {real_bundle['train_seconds']}s")

    print(f"Training 'hybrid_real_plus_sim' on {len(train_all):,} samples...")
    hybrid_bundle = train_quantile_triplet(
        train_all[FEATURE_COLUMNS], train_all["target_30m"].to_numpy()
    )
    print(f"  done in {hybrid_bundle['train_seconds']}s")

    slices = evaluation_slices(feat_df)
    comparison: dict[str, dict] = {}
    for slice_name, sdf in slices.items():
        if sdf.empty:
            continue
        X_s = sdf[FEATURE_COLUMNS]
        y_s = sdf["target_30m"].to_numpy()
        base_pred = np.rint(sdf["baseline_30m"].to_numpy()).astype(np.int64)

        r_pred, r_lo, r_hi = predict_triplet(real_bundle, X_s)
        h_pred, h_lo, h_hi = predict_triplet(hybrid_bundle, X_s)

        comparison[slice_name] = {
            "patients": int(sdf["patient_id"].nunique()),
            "baseline_linear": evaluate_predictions(y_s, base_pred),
            "real_only": evaluate_predictions(y_s, r_pred, r_lo, r_hi),
            "hybrid_real_plus_sim": evaluate_predictions(y_s, h_pred, h_lo, h_hi),
        }

    # Pick the candidate with lower RMSE on unseen real patients (real_test_all)
    real_rmse = comparison["real_test_all"]["real_only"]["rmse_mg_dl"]
    hybrid_rmse = comparison["real_test_all"]["hybrid_real_plus_sim"]["rmse_mg_dl"]
    winner_name = "real_only" if real_rmse <= hybrid_rmse else "hybrid_real_plus_sim"
    winner_bundle = real_bundle if winner_name == "real_only" else hybrid_bundle
    print(f"Selected winner model: {winner_name} (real_test_all RMSE: "
          f"real_only={real_rmse} vs hybrid={hybrid_rmse})")

    out_dir.mkdir(parents=True, exist_ok=True)
    artifact = {
        "model_version": MODEL_VERSION,
        "selected_candidate": winner_name,
        "feature_columns": FEATURE_COLUMNS,
        "main": winner_bundle["main"],
        "q10": winner_bundle["q10"],
        "q90": winner_bundle["q90"],
    }
    model_path = out_dir / "model.joblib"
    joblib.dump(artifact, model_path, compress=3)

    report = {
        "model_version": MODEL_VERSION,
        "selected_candidate": winner_name,
        "feature_count": len(FEATURE_COLUMNS),
        "train_samples": {
            "real_only": int(len(train_real)),
            "hybrid_real_plus_sim": int(len(train_all)),
        },
        "train_seconds": {
            "real_only": real_bundle["train_seconds"],
            "hybrid_real_plus_sim": hybrid_bundle["train_seconds"],
        },
        "model_size_mb": round(model_path.stat().st_size / 1e6, 2),
        "evaluation": comparison,
    }
    (out_dir / "metrics.json").write_text(json.dumps(report, indent=2) + "\n")
    print(f"Saved model to {model_path} ({report['model_size_mb']} MB)")
    return report


def main() -> None:
    report = run_training()
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
