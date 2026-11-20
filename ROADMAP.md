# ROADMAP — LabBench MVP

Every milestone takes **1–3 hours**, ends in a working state, and ends with a `git commit`.
Prompt pattern for the AI agent: *"Read `SPEC.md`. Implement Milestone N only. Don't touch anything outside its scope."*

Legend: ☐ todo · ◐ in progress · ☑ done

---

## Phase 0 — Setup

- ☐ **M0 — Project skeleton** *(1–2 h)*
  - Android Studio → New Project → *Empty Activity (Compose)*. Save location = `C:\HugoAPPs\android-lab-app` (if the wizard refuses a non-empty folder, create it elsewhere and move the contents in). Don't let it run `git init` again; the repo already exists.
  - Add a `:domain` module as a **pure Kotlin/JVM library** (`kotlin("jvm")`), make `:app` depend on it, add `kotlin.test` + JUnit to `:domain`.
  - One dummy test in `:domain` → `./gradlew :domain:test` is green. App launches on the emulator.
  - **Done when:** both commands work and the commit `chore: project skeleton` exists.

## Phase A — The brain (headless, `:domain` only, no UI)

- ☐ **M1 — Units & parsing** *(2–3 h)* — the quantity types for mass, volume and concentration (§3.1), conversion to canonical units, the molar ↔ mass helper with MW, and the parser that accepts `,` and `.`. Tests: round-trip conversions, D-4, rejection of invalid input.
- ☐ **M2 — Solver A (powder)** *(1–2 h)* — fill any 3 of 4, purity, "clear one field" case. Tests: **S-1 → S-4**.
- ☐ **M3 — Solver B (dilution)** *(1–2 h)* — C1V1 = C2V2, diluent, errors and warnings. Tests: **D-1 → D-6**.
- ☐ **M4 — Master mix core** *(2–3 h)* — VolumeSpec, water, N_eff, totals, dispense per well. Tests: **MM-1, MM-4, MM-5**, plus "total mix == sum of totals".
- ☐ **M5 — Pipetting-floor advisor** *(1–2 h)* — W1, W2, S1, S2 (respecting `dilutable`). Tests: **MM-2, MM-3**.
- ☐ **M6 — Timer engine** *(2–3 h)* — the pure state machine with an injected clock and effects list. Tests: **T-1 → T-6**.

> 🔒 **Gate A:** `./gradlew :domain:test` is 100 % green, and you've read every formula yourself. No UI work before this.

## Phase B — Greybox UI (ugly on purpose)

- ☐ **M7 — App shell** *(1–2 h)* — bottom nav (Solutions / Master Mix / Timers) + Settings, Material 3 theme with **dark mode**, `AppContainer`.
- ☐ **M8 — Solutions screens** *(2–3 h)* — Powder + Dilute forms wired to the M2/M3 solvers, live result, unit dropdowns, numeric keyboard, error/warning display, copy button.
- ☐ **M9 — Master mix screen (in memory)** *(2–3 h)* — the hard-coded "PCR 25 µL" preset, N stepper, overage chip, results table with ⚠️ flags and suggestion text.
- ☐ **M10 — Template editor + Room** *(2–3 h)* — Room DB (templates + components), CRUD, the 2 seeded presets, edit/duplicate/delete.
- ☐ **M11 — Settings** *(1 h)* — pipetting floor (DataStore Preferences), theme override, About + disclaimer screen.

> 🧪 **Gate B:** tap through Solutions + Master Mix in airplane mode. Use it for a real (or imagined) PCR setup. Fix anything clunky *now*.

## Phase C — Timers on a real device

- ☐ **M12 — Timer UI (in memory)** *(2–3 h)* — quick timer, sequence editor, running cards (pause / +1 min / stop), driven by the M6 engine with an in-app ticker.
- ☐ **M13 — Notifications** *(1–2 h)* — channels ("Timer running" low, "Timer finished" high + sound), `POST_NOTIFICATIONS` prompt, ongoing chronometer countdown notification, "Start next step" / "Dismiss" actions.
- ☐ **M14 — Exact alarms + persistence** *(2–3 h)* — `setAlarmClock`, the `SCHEDULE_EXACT_ALARM` check + onboarding + settings deep-link, the inexact fallback + red banner, running timers saved in Room, rescheduling on app start / boot / permission change.
- ☐ **M15 — Torture testing** *(1–2 h)* — run the checklist below on an emulator **and** a real phone (Samsung/Xiaomi are the strictest about battery).

  ```
  adb shell dumpsys deviceidle force-idle      # simulate Doze
  adb shell dumpsys deviceidle unforce
  adb shell am kill com.hugoapps.labbench      # process death
  adb reboot                                   # alarms must be rescheduled
  ```

  Also check: swipe the app away, deny each permission, 6 parallel timers, a 2-hour timer overnight.

> 🧪 **Gate C:** every timer item in SPEC §9 is checked.

## Phase D — Ship

- ☐ **M16 — Polish pass** *(2–3 h)* — app icon, empty states, font scale 200 %, rotation, TalkBack labels on timer buttons, final copy.
- ☐ **M17 — Release build** *(1–2 h)* — **choose the final applicationId**, upload keystore (back it up in 2 places!), R8, version 1.0.0, a privacy-policy page (e.g. a GitHub Pages one-pager: "collects no data").
- ☐ **M18 — Play Console** *(2 h + waiting)* — developer account (US\$25 one-time), store listing, Data safety ("no data collected"), content rating, internal testing → **closed test with 18–20 testers** (at least 12 must stay opted in for 14 consecutive days, and actually use it).
- ☐ **M19 — Closed-test period (14 days)** — fix tester bug reports only. **→ Start the Roblox project (`../roblox-genetics/ROADMAP.md` M0–M4) in parallel.**
- ☐ **M20 — Production** — apply for production access, publish 1.0.0, and post the GitHub repo + Play link in your CV.

---

## After 1.0

Pick the **one** most-requested item from `BACKLOG.md` (the default candidate is *V1.1 — Sequence toolkit*), write its mini-spec into `SPEC.md`, and add new milestones here.
