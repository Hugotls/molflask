# SPEC — Wet-Lab Bench App (Tier 1 MVP)

> Working title: **LabBench**. Package: `com.hugoapps.labbench` (placeholder — **pick the final applicationId before the first Play upload; it can never change afterwards**).
>
> This document defines *exactly* what v1.0 does. Anything not written here is out of scope and lives in `BACKLOG.md`.

---

## 1. Product in one sentence

An **offline, glove-friendly bench companion** that does the three things a wet-lab student does every single day: **make solutions, build master mixes, and time multi-step protocols** — fast, correct, and with zero network.

### Core user loop (must work end-to-end in airplane mode)

1. Open app → **Solutions** tab → compute how much powder to weigh or how much stock to pipette.
2. **Master Mix** tab → load a saved PCR template → set N reactions → get the pipetting table with pipetting-floor warnings.
3. **Timers** tab → start "PCR cleanup" sequence → phone alerts reliably at each step even with screen off / Doze.

### Non-goals for v1.0

No accounts, no network, no backend, no ads, no billing, no sequence tools, no literature digest. (All parked in `BACKLOG.md`.)

---

## 2. Tech stack & architecture

| Concern | Decision |
| --- | --- |
| Language / UI | Kotlin 2.2.10, Jetpack Compose, Material 3, single Activity, enum-state Compose navigation (`LabTab` + Settings overlay), API 37 edge-to-edge + display cutout + predictive back |
| State | `ViewModel` + `StateFlow`, unidirectional data flow, `rememberSaveable` across rotation |
| Persistence | `SQLiteOpenHelper` (`LabBenchDatabase`, DB v2) + `SharedPreferences` (`SettingsRepository`) |
| DI | Manual (`AppContainer` class) — no Hilt in MVP |
| minSdk / targetSdk | minSdk **26**; `compileSdk` / `targetSdk` **37** (AGP `9.5.1`, Gradle `9.6.0`, JDK `25` daemon) |
| Modules | `:domain` — **pure Kotlin/JVM module, zero Android imports**, all math + timer state machine. `:app` — Android, UI, SQLite, SharedPreferences, alarms. |
| Tests | `:domain` → JUnit (48 unit tests including all golden tests, fast JVM execution). |
| Number type | `Double` internally; never round intermediate values; round **only for display** (§3.4). |

Making `:domain` a plain JVM module *enforces* that business logic can't touch UI or Android APIs, and its tests run in seconds.

```
android-lab-app/LabBench/
├── domain/src/main/kotlin/.../domain/
│   ├── units/        Quantity types, unit conversion, input parsing
│   ├── solutions/    SolutionSolver, DilutionSolver
│   ├── mastermix/    MasterMixCalculator, PipettingFloorAdvisor
│   └── timers/       TimerEngine (pure state machine + monotonic clock reconciliation)
├── domain/src/test/kotlin/...      48 unit tests (golden tests §6 + edge-case suites)
└── app/src/main/java/.../
    ├── ui/           solutions/, mastermix/, timers/, settings/, theme/, components/
    ├── data/         SQLiteOpenHelper DB (v2), SharedPreferences settings, repositories
    └── alarms/       AlarmScheduler, TimerCoordinator, receivers, notifications
```

---

## 3. Feature F1 — Solutions (two solvers)

### 3.1 Units

| Dimension | Units (canonical unit in **bold**) |
| --- | --- |
| Mass | **g**, mg, µg, ng |
| Volume | **L**, mL, µL, nL |
| Molar concentration | **M** (mol/L), mM, µM, nM, pM |
| Mass concentration | **g/L**, mg/mL (= g/L), µg/mL, ng/µL (= µg/mL), % w/v (= 10 g/L) |
| Dimensionless (dilution only) | X (fold), % v/v |
| Molecular weight | g/mol (Da) |

- Molar ↔ mass concentration conversion: `C_mass [g/L] = C_molar [mol/L] × MW [g/mol]`. Only allowed when MW is provided.
- X and % v/v can only be diluted into the **same** unit (10X → 1X, 70 % → 20 %). Never converted to molar.
- **Input parsing accepts both `,` and `.` as decimal separator** (European keyboards). Reject thousands separators, empty, negative, NaN, and infinity.

### 3.2 Solver A — "Make a solution from powder"

Equation (P = purity as a fraction, default 1.0):

$$ m_{\text{weigh}} = \frac{C \cdot V \cdot MW}{P} $$

- Four fields: **mass m, concentration C, volume V, MW**. Plus optional **purity %** (default 100, range `(0, 100]`).
- The user fills **any three**; the empty field is solved. If all four are filled → show "Clear one field to solve it".
- If C is entered as a mass concentration, MW isn't needed for m (m = C_mass·V / P). The MW field is then ignored and shown as such.
- Preparation instruction uses accurate Q.S. wording (*"Dissolve m and bring to final volume V (q.s.)."*), never *"add V of solvent"*.
- Hydrates: v1.0 just tells the user in a hint to *enter the MW of the form on the bottle* (e.g. CaCl₂·2H₂O = 147.01). An automatic hydrate helper is in the backlog.

