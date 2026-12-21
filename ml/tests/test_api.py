"""The prediction service: what it accepts, what it refuses, and that the model behaves."""
import math

from fastapi.testclient import TestClient

from app.main import MODEL, app

client = TestClient(app)


def payload(cgm=None, carbs=(), insulin=(), minute=840) -> dict:
    return {
        "cgm_60m": cgm or [132.0, 129, 126, 122, 119, 115, 111, 108, 104, 101, 97, 94],
        "carbs_events": [{"minutes_ago": m, "grams": g} for m, g in carbs],
        "insulin_events": [{"minutes_ago": m, "units": u} for m, u in insulin],
        "minute_of_day": minute,
    }


def forecast(**kw) -> int:
    resp = client.post("/predict", json=payload(**kw))
    assert resp.status_code == 200, resp.text
    return resp.json()["predicted_mg_dl"]


def test_health_reports_the_model():
    body = client.get("/health").json()
    assert body == {"status": "ok", "model_version": MODEL["model_version"]}


def test_predict_returns_an_ordered_forecast_in_bounds():
    body = client.post("/predict", json=payload(carbs=[(45, 30)], insulin=[(35, 2.5)])).json()
    assert set(body) == {"predicted_mg_dl", "ci_low_mg_dl", "ci_high_mg_dl", "model_version"}
    assert 20 <= body["ci_low_mg_dl"] <= body["predicted_mg_dl"] <= body["ci_high_mg_dl"] <= 550


def test_refuses_identifiers_and_impossible_values():
    with_id = payload()
    with_id["patient_id"] = "123e4567-e89b-12d3-a456-426614174000"
    bad = [
        with_id,
        payload(cgm=[110.0] * 11),
        payload(cgm=[110.0] * 11 + [600.0]),
        payload(carbs=[(10, 301)]),
        payload(insulin=[(10, -1)]),
        payload(minute=1440),
    ]
    for body in bad:
        assert client.post("/predict", json=body).status_code == 422
    nan = '{"cgm_60m": [NaN,1,1,1,1,1,1,1,1,1,1,1], "minute_of_day": 1}'
    response = client.post("/predict", content=nan, headers={"Content-Type": "application/json"})
    assert response.status_code == 422


def test_the_model_follows_the_trend_and_physiology():
    flat = [120.0] * 12
    falling = [150.0 - 4 * i for i in range(12)]   # 150 -> 106, -0.8 mg/dL/min
    rising = [90.0 + 4 * i for i in range(12)]
    assert abs(forecast(cgm=flat) - 120) < 15, "a flat trace stays about where it is"
    assert forecast(cgm=falling) < 106 < 134 < forecast(cgm=rising)
    # More insulin never raises the forecast, more carbohydrate never lowers it.
    doses = [forecast(cgm=flat, insulin=[(20, u)] if u else ()) for u in (0, 2, 5, 10, 20)]
    meals = [forecast(cgm=flat, carbs=[(15, g)] if g else ()) for g in (0, 15, 40, 80)]
    assert doses == sorted(doses, reverse=True)
    assert meals == sorted(meals)


def test_forecasts_are_not_a_constant():
    values = {forecast(cgm=[v] * 12) for v in (60.0, 100.0, 180.0, 300.0)}
    assert len(values) == 4 and not any(math.isnan(v) for v in values)
