"""Voltik prediction service (DVT-81): the 30-minute glucose forecast.

Stateless. It receives only numbers and relative times (no identifier of any
person) from the Go API over the private Docker network, and answers the
forecast with its 80% prediction interval [q10, q90].
"""
from __future__ import annotations

import os
from pathlib import Path
from typing import Annotated

import joblib
import pandas as pd
import sklearn
from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel, ConfigDict, Field

from training.evaluate import clamp_and_order_predictions
from training.features import (
    CGM_STEPS,
    FEATURE_COLUMNS,
    MAX_GLUCOSE_MG_DL,
    MIN_GLUCOSE_MG_DL,
    build_feature_row,
)

DEFAULT_MODEL = Path(__file__).resolve().parents[1] / "artifacts" / "model.joblib"
MODEL_PATH = Path(os.environ.get("VOLTIK_MODEL_PATH", DEFAULT_MODEL))


def load_model(path: Path) -> dict:
    """Load the artifact and refuse one this code cannot serve correctly."""
    bundle = joblib.load(path)
    if bundle.get("feature_columns") != FEATURE_COLUMNS:
        raise RuntimeError("model.joblib was trained with other features: retrain it")
    if bundle.get("sklearn_version") != sklearn.__version__:
        raise RuntimeError(
            f"model.joblib was trained with scikit-learn {bundle.get('sklearn_version')}, "
            f"this image has {sklearn.__version__}: retrain it or pin the same version"
        )
    return bundle


MODEL = load_model(MODEL_PATH)


class Strict(BaseModel):
    # Unknown fields (an id, a name) are refused, and so are NaN and infinities.
    model_config = ConfigDict(extra="forbid", allow_inf_nan=False)


class CarbEvent(Strict):
    minutes_ago: float = Field(ge=0, le=240)
    grams: float = Field(gt=0, le=300)


class InsulinEvent(Strict):
    """A rapid-acting dose."""

    minutes_ago: float = Field(ge=0, le=480)
    units: float = Field(gt=0, le=50)


Glucose = Annotated[float, Field(ge=MIN_GLUCOSE_MG_DL, le=MAX_GLUCOSE_MG_DL)]


class PredictRequest(Strict):
    cgm_60m: list[Glucose] = Field(min_length=CGM_STEPS, max_length=CGM_STEPS)
    carbs_events: list[CarbEvent] = Field(default_factory=list, max_length=64)
    insulin_events: list[InsulinEvent] = Field(default_factory=list, max_length=64)
    minute_of_day: int = Field(ge=0, le=1439)


class PredictResponse(BaseModel):
    predicted_mg_dl: int
    ci_low_mg_dl: int
    ci_high_mg_dl: int
    model_version: str


app = FastAPI(title="Voltik prediction service", docs_url=None, redoc_url=None, openapi_url=None)


@app.exception_handler(RequestValidationError)
async def invalid_request(_: Request, exc: RequestValidationError) -> JSONResponse:
    # Without the inputs: a NaN cannot be written as JSON (it gave a 500), and nothing
    # the caller sent is echoed back.
    errors = [{"loc": list(e["loc"]), "msg": e["msg"]} for e in exc.errors()]
    return JSONResponse(status_code=422, content={"detail": errors})


@app.get("/health")
def health() -> dict:
    return {"status": "ok", "model_version": MODEL["model_version"]}


@app.post("/predict")
def predict(req: PredictRequest) -> PredictResponse:
    row = build_feature_row(
        req.cgm_60m,
        [(e.minutes_ago, e.grams) for e in req.carbs_events],
        [(e.minutes_ago, e.units) for e in req.insulin_events],
        req.minute_of_day,
    )
    X = pd.DataFrame([row], columns=FEATURE_COLUMNS)
    pred, low, high = clamp_and_order_predictions(
        MODEL["main"].predict(X), MODEL["q10"].predict(X), MODEL["q90"].predict(X)
    )
    return PredictResponse(
        predicted_mg_dl=int(pred[0]),
        ci_low_mg_dl=int(low[0]),
        ci_high_mg_dl=int(high[0]),
        model_version=MODEL["model_version"],
    )