### 3.3 Solver B — "Dilute a stock" ($C_1V_1 = C_2V_2$)

- Four fields: C1 (stock), V1 (stock volume to take), C2 (final), V2 (final volume). Fill **any three**, solve the fourth.
- C1 and C2 must be the same dimension, or molar ↔ mass with an optional MW field.
- Always output **diluent volume = V2 − V1**.
- Errors (block the result, explain in plain words):
  - `C2 > C1` → "Final concentration is higher than the stock — that's not a dilution."
  - `V1 > V2` → "Stock volume is larger than the final volume."
  - Any value ≤ 0.
- Warning (show the result anyway): V1 below the pipetting floor (§4.4) → suggest an intermediate `1:f` dilution only when `V1 × f ≥ floor` **and** `V1 × f ≤ V2` (keeping remaining diluent `≥ 0`); otherwise warn that `V2` is too small and recommend preparing a larger final volume.

### 3.4 Display rules

- Auto-scale the result to a readable unit: 0.0005 L → **500 µL**, 0.0294 g → **29.4 mg**.
- Show **4 significant figures**, but never more than 2 decimals for µL values.
- A small "copy" button next to every result.

---

## 4. Feature F2 — Master Mix calculator

### 4.1 Data model (domain)

```kotlin
sealed interface VolumeSpec {
    data class Fixed(val perReactionUl: Double) : VolumeSpec            // e.g. polymerase 0.125 µL
    data class FromConcentration(val stock: Concentration,
                                 val final: Concentration) : VolumeSpec  // e.g. primer 10 µM → 0.5 µM
}

data class MixComponent(
    val name: String,
    val volume: VolumeSpec,
    val dilutable: Boolean = true,     // false for enzymes (glycerol stocks: never pre-dilute)
    val addedPerWell: Boolean = false, // true for template/sample: NOT in the master mix
)

data class MixTemplate(val name: String, val reactionVolumeUl: Double, val components: List<MixComponent>)

sealed interface Overage { data class Percent(val p: Double) : Overage; data class Extra(val k: Int) : Overage }
```

Water is **implicit**: it's always calculated, never entered.

### 4.2 Math

For each component, per-reaction volume:

- `Fixed` → `v = perReactionUl` (`>= 0`; allows `0 µL` optional/no-template control components with no pipetting-floor warning)
- `FromConcentration` → `v = final × V_rxn / stock` (after normalising units). Error if `final > stock` or either concentration `≤ 0`.

Then:

$$ v_{\text{water}} = V_{\text{rxn}} - \sum_i v_i \qquad (\text{error if } < 0) $$

$$ N_{\text{eff}} = \begin{cases} N\,(1 + p/100) & \text{percent overage} \\ N + k & \text{extra reactions} \end{cases} $$

- Total of each master-mix component (incl. water) = `v × N_eff`.
- Volume of mix to **dispense per well** = `V_rxn − Σ(v of addedPerWell components)`.
- **Total master mix** = dispense-per-well × N_eff (must equal the sum of the master-mix totals, which the tests check).
- Defaults: overage **10 %**, N = 1.

### 4.3 Output table

| Component | Per rxn (µL) | Master mix total (µL) | Flag |
| --- | --- | --- | --- |

Plus the footer: *"Dispense X µL of mix per well, then add Y µL template."* and a subtle table note (*"Values rounded for display; totals use full precision."*).

### 4.4 Pipetting-floor advisor

- **Pipetting floor** setting: default **0.5 µL**, range 0.1–5 µL.
- **W1** — a master-mix component's **total** volume is `> 0` and `< floor` → ⚠️ flag the row.
- **W2** — a per-well component's volume is `> 0` and `< floor` → ⚠️ flag it.
- For every W1 row, offer suggestions:
  - **S1 (always):** "Prepare mix for at least ⌈floor / v⌉ reactions." (Based on per-reaction volume v.)
  - **S2 (only if `dilutable`):** pick the smallest factor f ∈ {2, 5, 10, 20, 50, 100} such that `v_total × f ≥ floor` and remaining shared water headroom stays ≥ 0 across all components → "Pre-dilute 1:f (e.g. 1 µL stock + (f−1) µL water) and add `v_total × f` µL; water is reduced by `v_total × (f − 1)` µL." If remaining water is insufficient, suppress S2 and fall back to S1.
- **E1** — negative water → error: "Components exceed the reaction volume by Z µL."

### 4.5 Templates

