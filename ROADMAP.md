# ROADMAP — LabBench MVP

Every milestone takes **1–3 hours**, ends in a working state, and ends with a `git commit`.
Prompt pattern for the AI agent: *"Read `SPEC.md`. Implement Milestone N only. Don't touch anything outside its scope."*

Legend: ☐ todo · ◐ in progress · ☑ done

---

## Phase 0 — Setup

- ☑ **M0 — Project skeleton** *(1–2 h)*
  - Android Studio → New Project → *Empty Activity (Compose)*. Save location = `C:\HugoAPPs\android-lab-app\LabBench`.
  - Add a `:domain` module as a **pure Kotlin/JVM library** (`kotlin("jvm")`), make `:app` depend on it, add `kotlin.test` + JUnit to `:domain`.
  - **Done when:** `:domain` tests pass and the commit exists.

## Phase A — The brain (headless, `:domain` only, no UI)

- ☑ **M1 — Units & parsing** *(2–3 h)* — the quantity types for mass, volume and concentration (§3.1), conversion to canonical units, the molar ↔ mass helper with MW, and the parser that accepts `,` and `.`. Tests: round-trip conversions, D-4, rejection of invalid input.
- ☑ **M2 — Solver A (powder)** *(1–2 h)* — fill any 3 of 4, purity, "clear one field" case. Tests: **S-1 → S-4**.
- ☑ **M3 — Solver B (dilution)** *(1–2 h)* — C1V1 = C2V2, diluent, errors and warnings. Tests: **D-1 → D-6**.
- ☑ **M4 — Master mix core** *(2–3 h)* — VolumeSpec, water, N_eff, totals, dispense per well. Tests: **MM-1, MM-4, MM-5**, plus "total mix == sum of totals".
- ☑ **M5 — Pipetting-floor advisor** *(1–2 h)* — W1, W2, S1, S2 (respecting `dilutable`). Tests: **MM-2, MM-3**.
- ☑ **M6 — Timer engine** *(2–3 h)* — the pure state machine with an injected clock and effects list. Tests: **T-1 → T-6**.

> 🔒 **Gate A (Passed):** all 27 baseline golden unit tests in `:domain` passed with 0 warnings (expanded to **48 unit tests** during pre-M15 hardening).

## Phase B — Greybox UI (ugly on purpose)

- ☑ **M7 — App shell** *(1–2 h)* — bottom nav (Solutions / Master Mix / Timers) + Settings, Material 3 theme with **dark mode**, `AppContainer`.
- ☑ **M8 — Solutions screens** *(2–3 h)* — Powder + Dilute forms wired to the M2/M3 solvers, live result, unit dropdowns, numeric keyboard, error/warning display, copy button.
- ☑ **M9 — Master mix screen** *(2–3 h)* — preset picker, N stepper, overage chips, results table with ⚠️ flags and suggestion text.
- ☑ **M10 — Template editor + SQLite** *(2–3 h)* — SQLite DB (`LabBenchDatabase` for templates + components), CRUD, the 2 seeded presets, edit/duplicate/delete.
- ☑ **M11 — Settings** *(1 h)* — pipetting floor, theme override, exact-alarm & notification permission status, About + disclaimer screen.

> 🧪 **Gate B:** tap through Solutions + Master Mix in airplane mode on emulator/phone. Fix anything clunky *now*.

## Phase C — Timers on a real device

- ☑ **M12 — Timer UI** *(2–3 h)* — quick timer, sequence editor, running cards (pause / +1 min / stop / start next step), driven by the M6 engine with an in-app ticker.
- ☑ **M13 — Notifications** *(1–2 h)* — channels ("Timer running" low, "Timer finished" high + sound), `POST_NOTIFICATIONS` prompt, ongoing chronometer countdown notification, "Start next step" / "Dismiss" actions.
- ☑ **M14 — Exact alarms + persistence** *(2–3 h)* — `setAlarmClock`, the `SCHEDULE_EXACT_ALARM` check + rationale dialog + settings deep-link, the inexact fallback + red banner, running timers saved in SQLite, rescheduling on app start / boot / permission change.
- ☑ **Pre-M15 Hardening (Tasks 03–06)**
  - **Domain & math (Tasks 03 / 03b):** shared multi-component S2 water-headroom tracking, `0 µL` fixed NTC component support (`NumberParser.parseNonNegativeDouble`), purity-bounds unit tests & Q.S. wording on powder results, Master Mix display-rounding note, and `DilutionSolver` `V2` pre-dilution bound guard (42 `:domain` unit tests).
  - **Alarms & clock-drift (Tasks 04 / 04b):** `MainActivity.onResume()` reconciliation for Android 14+ silent exact-alarm revocation and ongoing-notification swipe-away recovery, `TIME_SET` & `TIMEZONE_CHANGED` receivers, SQLite DB v1→v2 monotonic `(elapsedRealtime, BOOT_COUNT)` anchor with stale-alarm race guard (48 `:domain` unit tests), verified `USAGE_ALARM` alert channel.
  - **API 37 UI compliance (Task 05):** dynamic edge-to-edge system bar icon contrast on theme toggle, landscape display-cutout insets + `consumeWindowInsets` IME fix, `rememberSaveable` + `listSaver` across screens and dialogs, `>= 56 dp` touch targets & 200% font-scale wrapping, predictive back opt-in.
  - **Lint, R8 & repo hygiene (Task 06):** 0-error `:app:lintDebug`, R8 `rules.keep` audit + unsigned `:app:bundleRelease` verification, removed unused template colors and legacy `.webp` mipmap icons, synced docs & added `AGENTS.md`.
