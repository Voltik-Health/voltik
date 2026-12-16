"""Loaders and harmonizers for real-world clinical T1D CGM datasets (DVT-81).

Supported real-world cohorts in ml/data/raw/:
  - HUPA-UCM (Madrid, Spain - EU, CC BY 4.0): 25 T1D patients, mg/dL, 5-min grid
  - Bris-T1D Open (Bristol, UK - Europe, CC BY 4.0): 20 T1D patients, mmol/L -> mg/dL
  - T1D-UOM (Manchester, UK - Europe, CC BY 4.0): 17 T1D patients, mmol/L -> mg/dL
  - AZT1D (Arizona, USA, CC BY 4.0): 25 T1D patients, mg/dL
  - D1NAMO (Switzerland - Europe, CC BY-SA 4.0): 9 T1D patients, mmol/L -> mg/dL
    (Kept strictly in split='external_eu_test' and never used for training.)
"""
from __future__ import annotations

import io
import re
import zipfile
from pathlib import Path

import numpy as np
import pandas as pd

MMOL_TO_MG_DL = 18.0182
MIN_CGM_MG_DL = 20.0
MAX_CGM_MG_DL = 550.0
GRID_FREQ = "5min"
# Fill at most 2 missed 5-min steps (<= 15 min total gap); keep longer sensor gaps as NaN.
MAX_INTERP_STEPS = 2


def _interpolate_short_gaps(series: pd.Series, max_gap_steps: int) -> pd.Series:
    """Interpolate only NaN runs of length <= max_gap_steps; leave longer gaps as NaN."""
    is_na = series.isna()
    run_id = is_na.ne(is_na.shift()).cumsum()
    run_lengths = is_na.groupby(run_id).transform("sum")
    interpolated = series.interpolate(method="linear", limit_area="inside")
    return series.where(~(is_na & (run_lengths <= max_gap_steps)), interpolated)


def align_patient_series(
    df_cgm: pd.DataFrame,
    df_carbs: pd.DataFrame | None,
    df_insulin: pd.DataFrame | None,
    dataset: str,
    region: str,
    patient_id: str,
    split: str,
) -> pd.DataFrame:
    """Align irregular real-world CGM, carbs, and bolus logs onto a 5-min grid."""
    if df_cgm.empty:
        return pd.DataFrame()

    cgm = df_cgm.dropna(subset=["timestamp", "cgm_mg_dl"]).copy()
    cgm = cgm[(cgm["cgm_mg_dl"] >= MIN_CGM_MG_DL) & (cgm["cgm_mg_dl"] <= MAX_CGM_MG_DL)]
    if len(cgm) < 24:
        return pd.DataFrame()

    cgm["timestamp"] = pd.to_datetime(cgm["timestamp"]).dt.floor(GRID_FREQ)
    cgm_grid = cgm.groupby("timestamp")["cgm_mg_dl"].mean().sort_index()
    full_index = pd.date_range(cgm_grid.index.min(), cgm_grid.index.max(), freq=GRID_FREQ)
    cgm_series = _interpolate_short_gaps(cgm_grid.reindex(full_index), MAX_INTERP_STEPS)

    carbs_series = pd.Series(0.0, index=full_index)
    if df_carbs is not None and not df_carbs.empty:
        c = df_carbs.dropna(subset=["timestamp", "carbs_g"]).copy()
        c = c[c["carbs_g"] > 0]
        if not c.empty:
            c["timestamp"] = pd.to_datetime(c["timestamp"]).dt.floor(GRID_FREQ)
            carbs_series = c.groupby("timestamp")["carbs_g"].sum().reindex(
                full_index, fill_value=0.0
            )

    insulin_series = pd.Series(0.0, index=full_index)
    if df_insulin is not None and not df_insulin.empty:
        ins = df_insulin.dropna(subset=["timestamp", "insulin_u"]).copy()
        ins = ins[ins["insulin_u"] > 0]
        if not ins.empty:
            ins["timestamp"] = pd.to_datetime(ins["timestamp"]).dt.floor(GRID_FREQ)
            insulin_series = (
                ins.groupby("timestamp")["insulin_u"].sum().reindex(full_index, fill_value=0.0)
            )

    return pd.DataFrame(
        {
            "dataset": dataset,
            "region": region,
            "patient_id": patient_id,
            "split": split,
            "timestamp": full_index,
            "cgm_mg_dl": cgm_series.round(1).values,
            "carbs_g": carbs_series.round(2).values,
            "insulin_u": insulin_series.round(3).values,
        }
    )


def _patient_split(index: int) -> str:
    """Deterministic 80/20 split by whole patient (every 5th patient -> test)."""
    return "test" if index % 5 == 0 else "train"


