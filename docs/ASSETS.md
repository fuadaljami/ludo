# Assets, Generators & Third-Party Licenses

All audio, visual art, and icon assets in this repository are either self-generated deterministically offline or written directly in XML/Kotlin. No external binary media or network downloads are used.

## 1. Offline Asset Generator (`tools/GenerateAssets.java`)

- **Author / License:** Self-authored project tool (repository license).
- **Invocation:**
  ```sh
  java tools/GenerateAssets.java
  ```
  Supports `--wav` (audio only) and `--icons` (legacy launcher PNGs only).

### Generated Sound Effects (`app/src/main/res/raw/`, 44.1 kHz 16-bit mono PCM WAV)

| File | Trigger | Duration | Synthesis Method |
|---|---|---|---|
| `dice_rattle.wav` | `GameEvent.DiceRolled` | 340 ms | 7 staggered wooden cup & tabletop clacks with 240–330 Hz wood body resonance + low-pass noise bursts |
| `dice_six.wav` | `GameEvent.DiceRolled` (`value == 6`) | 300 ms | Bright ascending warm chime (G5 -> B5 -> G6) |
| `token_hop.wav` | `TokenLeftYard` & per-step `TokenMoved` | 85 ms | Tactile wooden pawn tap (265 Hz body knock + 580 -> 760 Hz harmonic) |
| `capture.wav` | `GameEvent.TokenCaptured` | 260 ms | Punchy descending swoop (620 -> 115 Hz) + 98 Hz sub-thud impact |
| `pawn_home.wav` | `GameEvent.TokenFinished` | 380 ms | Celebratory C5-E5-G5-C6 ascending chime chord |
| `victory.wav` | `GameEvent.GameOver` | 820 ms | Upbeat major arpeggio fanfare resolving to sustained C6-E6-G6 chord |

### Adaptive App Icon & Legacy Fallbacks

- **Adaptive Vector Layers (`app/src/main/res/`):**
  - `drawable/ic_launcher_background.xml`: Royal Courtyard turquoise layered circles.
  - `drawable/ic_launcher_foreground.xml`: 2D vector Ludo board & center pawn crown strictly inside the 66 dp safe zone (`[21..87]` on the 108 dp viewport).
  - `drawable/ic_launcher_monochrome.xml`: Android 13+ monochrome themed-icon silhouette (`mipmap-anydpi-v33/`).
  - `mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml` and `mipmap-anydpi-v33/ic_launcher.xml`, `ic_launcher_round.xml`.
- **Legacy API 24–25 PNGs (`mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` and `ic_launcher_round.png`):**
  - Rendered deterministically offline via `tools/GenerateAssets.java --icons` (`48`, `72`, `96`, `144`, and `192` px).

## 2. Third-Party Dependencies & Licenses (`gradle/libs.versions.toml`)

| Library | Pinned Version | License | Scope |
|---|---|---|---|
| Android Gradle Plugin (`com.android.application`) | `9.0.1` | Apache License 2.0 | Build |
| Kotlin (`org.jetbrains.kotlin.*` stdlib, JVM, Compose, Serialization) | `2.3.20` | Apache License 2.0 | `:engine`, `:sim`, `:app` |
| AndroidX Core KTX (`androidx.core:core-ktx`) | `1.18.0` | Apache License 2.0 | `:app` |
| AndroidX Activity Compose (`androidx.activity:activity-compose`) | `1.13.0` | Apache License 2.0 | `:app` |
| AndroidX Lifecycle (`lifecycle-runtime-ktx`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose`, `lifecycle-viewmodel-navigation3`) | `2.10.0` | Apache License 2.0 | `:app` |
| AndroidX Compose BOM (`androidx.compose:compose-bom`, `ui`, `material3`, tooling, test) | `2026.03.01` | Apache License 2.0 | `:app` |
| AndroidX Navigation3 (`navigation3-runtime`, `navigation3-ui`) | `1.0.1` | Apache License 2.0 | `:app` |
| AndroidX DataStore (`datastore`, `datastore-preferences`) | `1.1.7` | Apache License 2.0 | `:app` |
| KotlinX Coroutines (`kotlinx-coroutines-test`) | `1.10.2` | Apache License 2.0 | `:app` |
| KotlinX Serialization JSON (`kotlinx-serialization-json`) | `1.7.3` | Apache License 2.0 | `:app` |
| Okio (`com.squareup.okio:okio`) | `3.4.0` | Apache License 2.0 | `:app` |
| JUnit 4 (`junit:junit`) | `4.13.2` | Eclipse Public License 1.0 | Unit tests |
| AndroidX Test (`core`, `runner`, `ext:junit`, `espresso-core`) | `1.7.0` / `1.3.0` / `3.7.0` | Apache License 2.0 | Instrumentation tests |
