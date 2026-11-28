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

## M2: Simulation Harness, Baseline Bots, & Statistical Verification

- **Optional `startingSeat` on `LudoEngine`:** Added `startingSeat: Int = 0` to `LudoEngine`'s constructor so `--rotate-seats` can rotate both bot-to-seat assignment (`botShift = gameIndex % seats`) and the starting seat (`startingSeat = (gameIndex + gameIndex / seats) % seats`) evenly without altering `SaveState` or breaking M1 call sites.
- **Greedy baseline tie-breaking:** `GreedyBot` ranks legal moves by `capture (sum of captured victim steps) > finish > exit > advance lead token (max fromSteps) > lowest token id`, ignoring safe squares (start and star) for captures.
- **Dice statistical verification (Section 7):** `DiceStatisticalTest` passes across 6 fixed seeds (`1, 42, 123456789, -987654321, 0x5EEDBEEF, 0`): 1,000,000-roll goodness-of-fit chi-square `<= 20.5` (5 df) and 500,000 non-overlapping pair independence chi-square `<= 52.6` (25 df), plus determinism and mid-game `save()`/`restore()` future-roll equivalence in both `AwaitingRoll` and `AwaitingMove`.
- **10,000-game invariant & symmetry baseline (`--seed 1`, `--assert-invariants`):** Zero invariant violations (I1–I9) and zero `--max-turns` (10,000) exceedances across all 7 `(arms, seats)` configurations (`4/2, 4/3, 4/4, 5/2, 5/3, 5/4, 5/5`) with `greedy` bots:
  - **4 arms / 2 seats (rotated):** `seat[0]=50.06%`, `seat[1]=49.94%`, `maxDev=0.06% <= 1.75%` (**PASS**), `avgTurns=138.74`, `avgCaptures=3.06`, `7,951.3 games/sec`. Unrotated first-mover advantage: `+1.16 pp` (`seat[0]=51.16%`, `8,104.1 games/sec`).
  - **4 arms / 3 seats (rotated):** `avgTurns=227.46`, `avgCaptures=10.72`, `4,493.3 games/sec` (`0` violations).
  - **4 arms / 4 seats (rotated):** `seat[0]=25.04%`, `seat[1]=24.99%`, `seat[2]=24.67%`, `seat[3]=25.30%`, `maxDev=0.33% <= 1.52%` (**PASS**), `avgTurns=342.87`, `avgCaptures=23.95`, `2,608.8 games/sec`. Unrotated first-mover advantage: `-0.22 pp` (`seat[0]=24.78%`, `2,596.0 games/sec`).
  - **5 arms / 2 seats (rotated):** `avgTurns=166.71`, `avgCaptures=3.15`, `6,984.4 games/sec` (`0` violations).
  - **5 arms / 3 seats (rotated):** `avgTurns=278.52`, `avgCaptures=11.53`, `3,646.5 games/sec` (`0` violations).
  - **5 arms / 4 seats (rotated):** `avgTurns=422.25`, `avgCaptures=26.63`, `2,136.4 games/sec` (`0` violations).
  - **5 arms / 5 seats (rotated):** `seat[0]=20.18%`, `seat[1]=20.21%`, `seat[2]=19.82%`, `seat[3]=19.87%`, `seat[4]=19.92%`, `maxDev=0.21% <= 1.40%` (**PASS**), `avgTurns=612.62`, `avgCaptures=50.26`, `1,417.5 games/sec`. Unrotated first-mover advantage: `-0.01 pp` (`seat[0]=19.99%`, `1,462.3 games/sec`).
  - **Greedy vs 3 Random (4 arms / 4 seats, rotated, `G=10,000`):** `greedy` won `72.01%` (95% CI `[71.12%, 72.88%]`), `avgTurns=296.38`, `avgCaptures=18.28`, `3,350.5 games/sec`, `0` violations.
- **Turn counting convention:** `:sim` counts a turn as one seat visit (`1 + count(TurnPassed)`), with an additional per-turn roll cap (`rollsInCurrentTurn >= maxTurns`) so infinite bonus-roll or yard-attempt loops are also caught.

## M3: 4-Arm Compose Board UI & Pass and Play (2–4 Players)

