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