- ☐ **M15 — Torture testing** *(1–2 h)* — run the checklist below on an emulator **and** a real phone (Samsung M15 / Android 14+ One UI).

  ```
  adb shell dumpsys deviceidle force-idle      # simulate Doze
  adb shell dumpsys deviceidle unforce
  adb shell am kill com.hugoapps.molflask      # process death
  adb reboot                                   # alarms must be rescheduled
  ```

  **M15 Real-Device Checklist:**
  - [ ] **Doze & process death:** Start timer → `force-idle` / swipe app away / `adb shell am kill` → alert fires on time with screen locked; `adb reboot` reschedules active timers & shows missed-alarm notice if expired while off.
  - [ ] **Exact-alarm revocation mid-run (Android 14+):** Start a 2-min timer → revoke *Alarms & reminders* in system settings → return to MolFlask → red banner appears immediately and timer still fires via `setAndAllowWhileIdle()` fallback; re-granting switches back to exact `setAlarmClock()`.
  - [ ] **Ongoing notification swipe-away:** Swipe away running countdown notification → alarm still fires on time in background; resuming MolFlask silently re-posts the ongoing countdown with zero sound/vibration.
  - [ ] **Wall-clock jump & timezone toggle:** Start a 5-min timer → manually shift system clock `+1h` (and in a second run `-1h`) and toggle timezone → countdown stays at ~5 min remaining and fires on real elapsed time (no premature expiry or 1 h delay).
  - [ ] **DB v1 → v2 upgrade:** Install over an existing v1 debug build with custom templates, sequences, and an active timer → verify lossless migration.
  - [ ] **Lab audibility & One UI battery rules:** Confirm alert plays on the **Alarm** volume stream (`USAGE_ALARM`) with distinct vibration when Media/Ring are low; verify Samsung "Sleeping / Deep sleeping apps" interaction.
  - [ ] **Permissions & limits:** Deny each permission (`POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`), test 6 parallel timers (7th blocked cleanly), and run a 2-hour timer overnight.
  - [ ] **Edge-to-edge, cutouts & rotation:** Toggle System / Dark / Light in Settings and verify status/nav bar icon contrast updates immediately; test landscape (left & right punch-hole cutout) + IME on all tabs and dialogs (no double keyboard gap, buttons remain reachable); rotate mid-edit in `TemplateEditorDialog`, `SequenceEditorDialog`, `QuickTimerDialog`, `SettingsScreen`, and after opening from a timer notification.
  - [ ] **Accessibility & predictive back:** Test 200% font scale across all screens (no clipped steppers/chips/buttons); test predictive back gesture from dialogs → Settings → top-level tab → home.
  - [ ] **R8 release build verification:** Install signed/unsigned release build (`optimization.enable = true`) and smoke-test Solutions, Master Mix CRUD, Timers, and rotation.

> 🧪 **Gate C:** every timer item in SPEC §9 is checked.

## Phase D — Ship

- ☑ **M16 — Polish pass** *(2–3 h)* — custom Erlenmeyer adaptive app icon (+ monochrome), empty states, 200 % font-scale resilience, `imePadding`, delete confirmation dialogs, TalkBack labels on steppers & timer controls.
- ◐ **M17 — Release build** *(1–2 h)* — R8 verified (`:app:bundleRelease` + `:app:lintVitalRelease` green), `keystore.properties` signing wiring ready, privacy policy page (`docs/privacy-policy.html`) & Play Store guide (`PLAY_STORE_LAUNCH.md`) written. **Remaining:** confirm final `applicationId` & generate upload keystore locally (`PLAY_STORE_LAUNCH.md` §1).
- ☐ **M18 — Play Console** *(2 h + waiting)* — developer account (US\$25 one-time), store listing, Data safety ("no data collected"), content rating, internal testing → **closed test with 18–20 testers** (at least 12 must stay opted in for 14 consecutive days, and actually use it).
- ☐ **M19 — Closed-test period (14 days)** — fix tester bug reports only. **→ Start the Roblox project (`../roblox-genetics/ROADMAP.md` M0–M4) in parallel.**
- ☐ **M20 — Production** — apply for production access, publish 1.0.0, and post the GitHub repo + Play link in your CV.

---

## After 1.0

Pick the **one** most-requested item from `BACKLOG.md` (the default candidate is *V1.1 — Sequence toolkit*), write its mini-spec into `SPEC.md`, and add new milestones here.
