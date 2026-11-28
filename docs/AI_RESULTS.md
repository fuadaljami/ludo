# Ludo AI Tuning, Validation, & Latency Results (M4)

This document records the frozen M4 evaluator weights, Softmax temperatures, disjoint validation tables, Hard search cap-hit rates, latency benchmarks, and Section 8.5 approximations.

---

## 1. Frozen Weights & Temperatures (`AiWeights.DEFAULT`)

Tuning was performed via coordinate search on **tuning seeds** `1_000_000L, 1_000_001L, 1_000_002L` (`1,000` games per seed = `3,000` games per configuration, rotated seats, 4 arms / 4 seats). Validation was run separately on **disjoint** `--seed 1`.

| Parameter | Section 8.6 Start | Frozen M4 Value | Notes |
|---|---|---|---|
| `progress` | `1.0` | `1.0` | Per step out of yard |
| `exit` | `30.0` | `30.0` | Per token with `steps > 0` |
| `finished` | `40.0` | `40.0` | Per token at `FINISH` |
| `safeSquare` | `10.0` | `10.0` | Start and star loop squares (Medium/Hard only) |
| `homeColumn` | `10.0` | `10.0` | Home column squares (Medium/Hard only) |
| `riskWeight` | `1.0` | **`2.0`** | Tuned Medium vs 3 Greedy (`24.57%` -> `29.27%` on tuning seeds) |
| `riskBaseOffset` | `10.0` | `10.0` | Constant `c` in `riskWeight * P_hit * (steps + c)` |
| `captureBonusBase` | `20.0` | **`45.0`** | Easy/Medium 1-ply capture constant (`29.27%` -> `29.53%` vs 3 Greedy on tuning seeds) |
| `captureVictimStepWeight` | `1.5` | `1.5` | Multiplied by captured victim `steps` (Easy/Medium only) |
| `opponentWeight` | `1.0` | **`2.0`** | Tuned Hard vs 3 Medium (`34.17%` at `1.0` -> `37.17%` at `2.0` on tuning seeds) |
| `easyTemperature` | `40.0` | `40.0` | Softmax difficulty knob (Easy beats Random; Medium beats Easy cleanly) |
| `mediumTemperature` | `6.0` | `6.0` | Softmax difficulty knob |
| `WIN` (Hard terminal) | `100000.0` | `100000.0` | Scaled by rank under `FULL_RANKING` |

---

## 2. Disjoint Validation: Rotational Symmetry (Section 9.4.1)

All runs below used `--seed 1`, `G = 10,000`, identical `medium` bots, and `--assert-invariants` (`0` invariant violations and `0` max-turn exceedances across all runs).

### Rotated (`--rotate-seats --assert-symmetry`)

| Layout (`arms/seats`) | Seat Win Rates (`0..S-1`) | Expected (`1/n`) | Max Dev | 9.4.1 Limit | Result | Avg Turns | Avg Captures | Speed (`games/s`) |
|---|---|---|---|---|---|---|---|---|
| `4 / 4` | `26.25%`, `24.93%`, `24.63%`, `24.19%` | `25.00%` | `1.25%` | `1.52%` | **PASS** | `338.96` | `25.21` | `1405.5` |
| `5 / 5` | `19.73%`, `20.24%`, `19.81%`, `20.24%`, `19.98%` | `20.00%` | `0.27%` | `1.40%` | **PASS** | `601.51` | `51.40` | `695.0` |
| `4 / 2` | `50.06%`, `49.94%` | `50.00%` | `0.06%` | `1.75%` | **PASS** | `140.02` | `3.72` | `5102.1` |

### Unrotated First-Mover Advantage (`rotateSeats = false`)

| Layout (`arms/seats`) | Seat 0 Win Rate | Baseline (`1/n`) | First-Mover Advantage | Avg Turns | Avg Captures |
|---|---|---|---|---|---|
| `4 / 4` | `25.54%` | `25.00%` | `+0.54 pp` | `339.48` | `25.29` |
| `5 / 5` | `20.74%` | `20.00%` | `+0.74 pp` | `599.22` | `51.28` |
| `4 / 2` | `51.23%` | `50.00%` | `+1.23 pp` | `139.82` | `3.72` |

### Remaining `(arms, seats)` Coverage (Section 9.4.4, `G = 10,000`, `medium`, rotated, `--seed 1`)

All four remaining configurations (`4/3`, `5/2`, `5/3`, `5/4`) completed with **`0` invariant violations** and **`0` max-turn exceedances**:
- `4 / 3`: `avgTurns = 228.20`, `avgCaptures = 12.09`, `2628.6 games/s`
- `5 / 2`: `avgTurns = 167.70`, `avgCaptures = 3.84`, `4143.7 games/s`
- `5 / 3`: `avgTurns = 278.49`, `avgCaptures = 13.12`, `1859.6 games/s`
- `5 / 4`: `avgTurns = 418.67`, `avgCaptures = 28.55`, `1063.0 games/s`

---

## 3. Disjoint Validation: Tier Separation (Section 9.4.2)

All runs used `--arms 4 --seats 4 --games 10000 --rotate-seats --assert-invariants --seed 1` (`0` invariant violations, `0` max-turn exceedances).

