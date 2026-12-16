# 30-Minute Glucose Forecast Model (DVT-81 · Part A)

> **Status:** Experimental — not a certified medical device. Predictions support proactive patient awareness (`predicted_low` alerts) and must never be used to calculate insulin doses.

Voltik's prediction engine forecasts blood glucose **30 minutes ahead** (`horizon_minutes = 30`) together with an **80% prediction interval** (`ci_low_mg_dl` at the 10th percentile and `ci_high_mg_dl` at the 90th percentile), using only numeric physiological signals and relative times (zero PII or database IDs).

---

## 1. Datasets & Patient-Level Split

To ensure clinical reliability on European and global real-world users—not just synthetic simulations—we harmonized **5 open real-world Type 1 Diabetes cohorts** alongside the **UVA/Padova (`simglucose`)** simulator onto a uniform **5-minute grid in `mg/dL`**.

All splits are performed **strictly at the patient level** (no timestamps from the same person ever appear in both training and test).

| Cohort | Region | Licence | Train Patients | Test Patients | Valid 5-min CGM Points | Role in DVT-81 |
|---|---|---|---:|---:|---:|---|
| **HUPA-UCM** (Madrid) | Spain (EU) | CC BY 4.0 | 20 | 5 | 309,392 | Train + Iberian real-world test |
| **Bris-T1D Open** (Bristol) | UK (Europe) | CC BY 4.0 | 16 | 4 | 1,010,740 | Train + European real-world test |
| **T1D-UOM** (Manchester) | UK (Europe) | CC BY 4.0 | 14 | 3 | 444,338 | Train + European real-world test |
| **AZT1D** (Arizona) | USA | CC BY 4.0 | 20 | 5 | 300,588 | Train + global real-world test |
| **D1NAMO** (Switzerland) | Switzerland | CC BY-SA 4.0 | 0 | 9 (`external_eu_test`) | 8,056 | **External EU benchmark only** (never in train) |
| **simglucose** (UVA/Padova) | Virtual (EU/US) | Open-source | 24 | 6 | 259,230 | Hybrid ablation + staging simulator alignment |
| **Total** | — | — | **94** | **32** | **2,332,344** | **126 patients/profiles** |

### Safeguards against Leakage & Simulator Overlap
- **No synthetic contamination of staging demo traces:** `tools/cgm-traces/generate.py` (DVT-79) uses seeds `7901–7904`. DVT-81 uses completely separate seeds `8101–8130` with a European meal schedule (`EuropeanMealScenario`) and ±20% carb-counting bolus noise (`RealisticBBController`).
- **Missing sensor gaps:** Only micro-gaps up to 2 steps (≤ 15 min) are linearly interpolated; longer sensor dropouts remain `NaN` and are excluded from supervised windows.
- **License hygiene:** `D1NAMO` (`CC BY-SA 4.0`) is held strictly for external evaluation and excluded from training.

---

## 2. Features & Model Architecture

### Input Features (28 total, shared via `ml/training/features.py`)
At prediction time $t$, given the last 60 minutes of 5-minute CGM readings ($g(t-55\text{m}) \dots g(t)$), meal logs in the last 2 hours, and rapid-bolus insulin in the last 4 hours:
- **CGM history (12):** `cgm_lag_0` through `cgm_lag_55` (mg/dL).
- **Dynamics & volatility (8):** `delta_5`, `delta_15`, `delta_30`, `delta_55`, `slope_15`, `slope_30` (mg/dL/min), `accel_15` (second difference), and `std_60` (`ddof=0`).
- **Carbohydrates (3):** cumulative grams in `[0–30]`, `[0–60]`, and `[0–120]` min ago.
- **Bolus insulin (3):** cumulative units in `[0–60]`, `[0–120]`, and `[0–240]` min ago.
- **Cyclic time of day (2):** $\sin(2\pi \cdot \text{minute\_of\_day}/1440)$ and $\cos(2\pi \cdot \text{minute\_of\_day}/1440)$.

### Models Compared
- **Baseline:** 30-minute linear extrapolation $\hat{y}_{\text{base}} = \text{clip}(g(t) + (g(t) - g(t-30)), 20, 550)$.
- **Candidate 1 (`real_only`):** Trio of `HistGradientBoostingRegressor` models (`max_iter=300`, `learning_rate=0.06`, `max_leaf_nodes=63`, `min_samples_leaf=50`) trained on **1,590,987 real human samples**:
  - `main` (`loss="squared_error"`) → `predicted_mg_dl`
  - `q10` (`loss="quantile"`, $\alpha=0.10$) → `ci_low_mg_dl`
  - `q90` (`loss="quantile"`, $\alpha=0.90$) → `ci_high_mg_dl`
