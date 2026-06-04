# ShuttleRun

**An open-source multi-stage fitness test (beep test) trainer for Android & Wear OS — with heart-rate recovery analytics, VO₂max estimation, and training-load management.**

![Platform](https://img.shields.io/badge/platform-Android%20%2B%20Wear%20OS-3ddc84)
![Language](https://img.shields.io/badge/language-Kotlin-7f52ff)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-4285f4)
![License](https://img.shields.io/badge/license-MIT-green)

Most beep-test apps are just a metronome that plays beeps and counts laps. **ShuttleRun goes further:** it pairs an Android phone with a Wear OS watch to capture your heart rate live, then turns a single test into a full performance + recovery picture — estimated VO₂max, post-exercise heart-rate recovery (HRR1), and acute-to-chronic workload ratio (ACWR) so you can train hard *and* avoid overtraining.

The 20 m shuttle run (beep test) is a standard way to measure aerobic fitness, and ShuttleRun works for **anyone** who runs it — athletes, students, and general fitness training alike.

---

## Why it's different

| Typical beep-test apps | ShuttleRun |
|---|---|
| Beeps + lap counter | Beeps + lap counter **+ live HR from your watch** |
| No recovery insight | **HRR1 / HR-recovery analysis** after each run |
| No fitness estimate | **VO₂max estimation** (Léger & Bangsbo Yo-Yo IR1) |
| No load management | **ACWR traffic light** (Gabbett) to flag overtraining risk |
| One protocol | **5 modes:** Léger 20 m · Yo-Yo IR1 · 40 m turn · ladder · free |
| Phone only | **Phone + Wear OS** companion, synced over the Wearable Data Layer |

---

## Features

**Watch (Wear OS)**
- Real-time beep engine with three guidance modes: voice (TTS lap numbers) / vibration / silent
- Live heart-rate via Health Services, with a 3-second moving average and HR-zone display
- Post-run recovery monitor (HRR1 / HRV) — see how fast your heart rate drops
- Battery-aware sensor use (conditional gyroscope, low-battery warning)
- On-watch result & history summary

**Phone (companion)**
- 11-field athlete profile (height, resting/max HR, target level, exam date, injury flags …) with BMI & fat-burn-zone derived cards
- 5-tab report: **Test · Splits · Training · Free · Trends**
- Trends dashboard: D-Day gauge, ACWR traffic light, VO₂max sparkline, coach insights
- Local Room database — your data never leaves the device

**Privacy by design:** no account, no server, no network calls. Everything stays on your phone and watch.

---

## Screenshots

| Watch | Phone | Report |
|---|---|---|
| ![Watch home](docs/screenshots/watch_01_home.png) | ![Phone home](docs/screenshots/phone_01.png) | ![Report](docs/screenshots/reports_4_types-2026-04-18T13-34-34-900Z.png) |

_(More in [`docs/screenshots/`](docs/screenshots/).)_

---

## The science

ShuttleRun's metrics are based on published sports-science protocols, not made-up numbers:

- **Léger 20 m shuttle run test** (Léger et al., 1988) — the classic multi-stage fitness test
- **Yo-Yo Intermittent Recovery Test (IR1)** and its VO₂max formula (Bangsbo et al., 2008)
- **Acute:Chronic Workload Ratio (ACWR)** for injury-risk / load management (Gabbett, 2016)
- **OSTRC** injury classification for the injury-flag fields

See [`docs/RESEARCH-REFERENCES.md`](docs/RESEARCH-REFERENCES.md) for the full reference list.

> ⚠️ ShuttleRun is a training aid, not a medical device. Estimated VO₂max and recovery figures are approximations. Consult a professional before starting intense exercise.

---

## Architecture

```
:app     →  Wear OS watch app   (Wear Compose, Health Services, sensors, beep engine)
:phone   →  Phone companion app (Jetpack Compose, Room DB, 5-tab reports, charts)
:shared  →  Shared data + protocol logic
```

- **Language:** Kotlin · **UI:** Jetpack Compose / Wear Compose · **State:** ViewModel + StateFlow
- **DB:** Room (phone) · **Charts:** Vico · **Audio:** TTS + pooled `AudioTrack` beep generator
- **Sync:** Wearable Data Layer (settings bundle phone ↔ watch)
- ~16k lines of Kotlin across 95 files

---

## Build & run

Requirements: Android Studio (JDK 17), an Android phone (minSdk 26) and/or a Wear OS watch (minSdk 30).

```bash
# 1. Create local.properties with your SDK path (and signing config if you build release)
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

# 2. Build & test
./gradlew test --no-daemon          # unit tests
./gradlew :phone:assembleDebug      # phone APK
./gradlew :app:assembleDebug        # watch APK
```

> `local.properties`, keystores (`*.jks`) and build artifacts are git-ignored — never commit them.

---

## Audio: the official track is optional

The classic government/federation beep-test recordings are **copyrighted**, so they are **not bundled** in this repository. Instead the app ships a **synthesized, royalty-free beep track** (`shuttle_run_beeps.ogg`) generated from the open timing data in [`ShuttleRunStages.kt`](shared/src/main/kotlin/com/fireengineer/shuttlerun/shared/ShuttleRunStages.kt) (`BEEP_TIMES`). It uses the exact same level timings (standard 20 m MSFT, first beep at 77.28 s, triple-beep on each level change), so **the app runs fully out of the box** — no extra file needed.

**Want to use your own / the official recording instead?** Two ways:

1. **In-app (phone, no rebuild):** on the start screen, pick any audio file (`.mp3` / `.m4a` / `.ogg`). The phone plays it and the watch syncs to it.
2. **Bundle it (rebuild):** drop your file at **both** paths below, then rebuild. The app auto-detects it (`getIdentifier("shuttle_run_official", …)`) and prefers it over the synthesized track:

   ```
   app/src/main/res/raw/shuttle_run_official.mp3      # watch module
   phone/src/main/res/raw/shuttle_run_official.mp3    # phone module
   ```

   > These paths are **git-ignored** (`**/res/raw/shuttle_run_official.*`) so a copyrighted file you add never gets committed. If absent, the synthesized `shuttle_run_beeps.ogg` is used automatically.

⏱️ **Timing contract:** whatever file you supply, the sync logic expects the **first shuttle beep at 77.28 s** (the standard preamble) with subsequent beeps following the `BEEP_TIMES` schedule. A recording with a different preamble will be out of sync — adjust `AUDIO_PREAMBLE_S` / `BEEP_TIMES` if yours differs.

---

## Roadmap

- [ ] Ghost mode UI (race your previous session — engine exists, UI pending)
- [ ] First-run onboarding
- [ ] Full trend dashboard (VO₂max / recovery / deceleration charts)
- [ ] Auto-backup
- [ ] Full i18n (English default + others)
- [ ] Play Store release · Garmin Connect IQ data share

---

## Contributing

Issues and pull requests are welcome — bug reports, new test protocols, translations, and Wear OS improvements especially. Please keep `build/`, `local.properties`, and any keystore out of commits.

## License

[MIT](LICENSE) © 2026 syj706

If ShuttleRun helps your training, a ⭐ is appreciated.
