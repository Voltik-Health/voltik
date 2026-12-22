"""Build the unified multi-cohort CGM dataset for Voltik DVT-81.

Usage:
    uv run python -m training.prepare_data
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path

import pandas as pd

from training.real_datasets import (
    load_azt1d,
    load_bris_t1d,
    load_d1namo_eval,
    load_hupa_ucm,
    load_t1d_uom,
)
from training.simglucose_gen import generate_simglucose_cohort

ML_DIR = Path(__file__).resolve().parents[1]
RAW_DIR = ML_DIR / "data" / "raw"
PROCESSED_DIR = ML_DIR / "data" / "processed"


def summarize_dataset(df: pd.DataFrame) -> dict:
    """Compute per-dataset and per-split summary statistics."""
    valid = df.dropna(subset=["cgm_mg_dl"])
    by_cohort = {}
    for (dataset, split), grp in df.groupby(["dataset", "split"], sort=True):
        v = grp.dropna(subset=["cgm_mg_dl"])
        key = f"{dataset}:{split}"
        by_cohort[key] = {
            "dataset": dataset,
            "region": str(grp["region"].iloc[0]),
            "split": split,
            "patients": int(grp["patient_id"].nunique()),
            "total_grid_rows": int(len(grp)),
            "valid_cgm_rows": int(len(v)),
            "sensor_readings_pct": round(float(grp["cgm_observed"].mean() * 100), 1),
            "hypo_lt_70_pct": round(float((v["cgm_mg_dl"] < 70).mean() * 100), 2)
            if len(v)
            else 0.0,
            "hyper_gt_180_pct": round(float((v["cgm_mg_dl"] > 180).mean() * 100), 2)
            if len(v)
            else 0.0,
            "carbs_events": int((grp["carbs_g"] > 0).sum()),
            "bolus_events": int((grp["insulin_u"] > 0).sum()),
        }
    return {
        "total_patients": int(df["patient_id"].nunique()),
        "total_grid_rows": int(len(df)),
        "total_valid_cgm_rows": int(len(valid)),
        "cohorts": by_cohort,
    }


def build_unified_dataset(
    raw_dir: Path = RAW_DIR,
    out_dir: Path = PROCESSED_DIR,
    include_simglucose: bool = True,
    sim_days: int = 30,
) -> dict:
    """Load real datasets + optional simglucose cohort and write harmonized output."""
    frames: list[pd.DataFrame] = []
    loaders = [
        ("hupa_ucm.zip", load_hupa_ucm),
        ("bris_t1d_open.zip", load_bris_t1d),
        ("t1d_uom.zip", load_t1d_uom),
        ("azt1d.zip", load_azt1d),
        ("d1namo_diabetes.zip", load_d1namo_eval),
    ]
    for filename, loader in loaders:
        path = raw_dir / filename
        if path.exists():
            print(f"Loading {filename}...")
            df = loader(path)
            if not df.empty:
                frames.append(df)
                print(
                    f"  -> {df['patient_id'].nunique()} patients, "
                    f"{df['cgm_mg_dl'].notna().sum():,} valid CGM points"
                )
        else:
            print(f"Skipping missing {filename}")

    if include_simglucose:
        print(f"Generating simglucose cohort (30 patients x {sim_days} days, seeds 8101-8130)...")
        sim_df = generate_simglucose_cohort(days=sim_days)
        frames.append(sim_df)
        print(
            f"  -> {sim_df['patient_id'].nunique()} virtual patients, "
            f"{sim_df['cgm_mg_dl'].notna().sum():,} valid CGM points"
        )

    if not frames:
        raise RuntimeError("No datasets were loaded or generated.")

    unified = pd.concat(frames, ignore_index=True)

    # Guarantee zero patient leakage across splits
    split_counts = unified.groupby("patient_id")["split"].nunique()
    leaked = split_counts[split_counts > 1]
    if not leaked.empty:
        raise AssertionError(f"Patient leakage detected: {list(leaked.index)}")

    out_dir.mkdir(parents=True, exist_ok=True)
    out_csv = out_dir / "cgm_harmonized.csv.gz"
    unified.to_csv(out_csv, index=False, compression="gzip")

    summary = summarize_dataset(unified)
    (out_dir / "summary.json").write_text(json.dumps(summary, indent=2) + "\n")
    print(f"Saved unified dataset to {out_csv} ({out_csv.stat().st_size / 1e6:.1f} MB)")
    return summary


def main() -> None:
    parser = argparse.ArgumentParser(description="Prepare unified CGM dataset for DVT-81.")
    parser.add_argument("--skip-simglucose", action="store_true", help="Only process real data.")
    parser.add_argument("--sim-days", type=int, default=30, help="Days per simglucose patient.")
    args = parser.parse_args()
    summary = build_unified_dataset(
        include_simglucose=not args.skip_simglucose,
        sim_days=args.sim_days,
    )
    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    main()