def load_hupa_ucm(zip_path: Path) -> pd.DataFrame:
    """Load HUPA-UCM (Madrid, Spain - 25 T1D patients, already 5-min & mg/dL)."""
    frames = []
    with zipfile.ZipFile(zip_path) as z:
        files = sorted(n for n in z.namelist() if "Preprocessed/" in n and n.endswith(".csv"))
        for idx, name in enumerate(files, start=1):
            df = pd.read_csv(z.open(name), sep=";")
            pid = f"hupa_{Path(name).stem}"
            df_cgm = pd.DataFrame({"timestamp": df["time"], "cgm_mg_dl": df["glucose"]})
            df_carbs = pd.DataFrame({"timestamp": df["time"], "carbs_g": df["carb_input"]})
            df_ins = pd.DataFrame(
                {"timestamp": df["time"], "insulin_u": df["bolus_volume_delivered"]}
            )
            aligned = align_patient_series(
                df_cgm, df_carbs, df_ins, "hupa_ucm", "eu_es", pid, _patient_split(idx)
            )
            if not aligned.empty:
                frames.append(aligned)
    return pd.concat(frames, ignore_index=True) if frames else pd.DataFrame()


def load_bris_t1d(zip_path: Path) -> pd.DataFrame:
    """Load Bris-T1D Open (Bristol, UK - 20 T1D patients, mmol/L -> mg/dL)."""
    frames = []
    with zipfile.ZipFile(zip_path) as z:
        files = sorted(n for n in z.namelist() if "processed_state/" in n and n.endswith(".csv"))
        for idx, name in enumerate(files, start=1):
            df = pd.read_csv(z.open(name), low_memory=False)
            pid = f"bris_{Path(name).stem}"
            df_cgm = pd.DataFrame(
                {
                    "timestamp": df["timestamp"],
                    "cgm_mg_dl": pd.to_numeric(df["bg"], errors="coerce") * MMOL_TO_MG_DL,
                }
            )
            df_carbs = pd.DataFrame(
                {
                    "timestamp": df["timestamp"],
                    "carbs_g": pd.to_numeric(df["carbs"], errors="coerce"),
                }
            )
            ins_vals = pd.to_numeric(df["insulin"], errors="coerce")
            # Separate bolus doses (>= 0.25 U) from 5-min pump micro-basal ticks
            df_ins = pd.DataFrame(
                {
                    "timestamp": df["timestamp"],
                    "insulin_u": np.where(ins_vals >= 0.25, ins_vals, 0.0),
                }
            )
            aligned = align_patient_series(
                df_cgm, df_carbs, df_ins, "bris_t1d", "eu_uk", pid, _patient_split(idx)
            )
            if not aligned.empty:
                frames.append(aligned)
    return pd.concat(frames, ignore_index=True) if frames else pd.DataFrame()


def load_t1d_uom(zip_path: Path) -> pd.DataFrame:
    """Load T1D-UOM (Manchester, UK - 17 T1D patients, mmol/L -> mg/dL)."""
    frames = []
    with zipfile.ZipFile(zip_path) as z:
        glucose_files = sorted(
            n for n in z.namelist() if "/Glucose Data/" in n and n.endswith(".csv")
        )
        nutrition_by_id = {
            re.search(r"(\d+)\.csv$", n).group(1): n
            for n in z.namelist()
            if "/Nutrition Data/" in n and n.endswith(".csv") and re.search(r"(\d+)\.csv$", n)
        }
        bolus_by_id = {
            re.search(r"(\d+)\.csv$", n).group(1): n
            for n in z.namelist()
            if "/Bolus Data/" in n and n.endswith(".csv") and re.search(r"(\d+)\.csv$", n)
        }
        for idx, g_file in enumerate(glucose_files, start=1):
            match = re.search(r"(\d+)\.csv$", g_file)
            if not match:
                continue
            subj_num = match.group(1)
            gdf = pd.read_csv(z.open(g_file))
            df_cgm = pd.DataFrame(
                {
                    "timestamp": pd.to_datetime(gdf["bg_ts"], dayfirst=True, errors="coerce"),
                    "cgm_mg_dl": pd.to_numeric(gdf["value"], errors="coerce") * MMOL_TO_MG_DL,
                }
            )
            df_carbs = None
            if subj_num in nutrition_by_id:
                ndf = pd.read_csv(z.open(nutrition_by_id[subj_num]))
                ndf.columns = [c.lstrip("\ufeff").strip() for c in ndf.columns]
                df_carbs = pd.DataFrame(
                    {
                        "timestamp": pd.to_datetime(ndf["meal_ts"], dayfirst=True, errors="coerce"),
                        "carbs_g": pd.to_numeric(ndf["carbs_g"], errors="coerce"),
                    }
                )
            df_ins = None
            if subj_num in bolus_by_id:
                bdf = pd.read_csv(z.open(bolus_by_id[subj_num]))
                bdf.columns = [c.lstrip("\ufeff").strip() for c in bdf.columns]
                df_ins = pd.DataFrame(
                    {
                        "timestamp": pd.to_datetime(
                            bdf["bolus_ts"], dayfirst=True, errors="coerce"
                        ),
                        "insulin_u": pd.to_numeric(bdf["bolus_dose"], errors="coerce"),
                    }
                )
            aligned = align_patient_series(
                df_cgm,
                df_carbs,
                df_ins,
                "t1d_uom",
                "eu_uk",
                f"uom_{subj_num}",
                _patient_split(idx),
            )
            if not aligned.empty:
                frames.append(aligned)
    return pd.concat(frames, ignore_index=True) if frames else pd.DataFrame()


