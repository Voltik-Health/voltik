"""Smoke tests verifying the Python 3.12 + simglucose + scikit-learn environment."""
import sys
import warnings

from sklearn.ensemble import HistGradientBoostingRegressor


def test_python_version_is_3_12():
    assert sys.version_info[:2] == (3, 12)


def test_sklearn_quantile_regressor_supported():
    model = HistGradientBoostingRegressor(loss="quantile", quantile=0.1)
    assert model.quantile == 0.1


def test_simglucose_imports_cleanly():
    with warnings.catch_warnings():
        warnings.simplefilter("ignore")
        from simglucose.patient.t1dpatient import T1DPatient
        from simglucose.simulation.scenario_gen import RandomScenario  # noqa: F401

    patient = T1DPatient.withName("adult#001")
    assert patient.name == "adult#001"
