# AGENTS.md — MolFlask Android App

Practical reference for coding agents working in `C:\HugoAPPs\android-lab-app\`.

## 1. Repository Layout & Identity
- **App brand & `applicationId`:** **MolFlask** (`com.hugoapps.molflask`).
- **Internal Gradle root & Kotlin namespace (intentionally unchanged):** Gradle project directory `LabBench/` (`rootProject.name = "LabBench"`) and Kotlin `namespace = "com.hugoapps.labbench"` remain unchanged—do not rename folders, packages, or internal classes (`LabBenchApp`, `LabBenchDatabase`, `LabBenchApplication`).
- **Repo root:** `C:\HugoAPPs\android-lab-app\`
  - `SPEC.md` — v1.0 product spec, formulas, golden test cases, alarm design.
  - `ROADMAP.md` — milestones & M15 real-device verification checklist.
  - `BACKLOG.md` — features explicitly out of scope for v1.0.
  - `PLAY_STORE_LAUNCH.md` — release signing & Play Console steps.
- **Gradle root:** `LabBench/`
  - `:domain` (`LabBench/domain/`) — **pure Kotlin/JVM module** with zero Android imports (`units/`, `solutions/`, `mastermix/`, `timers/` + 48 unit tests across 5 suites).
  - `:app` (`LabBench/app/`) — Android app (`ui/`, `data/`, `alarms/`, `MainActivity`, `AppContainer`, `LabBenchApplication`).

## 2. Actual Shipped Stack
- **Build toolchain:** AGP `9.5.1`, Gradle `9.6.0`, Kotlin `2.2.10`, Gradle daemon pinned to JDK `25` (`LabBench/gradle/gradle-daemon-jvm.properties`).
- **SDK levels:** `minSdk = 26`, `compileSdk = 37`, `targetSdk = 37`.
- **UI:** Jetpack Compose + Material 3, single `MainActivity`, enum-state navigation (`LabTab` + `SettingsScreen` overlay), dynamic edge-to-edge system bar contrast, display-cutout insets, predictive back, `rememberSaveable` across rotation.
- **Persistence:** `SQLiteOpenHelper` (`LabBenchDatabase`, DB v2 with `onUpgrade` migration) + `SharedPreferences` (`SettingsRepository`). *(Do not introduce Room or DataStore unless explicitly requested.)*
- **DI:** Manual `AppContainer` on `LabBenchApplication`. *(No Hilt/Koin.)*
- **Alarms & Notifications:** `AlarmManager.setAlarmClock()` with `SCHEDULE_EXACT_ALARM` + `setAndAllowWhileIdle()` fallback, `USAGE_ALARM` alert channel, silent `IMPORTANCE_LOW` ongoing chronometer countdown, monotonic `(elapsedRealtime, BOOT_COUNT)` wall-clock drift anchor, and `MainActivity.onResume()` / `BOOT_COMPLETED` / `TIME_SET` / `TIMEZONE_CHANGED` reconciliation.

## 3. Verified Windows CLI Build & Test Commands
Default `JAVA_HOME` is unset on this PC and `PATH` points to JDK 17. Always set `JAVA_HOME` to Android Studio's bundled JBR 25 before invoking Gradle from `C:\HugoAPPs\android-lab-app\LabBench`:

```powershell
cd C:\HugoAPPs\android-lab-app\LabBench
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'

.\gradlew.bat :domain:test --rerun-tasks
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:lintVitalRelease
.\gradlew.bat :app:bundleRelease
```

*(Note: When running inside a restricted command sandbox, Gradle Daemon TCP loopback may require running Gradle outside the sandbox.)*

## 4. Non-Negotiable Rules
1. **Stay strictly inside `C:\HugoAPPs\android-lab-app\`:** Never read or modify sibling repos or unrelated directories.
2. **Respect v1.0 scope (`SPEC.md` & `BACKLOG.md`):** Strictly offline (Solutions, Master Mix, Chained Lab Timers). No network, no backend, no accounts, no ads, no billing.
3. **Keep `:domain` pure Kotlin/JVM:** Zero `android.*` imports anywhere under `LabBench/domain/`.
4. **Google Play policy constraints:**
   - **Never** declare `USE_EXACT_ALARM` (use `SCHEDULE_EXACT_ALARM` + inexact fallback + user rationale).
   - **Never** add a Foreground Service (`<service>` / `FOREGROUND_SERVICE*`) for timers.
5. **Test integrity:** Never edit, weaken, or skip existing tests to make a build pass. Only add tests or fix implementation bugs.
6. **No irreversible / release actions without explicit instruction:** Do not run `git commit`, switch branches, push, change `applicationId` (`com.hugoapps.molflask`), generate keystores, or create/commit `keystore.properties` or `.jks` files.
7. **Keep edits scoped:** Limit changes strictly to the active task; avoid unrelated refactors, dependency upgrades in `libs.versions.toml`, or formatting sweeps.
