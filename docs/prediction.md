# 30-minute glucose forecast (DVT-81)

> **Experimental.** Not a certified medical device. The forecast warns that a low may be
> coming; it must never be used to choose an insulin dose. The app labels it
> "Previsão experimental".

Model `voltik-hgb-v1.1.0` (`ml/artifacts/model.joblib`, 2.9 MB). Every number below comes
from `ml/artifacts/metrics.json`, written by `python -m training.train`.

The service answers the glucose 30 minutes after the newest sensor reading, with an 80%
interval (`ci_low_mg_dl` = 10th percentile, `ci_high_mg_dl` = 90th). It receives numbers
and relative times only, never an identifier. How it fits in the system:
[ADR 0010](adr/0010-glucose-forecast-service.md).

## 1. Data

Five public type 1 diabetes cohorts, and 30 virtual patients from the UVA/Padova simulator,
put on one 5-minute grid in mg/dL. Every split is **by patient**: nobody appears in two of
them.

| Cohort | Where | Licence | Train | Test | Valid 5-min points | Real sensor readings | Time < 70 |
|---|---|---|---:|---:|---:|---:|---:|
| HUPA-UCM | Madrid, Spain | CC BY 4.0 | 20 | 5 | 309,370 | 36% | 6.6% |
| BrisT1D-Open | Bristol, UK | CC BY 4.0 | 16 | 4 | 1,010,773 | 76% | 2.1% |
| T1D-UOM | Manchester, UK | CC BY 4.0 | 14 | 3 | 444,446 | 65% | 2.7% |
| AZT1D | Arizona, USA | CC BY 4.0 | 20 | 5 | 300,588 | 98% | 1.5% |
| D1NAMO | Switzerland | CC BY-SA 4.0 | 0 | 9 | 8,056 | 96% | 7.4% |
| simglucose (virtual) | — | MIT | 24 | 6 | 259,230 | 100% | 16.2% |

- **Real readings only.** Gaps of up to 15 minutes are interpolated to fill the grid, but
  a training row must start *and* end (30 minutes later) on a real sensor reading. HUPA-UCM
  ships a Libre (one reading every 15 minutes) already interpolated to 5 minutes; the
  loader finds the real readings and drops the made-up ones. Scoring on interpolated
  points had made HUPA-UCM look better than it is (RMSE 16.0 before, 18.4 now).
- **No future leaks.** Readings and events go to the 5-minute slot that ends at or after
  them, so a row never sees anything later than its own time. The API counts meals and
  doses the same way (`backend/internal/repository/predictions.go`).
- **Units.** HUPA-UCM logs carbs in 10 g portions (*raciones*); they are turned into grams.
  Meals over 300 g and doses over 50 U are typing errors and are dropped.
- **D1NAMO is never trained on** (its share-alike licence would apply to the model), only
  tested on. It has no carbs logged.
- **Simulator.** Seeds 8101–8130, apart from the staging demo traces (7901–7904), with a
  European meal pattern and ±20% carb-counting noise.

## 2. Model

**26 features** (`ml/training/features.py`, shared by training and the service):
the 12 readings of the last hour; changes over 5, 15, 30 and 55 minutes, the 15-minute
acceleration and the hour's standard deviation; grams of carbs in the last 30, 60 and
120 minutes and rapid insulin units in the last 60, 120 and 240 minutes; time of day
(sine and cosine).

**Three gradient-boosting models** (scikit-learn `HistGradientBoostingRegressor`): the
forecast (squared error) and the 10th and 90th percentiles. All three are **monotonic** in
the meals and doses: more carbs never lower the forecast and more insulin never raises
it. Without that constraint the model learned the opposite from the data, because
boluses come with meals.

**Choosing without looking at the test patients.** Every 5th training patient of each
dataset is held out for validation. Two candidates are fitted on the rest and compared
there:

| Candidate | Rows | Validation RMSE | MAE |
|---|---:|---:|---:|
| **real_only** (chosen) | 972,257 | **20.68** | 14.85 |
| hybrid_real_plus_sim | 1,136,113 | 20.77 | 14.91 |

The winner is then fitted again on all training and validation patients (1,203,638 rows)
and scored once on the test patients.

## 3. Accuracy on the test patients

RMSE and MAE in mg/dL. Clarke zone A is clinically accurate; zone D means a low or high
was missed (the forecast was in range); zone E would treat a low as a high or the reverse.
"Last value" assumes nothing changes; "linear trend" extends the last 30 minutes.

| Test patients | Patients | Method | RMSE | MAE | Zone A | Zone D | Zone E | 80% interval holds |
|---|---:|---|---:|---:|---:|---:|---:|---:|
| **All real** | 26 | last value | 26.78 | 18.94 | 79.7% | 1.07% | 0.03% | — |
| | | linear trend | 31.86 | 22.29 | 74.3% | 0.46% | 0.06% | — |
| | | **model** | **22.13** | **15.74** | **85.0%** | 1.58% | 0.00% | 79.5% |
| Europe (ES, UK, CH) | 21 | linear trend | 32.55 | 22.95 | 73.0% | 0.49% | 0.06% | — |
| | | **model** | **22.55** | **16.14** | **84.0%** | 1.73% | 0.00% | 79.1% |
| HUPA-UCM, Spain | 5 | linear trend | 25.24 | 17.00 | 79.5% | 0.57% | 0.01% | — |
| | | **model** | **18.43** | **12.87** | **86.1%** | 2.61% | 0.00% | 79.8% |
| BrisT1D, UK | 4 | linear trend | 34.73 | 24.65 | 71.6% | 0.51% | 0.08% | — |
| | | **model** | **23.87** | **17.15** | **83.3%** | 1.67% | 0.00% | 78.5% |
| T1D-UOM, UK | 3 | linear trend | 27.74 | 19.91 | 74.5% | 0.39% | 0.01% | — |
| | | **model** | **19.53** | **14.16** | **85.2%** | 1.42% | 0.00% | 80.4% |
| AZT1D, USA | 5 | linear trend | 28.39 | 19.18 | 80.9% | 0.30% | 0.10% | — |
| | | **model** | **20.03** | **13.89** | **89.5%** | 0.85% | 0.00% | 81.6% |
| D1NAMO, Switzerland (never trained on) | 9 | linear trend | 28.04 | 19.10 | 80.5% | 0.62% | 0.03% | — |
| | | **model** | **20.78** | **14.60** | **86.1%** | 4.07% | 0.00% | 79.8% |
| simglucose (virtual) | 6 | linear trend | 23.33 | 15.73 | 77.7% | 1.35% | 0.01% | — |
| | | **model** | **17.91** | **13.91** | **85.5%** | 4.30% | 0.00% | 72.8% |

