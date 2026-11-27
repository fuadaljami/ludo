# Architectural & Engineering Decisions

This file records defaults, assumptions, allow-lists, and tooling choices made during development (see `docs/SPEC.md` section 0).

## M0: Scaffold & Agent Tooling

- **Project location:** Created initially in the default scratch directory (`C:\Users\Fuad\.gemini\antigravity\scratch\ludo`) because no active workspace was open, then moved to `D:\Projects\ludo` per user request.
- **Template & build versions:** Generated `:app` scaffold via `android create empty-activity` (AGP `9.0.1`, Kotlin `2.3.20`, Compose BOM `2026.03.01`, Navigation3 `1.0.1`, `jvmToolchain(17)`).
- **SDK versions:** Set `compileSdk = 36`, `targetSdk = 36` (Android 16), and `minSdk = 24` in `:app` per Section 13 (overriding the template default of 37).
- **Manifest game category:** Added `android:appCategory="game"` on `<application>` in `app/src/main/AndroidManifest.xml` and verified `INTERNET` permission is absent per Section 13.
- **`:engine` `java.*` import allow-list:** Currently empty (`emptySet()` in `ForbiddenImportsTest.kt`). Any future `java.*` import in `engine/src/main` MUST be explicitly approved and recorded here.
- **Agent tooling & installed skills (`android-cli` v1.1.16919734):**
  - `android init` executed (installed `android-cli`).
  - Reviewed `android skills list` and installed via `android skills add`:
    - `android-cli` (default via `android init` — CLI workflows, SDK/emulator/device/preview tooling)
    - `jetpack-compose-performance` (Compose rendering and recomposition optimization)
    - `adaptive` (responsive phone/tablet/foldable Compose layouts per Section 10.2)
    - `edge-to-edge` (Compose system bar/insets handling)
    - `agp-9-upgrade` (AGP 9 / Gradle configuration reference)
    - `testing-setup` (unit and Compose UI testing setup)
- **Emulator launch deferral:** Empty `:app` launch on an Android 36 emulator is deferred until the Android 36 system image download completes (to be verified before M3). `./gradlew check` and `:app:assembleDebug` verify the M0 scaffold in the meantime.

## M1: Core Engine, Dice, & Board Model

- **SplitMix64 32-bit rejection sampling:** `SplitMix64Dice` draws the upper 32 bits of each SplitMix64 `Long` output (`(nextLong() ushr 32).toUInt()`) and rejects values `>= 0xFFFFFFFCu` (`2^32 - (2^32 mod 6)`), mapping `(bits % 6u).toInt() + 1` to `1..6` without modulo or signedness bias.
- **`BonusReason` priority on simultaneous conditions:** When a single `play()` triggers multiple enabled bonus conditions (e.g., rolling a 6 and capturing, or rolling a 6 and finishing a non-final token), one `BonusRoll` event is emitted with priority `CAPTURE > FINISH > SIX`.
- **Non-serializable `DiceSource` on `save()`:** Calling `LudoEngine.save()` requires `SplitMix64Dice` (throws `IllegalStateException` on search copies or test doubles) so `SaveState` never silently persists an invalid PRNG state.
- **Full-ranking `SaveState` validation:** Under `EndCondition.FULL_RANKING` with `GamePhase.GameOver`, `LudoEngine.restore()` validates that the first `seatCount - 1` ranked seats have 4 finished tokens and the final ranked seat has `< 4` finished tokens (matching Section 4.2 / D8).
- **Board orientation & unified geometry:** `docs/BOARD.md` defines Arm 0 at the bottom (`+y` down, clockwise) so Seat 0 sits near the bottom-left in portrait mobile play, and defines one unified `(r_0, u_a, t_a)` coordinate formula shared by both 4-arm and 5-arm boards.
