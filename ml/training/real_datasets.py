"""Loaders and harmonizers for real-world clinical T1D CGM datasets (DVT-81).

Supported real-world cohorts in ml/data/raw/:
  - HUPA-UCM (Madrid, Spain - EU, CC BY 4.0): 25 T1D patients, mg/dL, Libre 2 on a 5-min grid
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
# The API does the same when it builds the 60-minute window (backend/internal/prediction).
MAX_INTERP_STEPS = 2
# Single log entries above these are typing errors in the source data, not meals or boluses
# (AZT1D has 1430 g and 476 U entries); they are dropped. The API clamps to the same limits.
MAX_EVENT_CARBS_G = 300.0
MAX_EVENT_INSULIN_U = 50.0


def _interpolate_short_gaps(series: pd.Series, max_gap_steps: int) -> pd.Series:
    """Interpolate only NaN runs of length <= max_gap_steps; leave longer gaps as NaN."""
    is_na = series.isna()
    run_id = is_na.ne(is_na.shift()).cumsum()
    run_lengths = is_na.groupby(run_id).transform("sum")
    interpolated = series.interpolate(method="linear", limit_area="inside")
    return series.where(~(is_na & (run_lengths <= max_gap_steps)), interpolated)


def _grid_events(df: pd.DataFrame | None, column: str, upper: float, index) -> pd.Series:
    """Sum plausible events into the grid slot that ends at or after them."""
    if df is None or df.empty:
        return pd.Series(0.0, index=index)
    ev = df.dropna(subset=["timestamp", column])
    ev = ev[(ev[column] > 0) & (ev[column] <= upper)]
    slots = pd.to_datetime(ev["timestamp"]).dt.ceil(GRID_FREQ)
    return ev.groupby(slots)[column].sum().reindex(index, fill_value=0.0)


def align_patient_series(
    df_cgm: pd.DataFrame,
    df_carbs: pd.DataFrame | None,
    df_insulin: pd.DataFrame | None,
    dataset: str,
    region: str,
    patient_id: str,
    split: str,
) -> pd.DataFrame:
    """Align irregular real-world CGM, carbs, and bolus logs onto a 5-min grid.

    Every value is labelled with the end of its 5-minute slot (ceil), so the row at
    time t only holds what was known at t: a reading at 08:01 and a meal at 08:04
    both belong to 08:05. ``cgm_observed`` is False where the value was interpolated;
    such rows are never used as the forecast origin or the target.
    """
    if df_cgm.empty:
        return pd.DataFrame()

    cgm = df_cgm.dropna(subset=["timestamp", "cgm_mg_dl"]).copy()
    cgm = cgm[(cgm["cgm_mg_dl"] >= MIN_CGM_MG_DL) & (cgm["cgm_mg_dl"] <= MAX_CGM_MG_DL)]
    if len(cgm) < 24:
        return pd.DataFrame()

    cgm["timestamp"] = pd.to_datetime(cgm["timestamp"]).dt.ceil(GRID_FREQ)
    cgm_grid = cgm.groupby("timestamp")["cgm_mg_dl"].mean().sort_index()
    full_index = pd.date_range(cgm_grid.index.min(), cgm_grid.index.max(), freq=GRID_FREQ)
    observed = cgm_grid.reindex(full_index)
    cgm_series = _interpolate_short_gaps(observed, MAX_INTERP_STEPS)

    return pd.DataFrame(
        {
            "dataset": dataset,
            "region": region,
            "patient_id": patient_id,
            "split": split,
            "timestamp": full_index,
            "cgm_mg_dl": cgm_series.round(1).values,
            "cgm_observed": observed.notna().values,
            "carbs_g": _grid_events(df_carbs, "carbs_g", MAX_EVENT_CARBS_G, full_index)
            .round(2)
            .values,
            "insulin_u": _grid_events(df_insulin, "insulin_u", MAX_EVENT_INSULIN_U, full_index)
            .round(3)
            .values,
        }
    )


def _patient_split(index: int) -> str:
    """Deterministic 80/20 split by whole patient (every 5th patient -> test)."""
    return "test" if index % 5 == 0 else "train"


def _hupa_sensor_readings(time: pd.Series, glucose: pd.Series) -> pd.Series:
    """Keep only the real FreeStyle Libre readings of a HUPA-UCM patient.

    The preprocessed HUPA files are on a 5-minute grid, but most patients wore a
    Libre that reads every 15 minutes: two of every three values are straight lines
    drawn by the dataset authors. The real readings are the corners of those lines,
    and they all fall on one phase of the 15-minute cycle. Values of the other two
    phases are set to NaN; ``align_patient_series`` fills them again and marks them
    as not observed. Patients whose corners are spread over all phases are left as is.
    """
    t = pd.to_datetime(time)
    bend = (glucose.shift(-1) - 2 * glucose + glucose.shift(1)).abs() > 0.6
    phase = (t.dt.minute % 15) // 5
    share = bend.groupby(phase).mean()
    if share.max() < 0.5 or share.drop(share.idxmax()).max() > 0.1:
        return glucose
    return glucose.where(phase == share.idxmax())


def _hupa_carbs_grams(carbs: pd.Series) -> pd.Series:
    """Most HUPA patients log carbohydrate portions of 10 g ("raciones"), a few log grams.

    A patient whose logged amounts stay at 15 or below is counting portions.
    """
    logged = carbs[carbs > 0]
    if not logged.empty and logged.quantile(0.95) <= 15:
        return carbs * 10.0
    return carbs


def load_hupa_ucm(zip_path: Path) -> pd.DataFrame:
    """Load HUPA-UCM (Madrid, Spain - 25 T1D patients, mg/dL, FreeStyle Libre 2)."""
    frames = []
    with zipfile.ZipFile(zip_path) as z:
        files = sorted(n for n in z.namelist() if "Preprocessed/" in n and n.endswith(".csv"))
        for idx, name in enumerate(files, start=1):
            df = pd.read_csv(z.open(name), sep=";")
            pid = f"hupa_{Path(name).stem}"
            readings = _hupa_sensor_readings(df["time"], df["glucose"])
            df_cgm = pd.DataFrame({"timestamp": df["time"], "cgm_mg_dl": readings})
            df_carbs = pd.DataFrame(
                {"timestamp": df["time"], "carbs_g": _hupa_carbs_grams(df["carb_input"])}
            )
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