| Matchup | Hero Win Rate (`bot[0]`) | 95% Wilson CI | SE | Margin vs `25.00%` | Opponents (`bot[1..3]`) | Avg Turns | Avg Captures | Status |
|---|---|---|---|---|---|---|---|---|
| **Medium vs 3 Easy** | **69.79%** (`6979/10000`) | `[68.88%, 70.68%]` | `0.46%` | **+97.4 SE** (`+44.79 pp`) | `9.85%`, `10.37%`, `9.99%` | `323.88` | `23.12` | **PASS (> 3 SE)** |
| **Hard vs 3 Medium** | **36.16%** (`3616/10000`) | `[35.22%, 37.11%]` | `0.48%` | **+23.25 SE** (`+11.16 pp`) | `21.18%`, `21.38%`, `21.28%` | `333.67` | `24.27` | **PASS (> 3 SE)** |
| **Hard vs 3 Easy** | **80.93%** (`8093/10000`) | `[80.15%, 81.69%]` | `0.39%` | **+143.4 SE** (`+55.93 pp`) | `6.47%`, `6.07%`, `6.53%` | `304.11` | `21.46` | **Reported** |
| *Easy vs 3 Random* | *36.19%* (`3619/10000`) | `[35.25%, 37.14%]` | *0.48%* | *+23.3 SE* (`+11.19 pp`) | *21.08%*, *21.01%*, *21.72%* | *320.30* | *19.10* | *Sanity check* |
| *Medium vs 3 Greedy* | *29.65%* (`2965/10000`) | `[28.76%, 30.55%]` | *0.46%* | *+10.1 SE* (`+4.65 pp`) | *23.85%*, *23.51%*, *22.99%* | *345.52* | *25.33* | *Sanity check* |

Because `Hard vs 3 Medium` cleared 3 SE at `G = 10,000` by `+23.25 SE` (`36.16%` vs `25.00%`), escalation to `50,000` games was not needed.

---

## 4. Hard Search Cap-Hit Rates & Latency Benchmark

### Cap-Hit Rates in 10,000-Game Validation (`maxLeafNodes = 20,000`, `timeLimitMs = Long.MAX_VALUE` in `:sim`)

| Run | Total Decisions | Searched Decisions (`>= 2` dedup moves) | Node Cap Hits (`>= 20,000` leaves) | Time Cap Hits | Cap-Hit Rate | Avg Leaves / Search | Max Leaves | Max Bonus Depth |
|---|---|---|---|---|---|---|---|---|
| `Hard vs 3 Medium` (`10k`) | `939,836` | `698,106` | `0` | `0` | **`0.0000%`** | `2,201.0` | `18,144` | `1` |
| `Hard vs 3 Easy` (`10k`) | `894,826` | `660,892` | `0` | `0` | **`0.0000%`** | `2,292.8` | `18,144` | `1` |

### Hard Decision Latency on Sampled Mid-Game Positions

Sampled `500` multi-choice (`>= 2` distinct `steps` legal moves) mid-game `AwaitingMove` positions from seeded harness playouts (`--seed 1`, turns `15..280`), warmed up JIT, and measured single-threaded `HardBot` with the `:app` production wall-clock guard (`timeLimitMs = 250L`, `maxLeafNodes = 20,000`):

| Environment | Samples | `p50` | `p95` | `p99` | `max` | Target (`p99`) | Cap Hits | Status |
|---|---|---|---|---|---|---|---|---|
| **Desktop JVM** (`--benchmark-hard-samples 500 --seed 1`) | `500` | `0.592 ms` | `9.418 ms` | **`14.823 ms`** | `23.189 ms` | `<= 100 ms` | `0 (0.00%)` | **PASS** |
| **Physical Android 16 Phone** (`HardLatencyDeviceTest`) | `120` | — | — | — | — | `<= 300 ms` | — | **Pending device attachment** (`adb devices -l` empty during M4 run; test compiled) |

---

## 5. Hard Search Approximations (Section 8.5)

1. **Opponent bonus roll & yard-attempt truncation:** During Step 4 (Opponents), each opponent plays at most one action per roll `1..6`. If an opponent earns a bonus roll (rolling 6, capturing, or finishing a non-final token) or keeps the turn on `NoLegalMove` (extra yard attempts / `bonusRequiresMove = false`), `forcePassTurnForSearch()` advances `currentSeat` to the next unfinished seat so the same opponent is never simulated twice in one round.
2. **Deterministic opponent policy (noise ignored):** Opponents are modelled as deterministic `Medium (T = 0)` players (using `Evaluator` + `moveBonus` over deduplicated legal moves), rather than sampling Softmax noise or solving a worst-case minimax adversary.
3. **Own bonus-roll cutoff = 1:** When Hard's root move earns a bonus roll (`currentSeat == me`), Hard expands 1 chance ply (`1..6`) and optimal deduplicated reply move; if that reply grants a second bonus roll, it stops and evaluates the leaf position directly.
4. **Leaf-node & wall-clock fallback to Medium (`T = 0`):** Search aborts at `20,000` leaf evaluations (`maxLeafNodes`), or `250 ms` wall-clock elapsed in `:app` (`Long.MAX_VALUE` in `:sim` and unit tests to preserve strict `--seed` / `--threads` determinism), falling back to the deterministic Medium (`T = 0`) move.
