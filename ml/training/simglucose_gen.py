"""Synthetic cohort generator using simglucose (UVA/Padova T1D simulator, DVT-81).

Uses seeds 8101-8130 (completely separate from DVT-79's staging simulator seeds
7901-7904) and a European/Portuguese meal schedule with realistic bolus noise so
hypoglycaemic episodes occur naturally.
"""
from __future__ import annotations

import os
import tempfile
import warnings
from concurrent.futures import ProcessPoolExecutor, as_completed
from datetime import datetime, timedelta
from pathlib import Path
import multiprocessing as mp

os.environ.setdefault("MPLCONFIGDIR", str(Path(tempfile.gettempdir()) / "voltik-mpl"))

import setuptools  # noqa: F401,E402  # Provides distutils shim for gym==0.9.4 on Python 3.12

import numpy as np  # noqa: E402
import pandas as pd  # noqa: E402

with warnings.catch_warnings():
    warnings.simplefilter("ignore")
    from simglucose.actuator.pump import InsulinPump  # noqa: E402
    from simglucose.controller.basal_bolus_ctrller import BBController  # noqa: E402
    from simglucose.patient.t1dpatient import T1DPatient  # noqa: E402
    from simglucose.sensor.cgm import CGMSensor  # noqa: E402
    from simglucose.simulation.env import T1DSimEnv  # noqa: E402
    from simglucose.simulation.scenario import Action, Scenario  # noqa: E402
    from simglucose.simulation.sim_engine import SimObj  # noqa: E402

# All 30 UVA/Padova virtual subjects (10 adults, 10 adolescents, 10 children).
VIRTUAL_PATIENTS: list[str] = (
    [f"adult#{i:03d}" for i in range(1, 11)]
    + [f"adolescent#{i:03d}" for i in range(1, 11)]
    + [f"child#{i:03d}" for i in range(1, 11)]
)

# Hold-out test subjects (never seen during training; includes the 4 profiles
# used by DVT-79's staging simulator, simulated here with distinct seeds).
TEST_PATIENTS: set[str] = {
    "adult#001",
    "adult#005",
    "adolescent#003",
    "adolescent#007",
    "child#002",
    "child#008",
}

SEED_BASE = 8100
SIM_START = datetime(2026, 2, 2, 0, 0, 0)
SIM_STEP_MINUTES = 3.0  # Dexcom sensor step inside simglucose
GRID_FREQ = "5min"


class EuropeanMealScenario(Scenario):
    """Daily meal schedule reflecting European/Portuguese eating hours."""

    def __init__(self, start_time: datetime, seed: int) -> None:
        super().__init__(start_time=start_time)
        self.seed = seed
        self._rng = np.random.default_rng(seed)
        self._meals: dict[int, float] = {}
        self._current_day: int = -1

    def _plan_day(self, day_offset: int) -> None:
        # (mean_hour, std_min, mean_carbs_g, std_carbs_g, probability)
        template = [
            (8.0, 25, 45.0, 12.0, 0.95),    # Breakfast
            (10.5, 20, 20.0, 8.0, 0.40),    # Mid-morning snack
            (13.0, 30, 70.0, 20.0, 0.98),   # Lunch (main midday meal)
            (17.0, 25, 25.0, 10.0, 0.65),   # Afternoon snack (lanche)
            (20.5, 30, 60.0, 18.0, 0.98),   # Dinner
            (22.5, 20, 15.0, 6.0, 0.25),    # Late snack
        ]
        self._meals = {}
        for mean_h, std_m, mean_g, std_g, prob in template:
            if self._rng.random() > prob:
                continue
            minute = int(round(mean_h * 60 + self._rng.normal(0.0, std_m)))
            minute = max(0, min(23 * 60 + 55, minute))
            # Snap to 3-min simulation ticks so meals are never skipped between steps
            minute = minute - (minute % int(SIM_STEP_MINUTES))
            carbs = float(np.clip(self._rng.normal(mean_g, std_g), 10.0, 130.0))
            self._meals[minute] = self._meals.get(minute, 0.0) + round(carbs, 1)
        self._current_day = day_offset

    def get_action(self, t: datetime) -> Action:
        day_offset = (t - self.start_time).days
        if day_offset != self._current_day:
            self._plan_day(day_offset)
        minute_of_day = t.hour * 60 + t.minute
        carbs = self._meals.get(minute_of_day, 0.0)
        return Action(meal=carbs)

    def reset(self) -> None:
        self._rng = np.random.default_rng(self.seed)
        self._meals = {}
        self._current_day = -1