- Saved locally in SQLite (`LabBenchDatabase`). CRUD: create, duplicate, rename, delete, edit components.
- Ships with **2 built-in, editable presets** labelled *"Example — check your kit's manual"*:
  - **PCR 25 µL (Taq-style)** — exactly the composition used in golden test MM-1 (§6).
  - **PCR 50 µL** — the same composition scaled ×2.

---

## 5. Feature F3 — Chained lab timers

### 5.1 Behaviour

- **Quick timer:** one duration + a label, started in two taps.
- **Sequences:** a saved, ordered list of steps `(label, duration, optional pre-alert e.g. 2 min before end)`.
- Per-sequence setting **"When a step ends"**: `Wait for me` (default — the user usually has to do something at the bench) or `Auto-start next step`.
- Up to **6 timers running in parallel** (sequences or quick timers), each shown as a card with a big countdown, Pause/Resume, +1 min and Stop.
- Every step end = a high-priority notification with sound + vibration, plus action buttons **"Start next step"** and **"Dismiss"** (both work from the lock screen).
- Each running timer has an **ongoing notification with a system-drawn countdown** (`setUsesChronometer(true)` + `setChronometerCountDown(true)` + `setWhen(endsAt)`). No service needed to keep it ticking.

### 5.2 Domain model (pure, testable)

```kotlin
data class TimerStep(val label: String, val durationMs: Long, val preAlertMs: Long? = null)
data class TimerSequence(val id: Long, val name: String, val steps: List<TimerStep>, val autoAdvance: Boolean)

sealed interface RunState {
    data class Running(val stepIndex: Int, val endsAtEpochMs: Long) : RunState
    data class Paused(val stepIndex: Int, val remainingMs: Long) : RunState
    data class AwaitingUser(val nextStepIndex: Int) : RunState   // step ended, autoAdvance = false
    data object Finished : RunState
}
```

`TimerEngine` is a pure function `(state, event, now) → (newState, effects)`. The events are `Start, Pause, Resume, AddTime, Stop, StepEnded, UserAdvance`. The effects are `ScheduleAlarm(at)`, `CancelAlarm`, `Notify(...)`. The Android layer just runs the effects. This means the state machine can be fully unit-tested with a fake clock.

### 5.3 Alarm reliability (Android rules this design follows)

| Decision | Reason |
| --- | --- |
| Use `AlarmManager.setAlarmClock()` for every step end and pre-alert | Exact and fires in Doze. The most reliable public API. |
| Request **`SCHEDULE_EXACT_ALARM`**, check `canScheduleExactAlarms()`, explain the reason on an onboarding screen and deep-link to *Alarms & reminders* settings | It's **denied by default on Android 14+** for new installs that target 13+. |
| **Do not** declare `USE_EXACT_ALARM` | Google Play restricts it to apps whose *core* function is an alarm clock, timer or calendar. A lab utility risks rejection. |
| Fallback if the permission is denied: `setAndAllowWhileIdle()` + a persistent red banner "Timers may be late by several minutes — tap to fix" | Never fail silently. |
| **No foreground service in the MVP** | Android 14+ requires a typed FGS. `shortService` dies after about 3 min, and `specialUse` needs a Play review justification. Alarms + chronometer notifications are enough. |
| Runtime **`POST_NOTIFICATIONS`** prompt (Android 13+) on the first timer start | Without it the user gets no alerts. |
| Persist running timers in SQLite (`LabBenchDatabase` v2). Reschedule all alarms on app start, `MainActivity.onResume()`, `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`, and `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` | Alarms are wiped on reboot or silent Android 14+ exact-alarm revocation, ongoing notifications can be swiped away on Android 14+, and the process can be killed at any time. |
| Store `endsAt` as wall-clock epoch ms **plus** a monotonic `(endsAtElapsedMs, bootCount)` anchor | `setAlarmClock` uses RTC. Within the same boot session (`Settings.Global.BOOT_COUNT` unchanged), wall-clock jumps (`TIME_SET` / NTP) shift `endsAt` monotonically and guard against premature stale alarms; after a reboot (`bootCount` changes), recovery falls back cleanly to wall-clock `endsAt`. |
| Alert channel uses `AudioAttributes.USAGE_ALARM` + distinct vibration; ongoing countdown channel is silent (`IMPORTANCE_LOW`) | Ensures bench alerts cut through equipment noise while keeping the running countdown completely silent. |

---

## 6. Golden test cases (must pass before any UI is built)

**Solutions**

