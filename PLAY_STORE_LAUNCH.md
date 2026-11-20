# Play Store Launch Guide — LabBench (M17–M20)

> Before your **first** Play Console upload, double-check `applicationId` in `LabBench/app/build.gradle.kts` (`com.hugoapps.labbench`). **It can never be changed once uploaded.**

---

## 1. Generate Your Upload Keystore (Once — Back It Up in 2 Places!)

Run this in PowerShell inside `C:\HugoAPPs\android-lab-app\LabBench`:

```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v `
  -keystore labbench-upload.jks `
  -keyalg RSA -keysize 2048 -validity 10000 `
  -alias labbench
```

1. Copy `labbench-upload.jks` to an encrypted cloud folder / USB drive (if you lose it, you have to request a Play App Signing key reset).
2. Copy `keystore.properties.example` to `keystore.properties` and fill in your passwords. (Both `*.jks` and `keystore.properties` are already in `.gitignore`.)

---

## 2. Build the Signed Release App Bundle (`.aab`)

```powershell
.\gradlew.bat :domain:test :app:bundleRelease
```

Your uploadable Play Store bundle will be at:
`LabBench\app\build\outputs\bundle\release\app-release.aab`

---

## 3. Publish the Privacy Policy URL (GitHub Pages — Free)

1. Push `C:\HugoAPPs\android-lab-app` to GitHub (private or public; GitHub Pages works free on public repos).
2. Repo **Settings → Pages → Source: Deploy from branch `main`, folder `/docs`**.
3. Your Privacy Policy URL will be:
   `https://<your-github-username>.github.io/<repo-name>/privacy-policy.html`

---

## 4. Play Console Store Listing Copy

- **App Name:** `LabBench — Wet-Lab Toolkit`
- **Category:** `Tools` (or `Education`)
- **Short Description (≤ 80 chars):**
  `Offline wet-lab calculator: molarity, dilutions, master mixes & chained timers.`
- **Full Description:**
  > LabBench is an offline, dark-mode-ready bench companion built for molecular biology and wet-lab workflows. Zero accounts, zero ads, and works in basement labs with no signal.
  >
  > **1. Solution & Dilution Solvers**
  > • Make solutions from powder (m = C · V · MW / purity) — fill any 3 fields to solve the 4th.
  > • Bidirectional C₁V₁ = C₂V₂ stock dilutions with automatic diluent volume and sub-pipetting-floor warnings.
  > • Accepts both dot (0.5) and comma (0,5) decimal input.
  >
  > **2. Master Mix Calculator**
  > • Calculate per-reaction and total master-mix volumes with automatic nuclease-free water and % or +N overage.
  > • Includes editable PCR presets plus full custom template editing saved locally.
  > • Pipetting-floor advisor flags volumes below your threshold (default 0.5 µL) and suggests batch sizing or 1:f working-stock pre-dilutions (never pre-diluting glycerol enzymes).
  >
  > **3. Chained Lab Timers**
  > • Quick timers and saved multi-step sequences with "Wait for me" or "Auto-advance" modes and optional pre-alerts.
  > • Run up to 6 parallel timers with glove-friendly controls, lock-screen "Start next step" actions, and exact-alarm reliability across Doze and device reboots.
  >
  > *Disclaimer: LabBench is a calculation aid. Always double-check critical values against your protocol.*

---

## 5. Play Console Policy & Data Safety Answers

- **Data Safety:** *"Does your app collect or share any of the required user data types?"* → **No.**
- **Ads:** **No, my app does not contain ads.**
- **Exact Alarms:** LabBench uses `SCHEDULE_EXACT_ALARM` (user-granted) rather than `USE_EXACT_ALARM`, so it does not require the alarm-clock exemption declaration.
- **Content Rating:** Complete the IARC questionnaire (no violence, no user-generated content, no social features → Everyone / PEGI 3).

---

## 6. Closed Test (14-Day Wait) & Parallel Roblox Kickoff

1. Create a **Closed testing** track and upload `app-release.aab`.
2. Recruit **18–20 classmates / friends** (aim above 12 so dropouts never reset the 14-day clock) and ask them to open the app, try a calculation, and start a timer several times across the two weeks.
3. **Once the 14-day closed-test countdown starts:** leave the Android app in bug-fix-only mode and jump into **Project #2: Roblox Gene Lab** (`C:\HugoAPPs\roblox-genetics\ROADMAP.md` Milestones M0–M4)!
