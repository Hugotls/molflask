# MolFlask — offline wet-lab bench companion (Android)

Status: 🚀 **Code & R8 Release Bundle Complete (M0–M16 done, M17 ready for your keystore).** Package ID: `com.hugoapps.molflask`. See [PLAY_STORE_LAUNCH.md](PLAY_STORE_LAUNCH.md) for signing & Play Console steps.

An offline, glove-friendly Android app for the three daily bench jobs: **making solutions, building master mixes, and timing multi-step protocols.**

| Doc | Purpose |
| --- | --- |
| [SPEC.md](SPEC.md) | Exactly what v1.0 does: formulas, data model, golden tests, alarm design |
| [ROADMAP.md](ROADMAP.md) | 1–3 h milestones from empty repo to Play Store + M15 real-device checklist |
| [BACKLOG.md](BACKLOG.md) | Everything deliberately *not* in v1.0 |
| [AGENTS.md](AGENTS.md) | Project layout, stack, Gradle/JDK 25 CLI commands, and coding rules |
| [BRAINSTORM.md](BRAINSTORM.md) | Original idea dump (reference only) |

**Stack:** Kotlin 2.2.10 · Jetpack Compose + Material 3 · `SQLiteOpenHelper` (DB v2) · `SharedPreferences` · manual DI (`AppContainer`) · enum-state Compose navigation · pure-JVM `:domain` module (48 unit tests).