| ID | Input | Expected |
| --- | --- | --- |
| S-1 | NaCl, MW 58.44, 1 M, 500 mL | m = **29.22 g** |
| S-2 | Same, purity 99 % | m = **29.52 g** (29.515…) |
| S-3 | Tris base, MW 121.14, 50 mM, 250 mL | m = **1.514 g** |
| S-4 | m = 5.844 g NaCl, V = 100 mL, MW 58.44 → solve C | **1.000 M** |
| D-1 | 10X → 1X, V2 = 500 mL | V1 = **50 mL**, diluent **450 mL** |
| D-2 | 100 µM primer → 10 µM, V2 = 100 µL | V1 = **10 µL**, diluent **90 µL** |
| D-3 | C1 = 1 µM, C2 = 10 µM | **Error**: not a dilution |
| D-4 | Input `"0,5"` and `"0.5"` | both parse to **0.5** |
| D-5 | 1 M → 1 µM, V2 = 1 mL | V1 = **1 nL** → W: below the floor, suggest an intermediate dilution |
| D-6 | 2 mg/mL BSA → 1 mL at 0.5 mg/mL | V1 = **250 µL**, diluent **750 µL** |

**Master mix** — template "PCR 25 µL": 10X buffer → 1X; dNTPs 10 mM → 200 µM; Fwd primer 10 µM → 0.5 µM; Rev primer 10 µM → 0.5 µM; Taq **Fixed 0.125 µL, not dilutable**; template **Fixed 1 µL, addedPerWell**.

| ID | Input | Expected |
| --- | --- | --- |
| MM-1 | N = 10, overage 10 % (N_eff = 11) | Per rxn: buffer 2.5, dNTP 0.5, Fwd 1.25, Rev 1.25, Taq 0.125, template 1, **water 18.375**. Totals: buffer **27.5**, dNTP **5.5**, Fwd **13.75**, Rev **13.75**, Taq **1.375**, water **202.125**. Dispense **24 µL**/well. Total mix **264 µL** (= sum of the totals). No warnings. |
| MM-2 | N = 1, overage 10 % (N_eff = 1.1) | Taq total **0.1375 µL → W1**. S1: "≥ **4** reactions". **No S2** (not dilutable). dNTP total 0.55 → OK. |
| MM-3 | 20 µL rxn, primer 100 µM → 0.2 µM, N = 2, Extra(0) | v = **0.04 µL**, total **0.08 → W1**. S1: ≥ **13** reactions. S2: f = **10**, add **0.8 µL** of the 10 µM working stock, water −0.72 µL. |
| MM-4 | Components summing to 26 µL in a 25 µL rxn | **E1**: exceeds by **1 µL** |
| MM-5 | Overage Extra(k = 2), N = 10 | N_eff = **12** |

**Timers (fake clock)**

| ID | Scenario | Expected |
| --- | --- | --- |
| T-1 | Start a 2-step sequence (60 s, 30 s), autoAdvance = false; advance the clock 60 s | `AwaitingUser(1)`; effect: Notify("step 1 done") |
| T-2 | Same with autoAdvance = true | `Running(1, endsAt = t0 + 90 s)` + ScheduleAlarm |
| T-3 | Pause at 20 s, wait 100 s, resume | remaining = **40 s**, new endsAt = now + 40 s |
| T-4 | Step 5 min with pre-alert 2 min | ScheduleAlarm at **t0+3 min** and **t0+5 min** |
| T-5 | AddTime(+60 s) while running | endsAt += 60 s, alarm rescheduled |
| T-6 | Restore from persisted `Running` after "reboot" where endsAt < now | Immediately Notify (missed alarm, shows how late), then `AwaitingUser` / next step as for T-1/T-2 |

---

## 7. Screens (greybox first, polish later)

Bottom navigation, 3 tabs + a settings gear:

1. **Solutions** — segmented control `Powder | Dilute`. 4–5 numeric fields with unit dropdowns. The result card updates live.
2. **Master Mix** — template picker → N stepper → overage chip → results table → "Edit template".
3. **Timers** — running timer cards on top, saved sequences below, FAB "Quick timer".
4. **Settings** — pipetting floor, theme (system/dark/light), exact-alarm permission status, About + disclaimer.

UX rules: large touch targets (≥ 56 dp for timer controls), **dark theme supported from day 1**, numeric keyboard for every number field, and no screen ever needs network.

---

## 8. Legal / trust

- First launch and About: *"LabBench is a calculation aid. Always double-check critical values against your protocol. You are responsible for your experiments."*
- The app collects **no data** → the Play Data safety form says "no data collected". A simple privacy-policy page is still needed for the listing.

---

## 9. Definition of Done (v1.0)

- [ ] Every golden test in §6 passes (`./gradlew :domain:test`).
- [ ] The full core loop works in **airplane mode**.
- [ ] Timer alarm fires on time with the screen off after `adb shell dumpsys deviceidle force-idle`.
- [ ] Running timers survive: swiping the app away, process death, and a phone reboot.
- [ ] Denying the exact-alarm or notification permission shows a clear explanation, never a silent failure.
- [ ] No crash on rotation, dark mode, or font scale 200 %.
- [ ] A release build (R8 on) is signed and uploaded to Play internal testing.