def load_azt1d(zip_path: Path) -> pd.DataFrame:
    """Load AZT1D (Arizona, USA - 25 T1D patients, mg/dL)."""
    frames = []
    with zipfile.ZipFile(zip_path) as outer:
        inner_zips = [n for n in outer.namelist() if n.endswith(".zip")]
        if not inner_zips:
            return pd.DataFrame()
        with outer.open(inner_zips[0]) as izf:
            with zipfile.ZipFile(io.BytesIO(izf.read())) as z:
                subj_files = sorted(
                    n
                    for n in z.namelist()
                    if re.search(r"CGM Records/Subject \d+/Subject \d+\.csv$", n)
                )
                for idx, name in enumerate(subj_files, start=1):
                    df = pd.read_csv(z.open(name), low_memory=False)
                    subj_num = re.search(r"Subject (\d+)\.csv$", name).group(1)
                    cgm_col = "CGM" if "CGM" in df.columns else "Readings (CGM / BGM)"
                    df_cgm = pd.DataFrame(
                        {
                            "timestamp": df["EventDateTime"],
                            "cgm_mg_dl": pd.to_numeric(df[cgm_col], errors="coerce"),
                        }
                    )
                    df_carbs = pd.DataFrame(
                        {
                            "timestamp": df["EventDateTime"],
                            "carbs_g": pd.to_numeric(df["CarbSize"], errors="coerce"),
                        }
                    )
                    df_ins = pd.DataFrame(
                        {
                            "timestamp": df["EventDateTime"],
                            "insulin_u": pd.to_numeric(
                                df["TotalBolusInsulinDelivered"], errors="coerce"
                            ),
                        }
                    )
                    aligned = align_patient_series(
                        df_cgm,
                        df_carbs,
                        df_ins,
                        "azt1d",
                        "us",
                        f"azt1d_{int(subj_num):02d}",
                        _patient_split(idx),
                    )
                    if not aligned.empty:
                        frames.append(aligned)
    return pd.concat(frames, ignore_index=True) if frames else pd.DataFrame()


def load_d1namo_eval(zip_path: Path) -> pd.DataFrame:
    """Load D1NAMO (Switzerland - 9 T1D patients, mmol/L -> mg/dL, eval-only).

    Never placed in 'train' due to CC BY-SA 4.0 share-alike terms and absence
    of numeric carbohydrate grams in the raw CSVs.
    """
    frames = []
    with zipfile.ZipFile(zip_path) as z:
        glucose_files = sorted(
            n for n in z.namelist() if n.endswith("/glucose.csv") and not n.startswith("__MACOSX")
        )
        for g_file in glucose_files:
            subj = g_file.split("/")[-2]
            gdf = pd.read_csv(z.open(g_file))
            gdf = gdf[gdf["type"].astype(str).str.lower() == "cgm"].copy()
            ts = pd.to_datetime(
                gdf["date"].astype(str) + " " + gdf["time"].astype(str), errors="coerce"
            )
            df_cgm = pd.DataFrame(
                {
                    "timestamp": ts,
                    "cgm_mg_dl": pd.to_numeric(gdf["glucose"], errors="coerce") * MMOL_TO_MG_DL,
                }
            )
            ins_file = g_file.replace("glucose.csv", "insulin.csv")
            df_ins = None
            if ins_file in z.namelist():
                idf = pd.read_csv(z.open(ins_file))
                its = pd.to_datetime(
                    idf["date"].astype(str) + " " + idf["time"].astype(str), errors="coerce"
                )
                df_ins = pd.DataFrame(
                    {
                        "timestamp": its,
                        "insulin_u": pd.to_numeric(idf["fast_insulin"], errors="coerce"),
                    }
                )
            aligned = align_patient_series(
                df_cgm,
                None,
                df_ins,
                "d1namo",
                "eu_ch",
                f"d1namo_{subj}",
                "external_eu_test",
            )
            if not aligned.empty:
                frames.append(aligned)
    return pd.concat(frames, ignore_index=True) if frames else pd.DataFrame()
