# Ludo

An offline-first Ludo game for Android built with Jetpack Compose. No ads, no accounts, and no network permissions.

## Download

Grab the latest signed APK from [Releases](https://github.com/fuadaljami/ludo/releases/latest) (requires Android 7.0 / API 24 or higher).

## Features

- **Pass & Play** and **Play vs Bots** with Easy, Medium, and Hard AI difficulties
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