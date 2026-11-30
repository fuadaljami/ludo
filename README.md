# Ludo

An offline-first Ludo game for Android built with Jetpack Compose and a custom probabilistic AI engine. No ads, no accounts, and no network permissions.

## Download

Grab the latest signed APK from [Releases](https://github.com/fuadaljami/ludo/releases/latest) (requires Android 7.0 / API 24 or higher).

## The AI Engine

Most mobile Ludo bots rely on random moves or crude heuristics. This project separates game rules (`:engine`), bot evaluation/tournament testing (`:sim`), and UI (`:app`) so the AI can be mathematically modeled and benchmarked across thousands of simulated matches.

- **Three Distinct Tiers:**
  - **Easy** — Relaxed play for casual matches.
  - **Medium** — Solid tactical heuristic play.
  - **Hard** — Probabilistic **1-roll lookahead** search paired with **exact home-column Markov DP** (modeling absorption plateaus, duplicate-slot penalties, and parallel-finish gain), 3-sixes forfeit decay, and truncated opponent bonus-roll credit.
- **Fast & Deterministic:** Benchmarked via `:sim` at **20.46 ms p99** per decision with **0.00% time-cap hits**, outperforming the baseline heuristic Hard bot **54.13% to 45.88%** head-to-head while keeping the APK at ~2.3 MB.

## Features

- **Pass & Play** and **Play vs Bots** (Easy, Medium, and Hard AI)
- **3 Board Themes**, selectable avatar styles, and adjustable animation speed
- **Auto-Save & Resume** so matches survive app restarts and device rotation
- **Sound Effects & Haptics** with quick in-game mute and speed controls
- **Modern Android Support** targeting Android 16 (API 36) with edge-to-edge layout and predictive back

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose, Navigation 3
- **Persistence:** Jetpack DataStore, Kotlinx Serialization
- **Architecture:** Multi-module setup (`:app`, `:engine`, `:sim`) with R8 full-mode minification and resource shrinking
- **Permissions:** `VIBRATE` only (100% offline)

## Building from Source

```bash
# Run unit tests and lint across all modules
./gradlew check

# Build a debug APK
./gradlew :app:assembleDebug

# Build a minified release APK (unsigned unless signing properties are configured)
./gradlew :app:assembleRelease