- **`BoardGeometry` abstraction:** `ludo.app.ui.board.BoardGeometry` exposes polygon/quad and center lookups for loop squares, home columns, yards, and finish wedges so the Canvas renderer shares one geometry-driven code path; `FourArmBoardGeometry` implements the `15 x 15` grid from `docs/BOARD.md` Section 3, and `createBoardGeometry(5, ...)` throws `UnsupportedOperationException` until M6.
- **Tap resolution defaults (`resolveTap`):** Uses `DEFAULT_TOUCH_RADIUS_DP = 28f` (`>= 24 dp`) and `DISAMBIGUATION_DELTA_DP = 8f`. Candidates with identical `steps` are deduplicated as interchangeable, anchored at the nearest candidate's square when two or more distinct-`steps` candidates are within `8 dp`.
- **Color-blind-safe palette & markers:** `LudoColor` uses Okabe-Ito-derived high-contrast fills (`Red #D55E00`, `Green #009E73`, `Gold #E69F00`, `Blue #0072B2`) paired with distinct vector `TokenMarker` emblems (`CIRCLE`, `TRIANGLE`, `DIAMOND`, `SQUARE`) on every token/swatch and TalkBack `customActions` for legal moves.
- **Event queue & fast-forward:** `GameViewModel` runs `LudoEngine` calls under `engineDispatcher` (`Dispatchers.Default`) and consumes `List<GameEvent>` sequentially via a single `Channel`-backed coroutine in `viewModelScope`. Input locks during playback; single-legal-move auto-play defaults to ON (`240 ms` normal / `120 ms` fast); `ON_STOP` (`onAppBackgrounded`) or system reduce-motion (`ANIMATOR_DURATION_SCALE == 0`) immediately snaps UI state to the authoritative `GameSnapshot`.
- **Emulator launch verification status:** `android-36` system image and `medium_phone` AVD are present locally, while `emulator -accel-check` exited with code `6` (`Virtualization Enabled In Firmware: No`, so `aehd` service is stopped). On-device launch and visual rendering were verified on a physical Android 16 (API 36) phone (`V2324HA`), clearing the deferred M0 launch check across Home, Pass and Play Setup, Portrait/Landscape GameScreen, Dice roll, and Pause dialog (fixing dark-mode text contrast on `PlayerHudChip`/`ResultsScreen` tint cards and compacting landscape `GameScreen` HUD into 2 columns). Instrumentation via `am instrument` is blocked from launching an activity on Vivo Security Care / background-start policy, while `./gradlew check`, `:app:assembleDebug`, and `:app:compileDebugAndroidTestKotlin` pass.

## M4: AI Tiers, Expectimax Search, & Play vs Bots Mode

- **Pure-Kotlin AI timing (`:engine`):** `HardBot` uses `kotlin.time.TimeSource.Monotonic` (injected for `TestTimeSource` unit tests), keeping `ForbiddenImportsTest`'s `java.*` allow-list empty.
- **Deterministic vs production wall-clock cap:** `HardBot.timeLimitMs` defaults to `Long.MAX_VALUE` in `:sim` and unit tests so `--seed` reproducibility and `--threads` parallel runs are strictly bit-for-bit deterministic, while `:app` configures `HardBot.DEFAULT_APP_TIME_LIMIT_MS = 250L` as a safety fallback to deterministic Medium (`T = 0`). The `20,000`-node cap counts leaf evaluations (both terminal and heuristic leaves).
- **Move deduplication by `steps`:** `Evaluator.deduplicateMovesBySteps` deduplicates equivalent legal moves by `steps` with a deterministic lowest-token-ID tie-break inside `Easy`, `Medium`, and `Hard` bots (and inside Hard's `Medium (T = 0)` opponent model, which includes `moveBonus` to match real Medium play). `GameViewModel` also applies same-`steps` auto-play in Pass and Play whenever all legal moves share identical `steps`.
- **Frozen `AiWeights.DEFAULT`:** Tuned via coordinate search on seeds `1_000_000L..1_000_002L` (1,000 games/seed), setting `riskWeight = 2.0`, `captureBonusBase = 45.0`, `opponentWeight = 2.0`, `easyTemperature = 40.0`, and `mediumTemperature = 6.0` (other weights kept at Section 8.6 baselines), then validated on disjoint `--seed 1` (`docs/AI_RESULTS.md`).
- **`:sim` CLI extensions:** Added `"easy"`, `"medium"`, and `"hard"` bots plus `--assert-symmetry` (Section 9.4.1 assertion on `4/2`, `4/4`, `5/5` with `--rotate-seats`), `--threads <T>` (isolated per-worker bots and `HardSearchStats` reduced in `0 until games` order), and `--benchmark-hard-samples <K>` (seeded mid-game multi-choice position sampler reporting `p50`/`p95`/`p99`/`max` latency and cap-hit rates).
- **Play vs Bots concurrency & M4 save seam:** `GameViewModel` routes state saves through `GameSaveRepository` (backed by `InMemoryGameSaveRepository` in M4, swapped for DataStore in M5) and clears on `GameOver`. `mutate -> persist -> emit` is guarded by a single `engineMutex.withLock` with `withContext(NonCancellable)` nested inside, a `stateVersion` staleness check before mutating, `Channel.UNLIMITED` batches tagged by `matchGeneration`, and bot search on `Dispatchers.Default` whose elapsed time is subtracted from `botMoveDelayMs` (`500 ms` normal / `420 ms` fast).
- **On-device Hard latency check status:** `HardLatencyDeviceTest` (`p99 <= 300 ms` and `capHitRate <= 5%`) is implemented and compiled in `app/src/androidTest`, with physical Android 16 execution pending device attachment (`adb devices -l` showed no attached devices during M4 implementation).