The model's RMSE is 30% lower than the linear trend's and 17% lower than "last value"'s,
and it beats both on every cohort. Its interval holds about 80% of the time, as intended.
**Its weak point is lows:** the point forecast leans toward the middle of the range, so it misses more lows
than the simple methods (zone D) and predicts below 70 for only 17% of the readings that
end below 70 (linear trend: 77%). That is why the alert below uses the lower end of the
interval, not the forecast itself, and why the app shows the interval.

## 4. The predicted-low alert

The API raises `predicted_low` when glucose is **not low yet** (at or above `target_min`) and the lower end of the
interval is **below `target_min − 10 mg/dL`**; at most one every 30 minutes, and none
while a `critical_low` is pending (`backend/internal/domain/prediction.go`). The 10 mg/dL margin was chosen on the
validation patients: the margin that warns most often while giving at most 0.5 false
alarms per patient-day.

| Margin on validation | 4 | 6 | 8 | **10** | 12 | 14 |
|---|---:|---:|---:|---:|---:|---:|
| Lows warned before | 92.5% | 85.9% | 77.9% | **67.4%** | 38.1% | 18.0% |
| False alarms per day | 1.24 | 0.85 | 0.56 | **0.31** | 0.14 | 0.04 |

Scored as a patient lives it: a low is an episode of 15 minutes or more below 70 after at
least 15 minutes at or above it; it was warned if an alert came 5–60 minutes before; an
alert is false if glucose stays at or above 70 for the next 45 minutes. Compared with
alerting whenever the linear trend goes below 70:

| Test patients | Patient-days | Lows | Rule | Warned before | Median lead | False alarms / day |
|---|---:|---:|---|---:|---:|---:|
| **All real** | 1,452 | 802 | linear trend | 91.8% | 30 min | 2.61 |
| | | | **model** | 54.0% | 15 min | **0.36** |
| Europe (ES, UK, CH) | 1,253 | 750 | linear trend | 91.3% | 30 min | 2.74 |
| | | | **model** | 53.7% | 15 min | **0.39** |
| HUPA-UCM, Spain | 144 | 109 | linear trend | 84.4% | 30 min | 2.20 |
| | | | **model** | 25.7% | 15 min | **0.24** |
| BrisT1D, UK | 755 | 438 | linear trend | 93.8% | 30 min | 2.88 |
| | | | **model** | 65.3% | 12 min | **0.47** |
| T1D-UOM, UK | 327 | 174 | linear trend | 87.9% | 30 min | 2.73 |
| | | | **model** | 42.0% | 15 min | **0.28** |
| AZT1D, USA | 199 | 52 | linear trend | 98.1% | 25 min | 1.81 |
| | | | **model** | 57.7% | 10 min | **0.15** |
| D1NAMO, Switzerland | 27 | 29 | linear trend | 100% | 25 min | 1.94 |
| | | | **model** | 55.2% | 10 min | **0.15** |

**What this means.** The model warns about half of the lows, about 15 minutes ahead, with
one false alarm every three days. The linear trend warns about nine in ten, but with two
or three false alarms every day, which teaches people to ignore alerts. Neither replaces
the measured-value alerts (`critical_low` at the patient's limit), which still fire for
every real low. On HUPA-UCM (a Libre read every 15 minutes) the model warns least: it sees
a quarter as many real readings.

## 5. Limits and next steps

- Tested on 26 real people, 9 of them in D1NAMO. The cohorts are small and all adults;
  children were only simulated.
- Meals and doses are as logged; unlogged meals make the forecast too low.
- Only rapid-acting insulin is used; basal and mixed insulins are ignored.
- To warn about more lows: a model trained for the low itself (classification) rather
  than the value, or a margin per patient once the app has enough of their data.
- Retraining: see `ml/README.md`.

## Sources

- HUPA-UCM: Hidalgo et al., *Data in Brief* 55 (2024) 110559, doi:10.17632/3hbcscwz44.1
- BrisT1D-Open: James et al. (2025), doi:10.5523/bris.33z5jc8fa6tob21ptrugzqog08
- T1D-UOM: Alsuhaymi et al., *Scientific Data* (2025), doi:10.1038/s41597-025-05695-1
- AZT1D: Khamesian et al. (2025), doi:10.17632/gk9m674wcx.1
- D1NAMO: Dubosson et al., doi:10.5281/zenodo.5651217
- simglucose: Jinyu Xie, UVA/Padova T1D simulator (2009 version), github.com/jxx123/simglucose