class RealisticBBController(BBController):
    """Basal-bolus controller with realistic carb-estimation jitter (+/- 20%)."""

    def __init__(self, seed: int) -> None:
        super().__init__()
        self._seed = seed
        self._rng = np.random.default_rng(seed + 10_000)

    def policy(self, observation, reward, done, **info):
        action = super().policy(observation, reward, done, **info)
        meal = info.get("meal", 0.0)
        if meal > 0 and action.bolus > 0:
            factor = float(np.clip(self._rng.normal(1.0, 0.20), 0.65, 1.45))
            return type(action)(basal=action.basal, bolus=action.bolus * factor)
        return action

    def reset(self) -> None:
        super().reset()
        self._rng = np.random.default_rng(self._seed + 10_000)


def simulate_patient(patient_name: str, seed: int, days: int, workdir: Path) -> pd.DataFrame:
    """Simulate one virtual patient and return a 5-minute aligned DataFrame."""
    with warnings.catch_warnings():
        warnings.simplefilter("ignore")
        patient = T1DPatient.withName(patient_name)
        sensor = CGMSensor.withName("Dexcom", seed=seed)
        pump = InsulinPump.withName("Insulet")
        scenario = EuropeanMealScenario(start_time=SIM_START, seed=seed)
        controller = RealisticBBController(seed=seed)
        sim = SimObj(
            T1DSimEnv(patient, sensor, pump, scenario),
            controller,
            timedelta(days=days),
            animate=False,
            path=str(workdir),
        )
        sim.simulate()
        res = sim.results()

    # In simglucose, CHO (g/min) and insulin (U/min) are rates over SIM_STEP_MINUTES.
    basal_rate = float(res["insulin"].median())
    bolus_u = ((res["insulin"] - basal_rate).clip(lower=0.0)) * SIM_STEP_MINUTES
    carbs_g = res["CHO"].clip(lower=0.0) * SIM_STEP_MINUTES

    raw_df = pd.DataFrame(
        {
            "cgm_mg_dl": res["CGM"].clip(lower=40.0, upper=400.0),
            "carbs_g": carbs_g,
            "insulin_u": bolus_u,
        },
        index=pd.to_datetime(res.index),
    )

    # Slots (t-5, t] labelled t, like the real cohorts: a row never holds later data.
    slots = raw_df.resample(GRID_FREQ, closed="right", label="right")
    cgm_5m = slots["cgm_mg_dl"].mean()
    carbs_5m = slots["carbs_g"].sum()
    insulin_5m = slots["insulin_u"].sum()

    split = "test" if patient_name in TEST_PATIENTS else "train"
    return pd.DataFrame(
        {
            "dataset": "simglucose",
            "region": "sim_eu_pattern",
            "patient_id": f"sim_{patient_name.replace('#', '_')}",
            "split": split,
            "timestamp": cgm_5m.index,
            "cgm_mg_dl": cgm_5m.round(1).values,
            "cgm_observed": cgm_5m.notna().values,
            "carbs_g": carbs_5m.round(2).values,
            "insulin_u": insulin_5m.round(3).values,
        }
    )


def _simulate_task(args: tuple[str, int, int, str]) -> pd.DataFrame:
    patient_name, seed, days, workdir = args
    return simulate_patient(patient_name, seed=seed, days=days, workdir=Path(workdir))


def generate_simglucose_cohort(days: int = 30) -> pd.DataFrame:
    """Generate the full 30-patient UVA/Padova synthetic dataset in parallel."""
    workdir = Path(tempfile.gettempdir()) / "voltik-simglucose-cache"
    workdir.mkdir(parents=True, exist_ok=True)
    tasks = [
        (patient_name, SEED_BASE + idx, days, str(workdir))
        for idx, patient_name in enumerate(VIRTUAL_PATIENTS, start=1)
    ]
    frames: list[pd.DataFrame] = []
    ctx = mp.get_context("spawn")
    with ProcessPoolExecutor(max_workers=min(8, os.cpu_count() or 4), mp_context=ctx) as pool:
        futures = {pool.submit(_simulate_task, t): t[0] for t in tasks}
        for i, fut in enumerate(as_completed(futures), start=1):
            frames.append(fut.result())
            print(f"  [{i}/{len(tasks)}] simulated {futures[fut]}", flush=True)
    return pd.concat(frames, ignore_index=True)