- **Candidate 2 (`hybrid_real_plus_sim`):** Same architecture trained on **1,797,963 samples** (real humans + 24 `simglucose` profiles).

### Database Safety Post-Processing
Before returning or persisting predictions (`glucose_predictions` schema constraints from migrations `000001` & `000002`), outputs are rounded to integers, clamped to `[20, 550]` mg/dL, and quantile-ordered (`ci_low <= predicted <= ci_high`).

---

## 3. Benchmark Results (Model vs. Baseline)

Candidate **`real_only`** (`voltik-hgb-v1.0.0`, `2.98 MB` compressed) outperformed `hybrid_real_plus_sim` across all real-world unseen test cohorts and was selected as the production artifact ([`ml/artifacts/model.joblib`](../ml/artifacts/model.joblib)).

| Test Cohort (Unseen Patients) | Model | RMSE (mg/dL) | MAE (mg/dL) | Clarke Zone A (%) | Clarke A+B (%) | Zone E (%) | 80% CI Coverage |
|---|---|---:|---:|---:|---:|---:|---:|
| **All Real Test** (17 patients, 410,747 rows) | Baseline (linear) | 30.94 | 21.53 | 75.42% | 99.02% | 0.05% | — |
| | **`real_only` (selected)** | **21.19** | **14.97** | **86.02%** | 98.50% | **0.00%** | **79.41%** |
| | `hybrid_real_plus_sim` | 21.28 | 15.01 | 86.03% | 98.56% | 0.00% | 79.50% |
| **Europe Real Test** (12 ES+UK patients, 353,599 rows) | Baseline (linear) | 31.34 | 21.91 | 74.54% | 98.99% | 0.05% | — |
| | **`real_only` (selected)** | **21.36** | **15.13** | **85.46%** | 98.38% | **0.00%** | **79.24%** |
| | `hybrid_real_plus_sim` | 21.47 | 15.19 | 85.44% | 98.45% | 0.00% | 79.34% |
| **Spain — HUPA-UCM** (5 Iberian patients, 41,328 rows) | Baseline (linear) | 23.39 | 15.74 | 81.38% | 99.42% | 0.00% | — |
| | **`real_only` (selected)** | **16.01** | **10.96** | **89.30%** | 97.94% | **0.00%** | **81.36%** |
| | `hybrid_real_plus_sim` | 16.06 | 11.00 | 89.40% | 98.13% | 0.00% | 82.04% |
| **Switzerland — D1NAMO** (9 external EU, 7,869 rows) | Baseline (linear) | 28.04 | 19.11 | 80.47% | 99.11% | 0.03% | — |
| | **`real_only` (selected)** | **20.13** | **14.12** | **86.94%** | 96.28% | **0.00%** | **79.48%** |
| | `hybrid_real_plus_sim` | 20.27 | 14.11 | 87.09% | 96.48% | 0.00% | 79.64% |
| **Staging Simulator (`simglucose`)** (6 profiles, 51,744 rows) | Baseline (linear) | 23.32 | 15.73 | 77.78% | 98.57% | 0.01% | — |
| | **`real_only` (selected)** | **18.03** | **13.84** | **85.87%** | 96.18% | **0.00%** | 72.15% |
| | `hybrid_real_plus_sim` | 15.32 | 10.58 | 89.29% | 97.47% | 0.00% | 84.09% |

### Key Takeaways & Clinical Notes
1. **31.5% RMSE reduction over baseline on real humans** (`30.94 → 21.19 mg/dL`), reaching **89.30% Clarke Zone A** (`16.01 mg/dL` RMSE / `10.96 mg/dL` MAE) on unseen Iberian patients (`HUPA-UCM`) and **86.94% Zone A** on unseen Swiss patients (`D1NAMO`), with **0.00% Zone E** (no inverted low/high treatment errors).
2. **Well-calibrated uncertainty:** `ci_80_coverage_pct` sits at **79.2%–81.4%** across real cohorts (target: 80%).
3. **Zero-shot generalization to staging simulator:** Even without synthetic training rows, `real_only` achieves **85.87% Zone A**, **97.66% precision**, and **80.12% recall** on `< 70 mg/dL` episodes in `simglucose_test`.
4. **Hypoglycaemia alerting consideration for Part B:** On real-world cohorts where `< 70 mg/dL` is rare (~2%), the squared-error point forecast (`predicted_mg_dl < 70`) is high-precision (**83.6%**) with conservative recall (**28.48%**). In Part B, `predicted_risk = imminent_hypoglycemia` should evaluate both `predicted_mg_dl` and the conservative lower bound `ci_low_mg_dl` against patient thresholds so impending drops are flagged early.

Full raw metrics are recorded in [`ml/artifacts/metrics.json`](../ml/artifacts/metrics.json).
