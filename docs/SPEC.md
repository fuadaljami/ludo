# Ludo for Android: Engineering Specification

**Version:** 1.3 (frozen for M0)
**Stack:** Kotlin, Jetpack Compose (Canvas), pure-Kotlin engine module
**Target:** Android phones, shipped on Google Play as an App Bundle (.aab)

---

## 0. How to use this document

This spec is written for an autonomous coding agent and for human reviewers.

- Work through the milestones in section 11 in order. Do not start a milestone until the previous milestone's Definition of Done passes.
- Every default in this spec is a decision, not a suggestion. If the spec is silent on something, choose the simplest option consistent with the defaults and record it in `docs/DECISIONS.md` with a one-line reason.
- Never change a rule default, a test threshold or a module boundary silently. If you believe the spec is wrong, keep the specified behavior, write the problem and your proposed change in `docs/DECISIONS.md`, and flag it in your milestone summary.
- Section 14 lists the resolved decisions D1 to D8.
- "MUST" and "MUST NOT" are hard requirements. "SHOULD" means do it unless you record a reason.

---

## 1. Product goals and scope

### 1.1 Game modes

| Mode | Players | Board | Notes |
|---|---|---|---|
| Play vs Bots | 2, 3 or 4 total (1 human plus 1 to 3 bots) | 4 arms | Each bot has its own difficulty: Easy, Medium or Hard |
| Pass and Play (local) | 2 to 5 humans on one device (decision D1) | 4 arms for 2 to 4 players, 5 arms for 5 players | No hand-off screen needed: Ludo has no hidden information |

The engine supports any mix of humans and bots on any board. The v1 UI does **not** expose bots on the 5-arm board and does not offer mixed human and bot games. Both are UI decisions, not engine limits.

### 1.2 Must-have requirements

1. **Unbiased, luck-based pseudorandom dice** with the guarantees in section 7.
2. **An intelligent Hard bot** that wins significantly more often than Medium, which wins significantly more often than Easy (measured by the harness in section 9).
3. **Resume** an interrupted match after the app is killed, without allowing roll reruns.
4. Fully **offline**: no accounts, no network, no ads, no analytics in v1.

### 1.3 Out of scope for v1

Online multiplayer, accounts, ads, in-app purchases, 3D or physics dice, team or partner modes, iOS, rule variants that need extra state (capture-required-to-enter-home, blockades), tablet-specific layouts (the app must still work on tablets).

---

## 2. Decisions already made

1. Kotlin with Jetpack Compose. Board drawn on a Compose `Canvas`. No game engine.
2. The rules engine and all AI live in a **pure Kotlin JVM module** with no Android dependency, so tests and simulations run headless.
3. The engine is **parameterized by the number of board arms** (4 or 5) from day one.
4. Each token is **one integer** (`steps`). Safety, absolute position and finished state are derived, never stored.
5. The engine is **mutable and fast**. The UI only ever sees **immutable snapshots** plus a **list of events**.
6. The engine returns **events** for everything that happens. The UI and sound layers replay events and never diff states.
7. One AI evaluator serves all difficulty tiers. Tiers differ by feature gating, softmax noise and search depth, not by separate engines.
8. Dice come from a **seeded, serializable PRNG owned by the engine** (section 7).

---

## 3. Repository layout

```
ludo/
  settings.gradle.kts
  engine/        Kotlin JVM library. No android.* or androidx.* imports.
    src/main/kotlin/ludo/engine/   board, rules, state, events, dice, serialization-friendly save state
    src/main/kotlin/ludo/ai/       evaluator, bots, expectimax
    src/test/kotlin/               unit, property and golden-scenario tests
  sim/           Kotlin JVM CLI. Depends on :engine. The headless AI-vs-AI harness.
  app/           Android application (Compose). Depends on :engine.
  docs/
    SPEC.md      this file
    RULES.md     human-readable rules as implemented
    BOARD.md     exact square layout and index mapping for both boards
    DECISIONS.md decisions and assumptions made by the agent
    AI_RESULTS.md tuning results and win-rate tables
```

Rules for the modules:

- `:engine` depends only on the Kotlin standard library. Prefer `kotlin.*` APIs over `java.*` (for example `kotlin.math`, `kotlin.collections`) so the module can move to Kotlin Multiplatform later. Add a test that scans `engine/src/main` and fails on `import android.`, `import androidx.` and (outside a short allow-list recorded in `DECISIONS.md`) `import java.`.
- `:engine` MUST NOT do serialization or I/O. It exposes plain data (`SaveState`) that `:app` serializes.
- `:app` MUST NOT contain rules logic. It asks the engine for legal moves and applies moves through the engine.

---

## 4. Rules

### 4.1 RulesConfig and defaults

All rule variation lives in one immutable `RulesConfig`. The defaults below are the v1 rules.

| Field | Default | Meaning |
|---|---|---|
| `exitRolls` | `{6}` | Dice values that release a token from the yard |
| `exactFinish` | `true` | A token needs the exact roll to land on `FINISH`. If `false`, an overshoot finishes the token |
| `bonusOnSix` | `true` | Rolling a 6 grants another roll after the move |
| `bonusOnCapture` | `true` | Capturing a token grants another roll |
| `bonusOnFinish` | `true` | Finishing a token grants another roll |
| `bonusRequiresMove` | `true` | A bonus is granted only if a move was actually played this roll |
| `threeSixes` | `FORFEIT_TURN` | On the third consecutive 6 in one turn, that roll is void: no move is played and the turn passes. Other values: `NONE` |
| `yardRollAttempts` | `1` | Rolls allowed when all of a seat's tokens are in the yard. Common variant: `3` |
| `blockade` | `OFF` | Only `OFF` is implemented in v1. The field exists so the variant can be added later without a refactor |
| `endCondition` | `FIRST_FINISHER` | Game ends when one seat gets all 4 tokens to `FINISH`. Alternative `FULL_RANKING`: play continues until all but one seat have finished, and the last seat takes the last rank |

Fixed rules in v1 (not configurable):

- Tokens on **safe squares** cannot be captured, and tokens of different seats may share a safe square.
- Tokens in a **home column** are never capturable and never block anyone.
- Landing on a non-safe loop square captures **every** opponent token there. (A non-safe loop square can hold tokens of at most one seat, because a token landing on an opponent's token captures it.)
- A seat's own tokens may share any square. They do not block each other.

### 4.2 Turn flow (normative)

State per game: `currentSeat`, `phase` (`AwaitingRoll`, `AwaitingMove`, `GameOver`), `pendingRoll`, `consecutiveSixes`, `attemptsLeft`, and the ordered list of seats that have finished.

**passTurn()** is the single shared transition. Every "pass the turn" below means exactly this, so every path that ends a turn emits the same event and leaves the same state:

1. Set `consecutiveSixes = 0`.
2. Advance `currentSeat` to the next seat in order that has not finished.
3. Set `attemptsLeft = yardRollAttempts`.
4. Set `phase = AwaitingRoll` and emit `TurnPassed(toSeat)`.

**roll():**

1. Draw a value `v` from the dice source and emit `DiceRolled`.
2. If `v == 6`, increment `consecutiveSixes`. Otherwise set it to `0`.
3. If `threeSixes == FORFEIT_TURN` and `consecutiveSixes == 3`: emit `TurnForfeited(THREE_SIXES)` and `passTurn()`. Stop.
4. Compute legal moves for `v`.
5. If there are none, emit `NoLegalMove`. Then:
   - If `v == 6`, `bonusOnSix` is on and `bonusRequiresMove` is off: emit `BonusRoll(SIX)` and stay in `AwaitingRoll` for the same seat.
   - Else if all of the seat's tokens are in the yard and `attemptsLeft > 1`: decrement `attemptsLeft` and stay in `AwaitingRoll` (no `TurnPassed`).
   - Otherwise `passTurn()`.
6. Otherwise set `pendingRoll = v` and `phase = AwaitingMove`.

**play(move):**

1. Move the token. Emit `TokenLeftYard` or `TokenMoved`.
2. If it landed on a non-safe loop square holding opponent tokens, send them to the yard (`steps = 0`) and emit `TokenCaptured` for each.
3. If it reached `FINISH`, emit `TokenFinished`. If the seat now has 4 finished tokens, the seat has finished: emit `SeatFinished(seat, rank)` and apply `endCondition`:
   - `FIRST_FINISHER`: emit `GameOver` and stop.
   - `FULL_RANKING`: if only one seat remains unfinished, give it the last rank (emit `SeatFinished` for it), emit `GameOver` and stop. Otherwise the finished seat takes no more turns and earns no bonus roll: `passTurn()` and stop.
4. The seat earns a bonus roll if any enabled bonus condition applies: rolled a 6 (`bonusOnSix`), captured (`bonusOnCapture`) or finished a token (`bonusOnFinish`). Emit `BonusRoll(reason)` and set `phase = AwaitingRoll` for the same seat. `consecutiveSixes` is not reset here.
5. Otherwise `passTurn()`.

`GameOver(winnerSeat)` names the seat with rank 1. A finished seat never rolls again. `roll()` and `play()` on an engine in `GameOver` throw `IllegalStateException`.

### 4.3 Legal moves

For a token at `steps = s` and roll `r`:

- `s == 0` (yard): legal iff `r` is in `exitRolls`. Result: `steps = 1`.
- `1 <= s < FINISH`: target `t = s + r`. Legal iff `t <= FINISH` (when `exactFinish`). With `exactFinish = false`, a target above `FINISH` is clamped to `FINISH`.
- `s == FINISH`: never legal.

The engine returns the list of legal token moves. A roll with exactly one legal move still requires a `play()` call. Auto-playing it is a UI setting.

---

## 5. Board model

### 5.1 Parameterization

The board is defined by one number: the arm count `N` (4 or 5). Everything else is derived.

| Symbol | Meaning | N = 4 | N = 5 |
|---|---|---|---|
| `L = 13 * N` | Loop squares | 52 | 65 |
| `MAIN_LAST = L - 1` | Last step on the loop | 51 | 64 |
| `HOME_FIRST .. HOME_LAST` | Home-column steps (`L .. L + 4`) | 52 to 56 | 65 to 69 |
| `FINISH = L + 5` | Finished | 57 | 70 |
| `start(arm) = 13 * arm` | Start square (absolute index) | 0, 13, 26, 39 | 0, 13, 26, 39, 52 |
| `star(arm) = 13 * arm + 8` | Star safe square | 8, 21, 34, 47 | 8, 21, 34, 47, 60 |

**Safe squares** are every `start(arm)` and `star(arm)` for **all** `N` arms, whether or not a seat sits on that arm. An empty seat's start square stays safe.

### 5.2 Token position encoding

One `Int` per token, called `steps`:

| `steps` | Meaning |
|---|---|
| `0` | In the yard |
| `1 .. MAIN_LAST` | On the loop |
| `HOME_FIRST .. HOME_LAST` | In the seat's home column (never capturable) |
| `FINISH` | Finished |

For `1 <= steps <= MAIN_LAST`, the absolute loop index is:

```
abs(seatStart, steps) = (seatStart + steps - 1) mod L
```

Consequences to keep in mind:

- `steps = 1` is the seat's own start square.
- A token visits `L - 1` of the `L` loop squares. The square just before its own start square (`seatStart - 1`) is never visited by that seat. It leaves the loop after `MAIN_LAST` and turns into its home column. This matches the standard four-arm board.
- Wrap-around is handled by the `mod L`.
- Absolute indices increase in the direction of play (clockwise).

### 5.3 Seats

Seats are numbered `0 .. S-1` in turn order (clockwise). Each seat sits on one arm. Token ids are `seat * 4 + k` for `k` in `0..3`, so the state array has `4 * S` entries (at most 20).

Default arm assignment spreads seats evenly using exact integer half-up rounding:

```
arm_i = (2 * i * N + S) / (2 * S)   // integer division
```

Do **not** use `kotlin.math.round()`, because it uses ties-to-even rounding (where `round(2.5) == 2.0`, placing seat 1 on arm 2 instead of arm 3 on a 5-arm, 2-seat board).

| Board | Seats | Arms |
|---|---|---|
| 4 arms | 2 | 0, 2 |
| 4 arms | 3 | 0, 1, 3 |
| 4 arms | 4 | 0, 1, 2, 3 |
| 5 arms | 2 | 0, 3 |
| 5 arms | 3 | 0, 2, 3 |
| 5 arms | 4 | 0, 1, 3, 4 |
| 5 arms | 5 | 0, 1, 2, 3, 4 |

### 5.4 The 5-arm board is a custom design

The 4-arm board has a standard layout. The 5-arm board is a custom variant extending the same structure (13 loop squares per arm, 5-square home columns, stars 8 squares after each start). `docs/BOARD.md` MUST document the exact square layout, index mappings, and geometry coordinates for the 4-arm board in M1 and for the 5-arm board **before** M6 UI code is written. See decision D2 in section 14.

---

## 6. Engine design

### 6.1 Core types (sketch)

```kotlin
data class BoardSpec(val arms: Int) {
    init {
        require(arms == 4 || arms == 5) { "Unsupported arm count: $arms" }
    }
    val loop = 13 * arms
    val mainLast = loop - 1
    val homeFirst = loop
    val finish = loop + 5
    fun start(arm: Int) = 13 * arm
    fun isSafe(absIndex: Int): Boolean =
        absIndex % 13 == 0 || absIndex % 13 == 8
}

data class Move(val token: Int)

interface DiceSource { fun nextRoll(): Int }       // returns 1..6

class LudoEngine(
    val board: BoardSpec,
    seatArms: List<Int>,
    val rules: RulesConfig,
    private val dice: DiceSource,
) {
    fun roll(): List<GameEvent>                       // draws from dice, then rollWith()
    fun rollWith(value: Int): List<GameEvent>         // used by search and tests; never by the UI
    fun legalMoves(): List<Move>                      // valid in AwaitingMove
    fun play(move: Move): List<GameEvent>
    fun snapshot(): GameSnapshot                      // immutable, for UI and bots
    fun newSearchCopy(): LudoEngine                   // allocates a search buffer; its dice source throws if called
    fun copyInto(target: LudoEngine)                  // overwrites target's state in place, allocation-free
    fun forcePassTurnForSearch()                      // search-only: truncates remaining bonus rolls/attempts and advances to next unfinished seat
    fun save(): SaveState                             // plain data, includes pending roll and RNG state
    companion object {
        fun restore(s: SaveState): LudoEngine
        fun fromSnapshotForSearch(snap: GameSnapshot): LudoEngine // builds a private search engine whose dice source throws if called
    }
}
```

Notes:

- **Constructor validation:** `BoardSpec` validates `arms in setOf(4, 5)`. `LudoEngine` validates `seatArms.size in 2..board.arms`, every arm in `0 until board.arms`, and no duplicate arms in `seatArms`.
- `isSafe` works because `start = 13 * arm` and `star = 13 * arm + 8`, so safe squares are exactly the indices with remainder 0 or 8 modulo 13.
- Token state is an `IntArray(4 * seats)`: 4 times the **seat count**, not the arm count (at most 20 entries). Besides the token array the engine holds only a few scalars: `currentSeat`, `phase`, `pendingRoll`, `consecutiveSixes`, `attemptsLeft` and the finished-order list.
- **Preallocated search buffers (allocation-free state copying):** Before a search starts, create one buffer per search depth with `newSearchCopy()`. At each node, `copyInto(target)` overwrites the next depth's buffer in place without allocating a `LudoEngine` or `IntArray`. Each buffer's dice source throws if called.
- **Do not implement make/unmake.** Copying at most 20 ints plus a few scalars removes a whole class of rollback bugs (captures, bonus rolls, forfeits, finish ranks).
- **Search-only turn truncation:** `forcePassTurnForSearch()` is permitted only on search copies (it throws `IllegalStateException` if called on a non-search engine or when `phase == GameOver`). It performs the `passTurn()` state transition (resets `consecutiveSixes = 0`, advances `currentSeat` to the next unfinished seat, resets `attemptsLeft`, sets `phase = AwaitingRoll` and clears `pendingRoll`) so Hard's opponent loop stays synchronized when it intentionally ignores opponent bonus rolls or extra yard attempts.
- **Event/list allocations during search:** Standard `rollWith()`, `legalMoves()`, and `play()` return lists and `GameEvent` objects, so search nodes still allocate those unless optimized. Measure latency first against the section 8.5 budget; add event-free search helpers (such as `rollForSearch`, `playForSearch`, and `legalMovesInto`) only if profiling shows allocation overhead is a bottleneck. A per-square occupancy cache is allowed if tests prove it stays in sync after every `copyInto`.

### 6.2 Events

```kotlin
sealed interface GameEvent {
    data class DiceRolled(val seat: Int, val value: Int) : GameEvent
    data class TokenLeftYard(val token: Int) : GameEvent
    data class TokenMoved(val token: Int, val fromSteps: Int, val toSteps: Int) : GameEvent
    data class TokenCaptured(val victim: Int, val by: Int, val absSquare: Int) : GameEvent
    data class TokenFinished(val token: Int) : GameEvent
    data class BonusRoll(val seat: Int, val reason: BonusReason) : GameEvent
    data class NoLegalMove(val seat: Int) : GameEvent
    data class TurnForfeited(val seat: Int, val reason: ForfeitReason) : GameEvent
    data class TurnPassed(val toSeat: Int) : GameEvent
    data class SeatFinished(val seat: Int, val rank: Int) : GameEvent
    data class GameOver(val winnerSeat: Int) : GameEvent
}
```

**Completeness requirement:** replaying the event list on the previous token array MUST reproduce the engine's new token array exactly. This is tested after every move in the harness (invariant I6).

### 6.3 Snapshots

`GameSnapshot` is an immutable data class containing:

- `board: BoardSpec`
- `seatArms: List<Int>`
- `rules: RulesConfig`
- `tokenSteps: List<Int>` (copied)
- `currentSeat: Int`
- `phase: GamePhase`
- `pendingRoll: Int?`
- `consecutiveSixes: Int`
- `attemptsLeft: Int`
- `finishedSeats: List<Int>` (ordered list of seats that have finished)
- `perSeatFinishedCounts: List<Int>`
- `legalMoves: List<Move>`

Including `rules`, `consecutiveSixes`, `attemptsLeft` and `finishedSeats` ensures bots can faithfully reconstruct a private search engine (including third-six forfeit detection and finished-seat skipping) via `LudoEngine.fromSnapshotForSearch(snapshot)` without ever receiving the engine's dice source or RNG state. The UI renders only from snapshots.

### 6.4 Save state

`SaveState` contains only primitives and arrays: board arms, seat arms, rules, token steps, current seat, phase, pending roll, `consecutiveSixes`, `attemptsLeft`, finished-rank list and the dice PRNG state (a `Long`). `:app` serializes it. Restoring MUST validate all invariants (section 9.3) and fail safely (offer a new game) if validation fails.

---

## 7. Dice

The requirement is **unbiased pseudorandom dice with no state-dependent manipulation**, verified by unit and statistical tests.

1. **Uniform and state-independent.** Every roll is drawn uniformly on 1 to 6 from the PRNG with no dependency on earlier rolls, game state, or which seat is rolling. No anti-streak balancing, no catch-up mechanics, no hidden bias.
2. **Same dice for everyone.** Humans and bots use the same `DiceSource`. Bots never see a future roll, the PRNG state or the seed.
3. **Engine decides, UI displays.** The result is drawn first. The dice animation only shows it. The UI MUST NOT roll its own random numbers for the dice.
4. **No modulo bias.** Convert random bits to 1 to 6 with rejection sampling (or an equivalent unbiased method), not `next % 6`.
5. **Serializable PRNG.** Implement a small PRNG with a single `Long` of state (SplitMix64 is suitable) in `:engine` so its state can be saved. Do not use `kotlin.random.Random` for dice, because its state cannot be saved.
6. **Seeding.** In production, `:app` seeds it from system entropy. In tests and the harness, a fixed seed makes every run reproducible.
7. **No save-scumming.** The save state includes the pending roll and the PRNG state, and `:app` MUST await durable persistence via DataStore `updateData()` **before** displaying the rolled value or allowing the next interaction (section 10.5). Killing and resuming the app MUST NOT let a player re-roll.
8. **Separate randomness for bots.** Bot noise (section 8) uses its own PRNG (`BotRng`), never the dice PRNG, so bot choices cannot influence dice.

Tests:

- **Rejection-sampling boundary unit test:** feed scripted raw bit values at and around the rejection cutoff (including the maximum accepted value, the first rejected value, and `0xFFFFFFFF` / unsigned boundary values) to verify exact unbiased mapping and zero off-by-one modulo bias.
- **Chi-square goodness of fit** on 1,000,000 rolls per fixed seed (5 degrees of freedom). Fail if the statistic exceeds 20.5 (p < 0.001). Test at least 5 seeds.
- **Chi-square pair independence test** on **non-overlapping consecutive pairs** `(r_0, r_1), (r_2, r_3), ...` (500,000 non-overlapping pairs from 1,000,000 rolls, 25 degrees of freedom). Fail above 52.6 (p < 0.001). Do not use overlapping pairs, which violate the independence assumption of Pearson's chi-square test.
- **Determinism:** same seed gives the same roll sequence. Different seeds give different sequences.
- **Save and restore** mid-game gives the exact same future rolls.

---

## 8. Bots and AI

### 8.1 Interface

```kotlin
interface Bot {
    fun chooseMove(view: GameSnapshot, roll: Int, legal: List<Move>): Move
}
```

A bot is built with a tier, an `AiWeights` object and its own `BotRng(seed)`. `BotRng` is a SplitMix64 with a single `Long` of state, so it can be saved and restored (section 10.5). It never receives the engine's `DiceSource`. To search, it rebuilds a private engine via `LudoEngine.fromSnapshotForSearch(view)` (whose dice source throws if called), then drives it with `play()`, `rollWith(value)`, and `forcePassTurnForSearch()`.

### 8.2 Evaluator (shared by all tiers)

Keep two things strictly separate, so nothing is counted twice.

**Position evaluation.** `evaluate(state, seat)` is a pure function of the board state from one seat's viewpoint. It has no knowledge of how the state was reached.

| Feature | Description |
|---|---|
| Progress | Sum of `steps` over the seat's tokens |
| Exit | Tokens out of the yard |
| Finished | Tokens at `FINISH` |
| Safety | Token on a safe square, or in a home column |
| Risk | For each exposed token on a non-safe loop square: `P_hit * (steps + c)` (progress that would be lost) |

**Move bonus.** `moveBonus(move)` is a flat bonus for a capturing move: a constant plus a multiple of the victim's `steps`. It exists only for the one-ply tiers (Easy and Medium), which do not look at the opponents' resulting positions.

**Scoring:**

- Easy and Medium: `score(m) = evaluate(after(m), me) + moveBonus(m)`. (`evaluate(before, me)` is the same for every move, so it cancels and is omitted.)
- Hard: leaf value = `evaluate(leaf, me) - opponentWeight * mean(evaluate(leaf, opp) over opponents)`. Hard uses **no** move bonus. A capture is valued automatically because the victim's Progress and Exit drop, and a flat bonus on top would count it twice. `opponentWeight` is tunable (default 1.0). The mean dilutes one opponent's loss across all opponents, so values above 1.0 may help in 3-opponent games. Tune it on the harness.

### 8.3 Danger model (exact, not a constant)

For a token at absolute square `a` (loop, non-safe), and each opponent seat `o`:

- `R_o` = the set of dice values `r` in 1 to 6 for which some token of `o` could legally land on `a` with a roll of `r` (respecting the rules, home columns and exact finish). Tokens in the yard cannot capture, because start squares are safe.
- `P_o = |R_o| / 6`.
- `P_hit = 1 - product over opponents of (1 - P_o)`.

This is the one-roll threat. Chains such as "roll a 6, then roll again" are handled only by Hard's search. Do not hard-code 1/6 or 1/36 constants.

### 8.4 Tiers

| Tier | Features used | Lookahead | Noise (softmax temperature T) |
|---|---|---|---|
| Easy | Progress, exit, capture, finish. **Ignores** safety and risk | 1-ply | High (start T = 40) |
| Medium | All features including exact danger | 1-ply | Low (start T = 6) |
| Hard | All features | Full-round expectimax (8.5) | None (T = 0, argmax) |

Move selection for Easy and Medium: `P(move) proportional to exp(score(move) / T)`. T values are starting points to tune. Easy should look like a weaker, careless player. It should not look like a strong player who sometimes blunders at random.

### 8.5 Hard: full-round (2-ply) expectimax

Terminology: this search covers **one full round**—my move (plus at most one bonus-roll ply) followed by one simulated turn for each unfinished opponent in turn order. Opponents are modelled as non-cooperating Medium players rather than a worst-case adversary.

Constants: `WIN = 100000` (terminal value).

For each legal move `m` for the known roll:

1. Apply `m` on a search buffer (section 6.1).
2. **Terminal check.** If the game is over after this move, return `+WIN` if my seat won and `-WIN` otherwise. Do not expand further. Never call `rollWith()` or `forcePassTurnForSearch()` on a `GameOver` engine.
3. **My bonus roll (cutoff = 1).** If `currentSeat == me`, expand exactly **one** chance ply: for each of my next roll values 1 to 6 (uniform), copy into the next depth buffer and call `rollWith(value)`:
   - **Forfeit (`TurnForfeited`):** the engine already passed the turn to the next seat; proceed to step 4 (Opponents) for this branch.
   - **No legal move (`NoLegalMove`):** if the engine already passed the turn (`currentSeat != me`), proceed to step 4 (Opponents). If `currentSeat == me` (for example under `bonusRequiresMove = false` or `yardRollAttempts > 1`), respect the bonus cutoff of 1: call `forcePassTurnForSearch()` and proceed to step 4 (Opponents).
   - **Legal reply moves:** for each legal reply move, copy into the next buffer, play the reply, and apply the terminal check.
     - If the reply grants **another** bonus roll (`currentSeat == me`), do not expand again (bonus cutoff = 1): evaluate the resulting position directly with the Hard leaf value (section 8.2).
     - Otherwise (`currentSeat != me`), proceed to step 4 (Opponents).
     Keep the maximum value across legal reply moves.
4. **Opponents (one action each, turn-synchronized).** Let `opponents` be the ordered list of unfinished seats other than `me`, starting from the engine's current `currentSeat` and wrapping clockwise back to `me`. For each seat `opp` in `opponents`:
   - Assert `engine.currentSeat == opp`.
   - Take the expectation over `opp`'s roll (6 outcomes, each uniform). For each roll `r` in 1 to 6, copy into the next depth buffer and call `rollWith(r)`:
     - If `TurnForfeited`: the engine already passed the turn; continue to the next opponent in `opponents`.
     - If `NoLegalMove`: if `engine.currentSeat == opp` (extra yard attempts or `bonusRequiresMove = false`), call `forcePassTurnForSearch()`. Continue to the next opponent.
     - Otherwise `opp` plays the **Medium policy's best move (T = 0)**. Apply the terminal check: if `GameOver`, return the terminal value immediately and stop expanding remaining opponents and rolls.
     - If the game is not over and `engine.currentSeat == opp` (because `opp` earned a bonus roll via 6, capture, or finish), call `forcePassTurnForSearch()` so the engine advances to the next unfinished seat before the next opponent iteration.
5. Evaluate the leaf position with the Hard leaf value (section 8.2).
6. Choose the move with the highest expected value.

Approximations (document them in `docs/AI_RESULTS.md`): opponents' bonus rolls are truncated via `forcePassTurnForSearch()`, and opponent noise is ignored. With 3 opponents and no bonus expansion this is at most `6^3 = 216` leaves per candidate. A node cap (default 20,000) triggers a fallback to the Medium choice.

Performance targets:
- Desktop JVM (harness): p99 at most 100 ms.
- Android device/emulator (M4 check): p99 at most 300 ms so turns feel responsive on mid-range mobile CPUs.

Tests required for Hard:

- Search never calls `rollWith()`, `play()`, or `forcePassTurnForSearch()` on a `GameOver` engine (the engine throws, so any such call fails the test).
- Given a position where one legal move finishes the seat's last token, Hard picks it every time.
- Bonus expansion depth never exceeds 1 (assert with a counter in a test build).
- Given `consecutiveSixes == 2` in `GameSnapshot`, Hard's bonus-roll search correctly detects a third-six `TurnForfeited`.
- When my bonus roll produces `NoLegalMove` (both under default rules and under `yardRollAttempts = 3`), search completes cleanly and proceeds to opponents without crashing.
- When an opponent earns a bonus roll during step 4 (roll of 6, capture, or finish), `forcePassTurnForSearch()` advances `currentSeat` to the next unfinished opponent and the search never simulates the same opponent twice in one round.
- A seeded Hard decision is reproducible.

### 8.6 Starting weights (to be tuned)

| Weight | Start value |
|---|---|
| Progress | +1 per step |
| Exit (per token out of the yard) | +30 |
| Finished (per token) | +40 |
| Safe square | +10 |
| Home column | +10 |
| Risk | minus `P_hit * (steps + 10)` |
| Move bonus: capture (Easy and Medium only) | +20 plus 1.5 times the victim's `steps` |
| `opponentWeight` (Hard only) | 1.0 |
| `WIN` terminal value (Hard only) | 100000 |

### 8.7 Tuning procedure

- Tune with the harness (section 9) using coordinate search or random search on the weights and T values.
- Use disjoint seed sets for tuning and for validation. Report validation results only.
- Freeze final weights in `AiWeights.kt` and write the tables in `docs/AI_RESULTS.md`.
- **No cheating, ever.** Hard MUST NOT see future dice, the PRNG state or opponents' bot RNG. Win-rate gains must come from play quality only.

### 8.8 In-app pacing (app layer only)

- Bot decisions run on `Dispatchers.Default`, never on the main thread.
- After the dice animation, wait an artificial 400 to 600 ms before the bot's move is shown. This delay lives in `:app`, never in `:engine` or `:sim`.
- Cancel pending bot work when the game is paused, backgrounded or left.

---

## 9. Simulation harness and acceptance criteria

### 9.1 CLI

```
./gradlew :sim:run --args="--games 10000 --arms 4 --seats 4 --bots hard,medium,medium,medium --rotate-seats --seed 1"
```

Required options: `--games`, `--arms`, `--seats`, `--bots` (per seat), `--seed`, `--rotate-seats` (rotate which seat each bot occupies and which seat starts, evenly across games), `--assert-invariants`, `--max-turns` (default 10,000).

Output: per-bot and per-seat win rates with 95% confidence intervals, average turns per game, average captures per game, games per second, and the number of invariant violations. Exit code is non-zero on any invariant violation, any game exceeding `--max-turns`, or any failed assertion.

### 9.2 Reproducibility

Every run is reproducible from `--seed`. Game `i` derives its dice seed and bot seeds from the run seed and `i`.

### 9.3 Invariants (checked after every roll and play)

| ID | Invariant |
|---|---|
| I1 | Every token's `steps` is in `0..FINISH` |
| I2 | A non-safe loop square holds tokens of at most one seat |
| I3 | Each seat has exactly 4 tokens. Finished tokens stay finished |
| I4 | A token's `steps` never decreases except by capture (reset to 0) |
| I5 | `consecutiveSixes` is at most 2 whenever `threeSixes = FORFEIT_TURN` |
| I6 | Replaying the emitted events on the previous token array reproduces the new token array |
| I7 | Every game terminates before `--max-turns` |
| I8 | Tokens in home columns and at `FINISH` are never captured |
| I9 | A finished seat never rolls or moves again, and nothing is ever called on an engine in `GameOver` |

### 9.4 Statistical acceptance criteria

Let `n` be the number of seats and `G` the number of games.

1. **Rotational symmetry** (4 seats on 4 arms, 5 seats on 5 arms, 2 seats on 4 arms), with identical Medium bots and seat rotation: each seat's win rate satisfies `|rate - 1/n| <= 3.5 * sqrt((1/n)(1 - 1/n) / G)`. With `G = 10,000` and 4 seats that is about 1.5 percentage points. A failure means a board or rules asymmetry bug. Also report the first-mover advantage with rotation turned off. Do not assert that it is zero.
2. **Tier separation**, tested by rotating the tested bot through every seat so seat advantage cancels, `G >= 10,000` each:
   - Medium vs 3 Easy: Medium's win rate exceeds `1/n` by at least 3 standard errors.
   - Hard vs 3 Medium: Hard's win rate exceeds `1/n` by at least 3 standard errors.
   - Hard vs 3 Easy: report only.
   Dice dominate Ludo, so the effect sizes will be modest. Report them with confidence intervals and do not invent targets. If Hard cannot beat Medium significantly after tuning, record that in `docs/AI_RESULTS.md` and flag it. Do not weaken the criterion silently.
3. **Performance:** report games per second. 10,000 four-seat Medium games SHOULD finish within minutes on a laptop.
4. **Config coverage:** run criteria 1 and the invariants on both boards (4 and 5 arms) and on all seat counts 2 to `N`.

---

## 10. Android app

### 10.1 Screens

Home (Play vs Bots, Pass and Play, Resume, Settings), Setup, Game, Pause dialog, Results.

**Setup (Play vs Bots):** total players 2, 3 or 4 (you plus bots), your color, difficulty per bot (Easy, Medium, Hard).
**Setup (Pass and Play):** number of players 2 to 5 (decision D1), optional names, colors. Five players selects the 5-arm board automatically.

### 10.2 Board rendering

- Draw with Compose `Canvas`. Generate square positions from geometry (`BoardGeometry`), not from a fixed bitmap, so the 4-arm and 5-arm boards share one code path.
- `BoardGeometry` maps: loop index to screen position, `(seat, home-column index)` to position, `(seat, yard slot)` to position, and the center finish area.
- Each arm is 3 squares wide and 6 long, with the home column in the middle lane. The 4-arm board is a cross. The 5-arm board is a five-armed star with a pentagonal center.
- **Layout.** Fit the board to the smaller of the available width and height and center it. Put the turn indicator and dice in the remaining space. The layout MUST work at any window size and orientation. Portrait on phones is the design target, but do not rely on a portrait lock, because large-screen devices may ignore orientation locks.
- Tokens sharing a square are drawn offset so every token stays visible.
- **Touch handling (nearest legal token).** Visual cells are small: a 15x15 grid on a phone about 360 dp wide gives cells of roughly 24 dp, and the 5-arm board is similar or smaller. So a 48 dp target per token cannot come from visual size. Instead:
  - On tap, the candidates are **only the currently legal (highlighted) tokens**.
  - Pick the candidate nearest the touch point, if it lies within a touch radius of at least 24 dp of the token's center (tune on device). A tap outside every radius does nothing.
  - Tokens with the same `steps` are interchangeable, so they need no disambiguation: pick either.
  - If two candidates with different `steps` are nearly equidistant (difference under 8 dp), show a small chooser anchored at the tapped square.
  - Implement this as a pure function `resolveTap(candidates, point)` with unit tests, and use it on both boards.
- Highlight movable tokens with a pulsing ring. Buttons, the dice and other controls are at least 48 dp.
- Accessibility: a color-blind-safe palette plus a distinct shape or numeral on each seat's tokens. Content descriptions for tokens and the dice. Respect system font scale and the "reduce motion" setting.

### 10.3 Event player

- A single queue consumes `List<GameEvent>` from the engine.
- Each event maps to an animation, a sound and optionally haptics: dice roll, step-by-step token hop along the path, capture effect, bonus-roll cue, victory.
- The game state in the engine is always the truth. Animations are cosmetic. If the app is backgrounded mid-animation, fast-forward to the current snapshot on return.
- Input is locked while events play. Settings: animation speed (normal, fast), auto-play when only one legal move exists (default on, short delay).

### 10.4 State and threading

- One `ViewModel` per game owns the engine. Compose observes an immutable `StateFlow<GameUiState>`.
- Engine calls and bot decisions are off the main thread. Only snapshots and event lists cross into the UI.

### 10.5 Persistence

- Save with Jetpack DataStore after every roll and every played move (any phase change). Serialize in `:app` (JSON via kotlinx.serialization, or proto DataStore), with a schema version.
- **Write-before-display ordering (no save-scumming):** whenever `engine.roll()` or `engine.play(move)` runs, `:app` MUST suspend and **await completion of DataStore `updateData()`** (which completes only after the updated state, pending roll, and PRNG state are durably written to storage) **before** emitting the resulting events to the UI/animation queue or unlocking the next user interaction. A player MUST NEVER see a rolled dice value that is not already persisted on disk.
- `:engine`'s `SaveState` deliberately holds no UI metadata. `:app` therefore persists an `AppSaveState` wrapper containing:
  - `schemaVersion`
  - the engine `SaveState`
  - the mode (`VS_BOTS` or `PASS_AND_PLAY`)
  - per seat: controller (`Human`, or `Bot` with its difficulty tier), display name and color
  - per bot seat: the `BotRng` state (one `Long`)
- On resume, validate the invariants and check that the seat count in `AppSaveState` matches the engine. On failure, discard the save and tell the user.
- If the app was killed during a bot's pacing delay or search, the saved state is simply `AwaitingRoll` or `AwaitingMove` for that bot's seat. On resume the bot takes that turn again using its restored `BotRng` state. The pending roll comes from the saved state, so nothing is re-rolled.
- **Persistence verification (M5):** explicitly test process termination and resume across four points: right after a dice roll (before move), right after a human move, during a bot decision/pacing delay, and mid-animation.
- Persist settings (sound, haptics, animation speed, auto-play) separately.

### 10.6 Audio and haptics

Sound effects: dice rattle, token hop, capture, bonus roll, victory. Use `SoundPool` for effects. Haptics on dice result and capture. Both can be disabled in settings. All audio and art MUST be self-generated or CC0 and listed in `docs/ASSETS.md` with licenses. Use placeholders until final assets exist.

---

## 11. Milestones and Definition of Done

For every milestone: all earlier checks still pass, `docs/DECISIONS.md` is updated and a commit is made with the message `M<n>: <summary>`.

| # | Milestone | Definition of Done |
|---|---|---|
| M0 | Scaffold | Multi-module Gradle project builds. `./gradlew check` runs. Empty app launches. Forbidden-import test exists. Agent tooling set up: Android CLI installed, `android init` run, `android skills list` reviewed and the skills needed for Compose, Gradle and testing added with `android skills add`. The installed skills are listed in `docs/DECISIONS.md` |
| M1 | Engine core (4 arms, parameterized for N) | `RulesConfig`, `BoardSpec`, `LudoEngine`, events, save and restore, SplitMix64 dice (including rejection-sampling boundary tests). All golden scenarios in section 12 pass. `./gradlew :engine:test` is green. `docs/RULES.md` and `docs/BOARD.md` (4-arm layout) written |
| M2 | Harness and baseline bots | `:sim` CLI works. Random and greedy bots exist. Invariants I1 to I9 hold over 10,000 games on both boards and all seat counts. Symmetry criterion (9.4.1) passes. Dice statistical tests (goodness of fit + non-overlapping pairs) pass |
| M3 | Board UI and Pass and Play (2 to 4) | 4-arm Compose board, `resolveTap` unit tests, event player, dice and hop animations, highlights, setup screen, local play for 2 to 4 humans, a full game playable to the end, no rules logic in `:app` |
| M4 | AI tiers and Vs Bots mode | Easy, Medium and Hard implemented per section 8 (including all Hard search unit tests). Tier-separation criteria (9.4.2) pass or are reported honestly. On-device/emulator Hard latency checked (p99 <= 300 ms). Vs Bots mode for 2, 3 and 4 players with per-bot difficulty. Pacing delay in `:app`. Results in `docs/AI_RESULTS.md` |
| M5 | Polish | Sound, haptics, settings, DataStore resume (with write-before-display verified across roll, move, bot decision, and animation kills), results screen, accessibility items, app icon |
| M6 | 5-arm board and 5-player Pass and Play | Exact 5-arm coordinates documented in `docs/BOARD.md` before UI implementation, `BoardGeometry` for 5 arms, 5-player local game playable to the end, harness criteria pass on 5 arms |
| M7 | Release prep | Section 13 checklist complete. Signed release `.aab` builds from the command line |

Tooling note: Android Studio (stable Rabbit 2 or later) can connect the same agent through its Agent tool window for Compose Previews, emulator control and signed-bundle packaging. This is optional for M0 to M2, which need only Gradle.

---

## 12. Golden test scenarios (engine)

Seat numbers are seat slots. On the 4-arm board with 4 seats, seat 0 starts at absolute index 0 and seat 1 at 13. Each scenario is one or more unit tests with an exact expected event list.

| # | Scenario | Expected |
|---|---|---|
| 1 | Seat 0 yard token, roll 6 | `TokenLeftYard`, `steps = 1`, abs 0, bonus roll |
| 2 | Seat 0 yard token, roll 3, no other tokens | `NoLegalMove`, turn passes |
| 3 | Seat 1 token at `steps = 40`, roll 3 | abs 0 to abs 3 (wrap-around), `steps = 43` |
| 4 | Seat 0 token at `steps = 51` (abs 50), roll 1 | `steps = 52`, enters home column, no loop square |
| 5 | Token at `steps = 55`, roll 2 | `steps = 57`, `TokenFinished`, bonus roll |
| 6 | Token at `steps = 55`, roll 3, `exactFinish = true` | That token has no legal move |
| 7 | Same as 6 with `exactFinish = false` | Move legal, clamps to `FINISH` |
| 8 | Seat 0 lands on abs 5 where seat 1 sits at `steps = 45` | Capture: seat 1 token to `steps = 0`, `TokenCaptured`, bonus roll |
| 9 | Opponent sits on abs 8 (star) | No capture, both tokens coexist |
| 10 | Opponent sits on abs 13 (arm 1 start) in a 2-seat game (arm 1 unused) | No capture: unused arms' start squares stay safe |
| 11 | Token in a home column | Never captured, never counted in loop occupancy |
| 12 | Rolls 6, 6, 6 in one turn (`FORFEIT_TURN`) | Third roll: `TurnForfeited(THREE_SIXES)`, no move, turn passes, counter reset |
| 13 | Rolls 6 then 3 | `consecutiveSixes` resets to 0 on the 3 |
| 14 | Bonus roll chain: capture, then 6, then finish | Seat keeps the turn until no bonus applies |
| 15 | `bonusRequiresMove`: roll 6 with no legal move | Turn passes, no bonus |
| 16 | `yardRollAttempts = 3`, all tokens in yard, no 6 | Three rolls, then the turn passes |
| 17 | Seat has 4 tokens at `FINISH` | `SeatFinished`, then `GameOver` (`FIRST_FINISHER`) |
| 18a | Default rules: turn passes after the last seat in order | Wraps to seat 0 |
| 18b | `FULL_RANKING`, one seat has finished | That seat is skipped on every later turn pass |
| 18c | `FULL_RANKING`, a finishing move would also earn a bonus | No bonus roll: `passTurn()` runs and `TurnPassed` is emitted |
| 18d | `FULL_RANKING`, all but one seat have finished | Last seat gets the last rank (`SeatFinished`), then `GameOver` |
| 18e | `TurnForfeited`, and `NoLegalMove` with no attempts left | Both end with `TurnPassed`, `attemptsLeft` reset, `consecutiveSixes = 0` |
| 18f | `bonusRequiresMove = false`, roll 6 with no legal move | `NoLegalMove`, then `BonusRoll(SIX)`, same seat rolls again |
| 19 | Two own tokens on one square | Allowed, no blocking, both move independently |
| 20 | 5 arms: constants | `L = 65`, `FINISH = 70`, starts 0, 13, 26, 39, 52, stars 8, 21, 34, 47, 60. Arm 4 token at `steps = 14` is on abs 0, since (52 + 14 - 1) mod 65 = 0 |
| 21 | Determinism | Same seed and same bot policy gives an identical event-list hash across runs |
| 22 | Save and restore mid-turn (pending roll) | Same events and same future rolls as an uninterrupted game |
| 23 | Event replay | Replaying events on the previous token array equals the new token array |

---

## 13. Non-functional requirements and release checklist

- **No network permission.** The manifest MUST NOT declare `INTERNET`. No analytics, no ads, no crash-reporting SDKs that send data in v1.
- Declare `android:appCategory="game"` on `<application>` in `AndroidManifest.xml` (exempts games from Android 16 large-screen orientation overrides, while still keeping the responsive layout in section 10.2).
- `minSdk` SHOULD be 24 or higher unless a dependency requires more. Record the choice.
- `targetSdk = 36` (Android 16). Google Play requires new apps and app updates to target API level 36 or higher since 31 August 2026 (checked November 2026). Re-check the requirement at M7, because the required level changes yearly. `compileSdk` MUST be at least `targetSdk`. Large-screen devices may ignore orientation locks at this target, so follow the layout rule in section 10.2.
- Release build: R8 minification enabled, signing configuration read from environment or untracked local properties. **Never commit a keystore or passwords.**
- Test on emulators with at least three aspect ratios (including a small phone and a tall 20:9 phone) and one tablet.
- Store requirements: privacy policy page (state that no data is collected), Data Safety form (no data collected or shared, if still true), content rating questionnaire, store listing text and screenshots, a 512 px icon.
- Dependencies: pin versions. Prefer the AndroidX and Kotlin stack. List every third-party dependency and license in `docs/ASSETS.md`.

---

## 14. Decisions

These replace the earlier open questions. All are defaults that can be changed later in `RulesConfig` or the UI.

| ID | Decision | Status |
|---|---|---|
| D1 | Pass and Play offers 2 to 5 players: 4-arm board for 2 to 4, 5-arm board for 5. Restricting it to 4 and 5 players would be a UI-only change | Resolved |
| D2 | 5-arm board extends the 4-arm structure: `L = 65`, `FINISH = 70`, stars at start + 8, `MAIN_LAST = L - 1`. Every rule and invariant stays identical across both boards | Resolved |
| D3 | Three sixes: `FORFEIT_TURN` is the default. `NONE` is selectable in `RulesConfig` | Resolved |
| D4 | `yardRollAttempts = 1` by default (3 is selectable) | Resolved |
| D5 | The bar for "intelligent" Hard mode is statistically significant separation over Medium (at least 3 standard errors), with effect sizes and confidence intervals reported | Resolved |
| D6 | Bots are not offered on the 5-arm board in v1 UI. The engine supports them | Resolved |
| D7 | Dice use SplitMix64 with rejection sampling. `BotRng` uses the same generator so its state can be saved | Resolved |
| D8 | `FULL_RANKING` ends when all but one seat have finished. The last seat takes the last rank. Finished seats take no further turns and earn no bonus rolls | Resolved |

---

## 15. Verification commands

```
./gradlew check                          # all tests, forbidden-import scan
./gradlew :engine:test                   # engine unit and golden tests
./gradlew :sim:run --args="--games 10000 --arms 4 --seats 4 --bots medium,medium,medium,medium --rotate-seats --assert-invariants --seed 1"
./gradlew :sim:run --args="--games 10000 --arms 5 --seats 5 --bots medium,medium,medium,medium,medium --rotate-seats --assert-invariants --seed 1"
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:bundleRelease             # M7
```

A milestone is done only when its Definition of Done in section 11 is met and the relevant commands above pass. Report results, including failures, in the milestone summary.

---

## 16. Changelog

**1.3** (frozen for M0)

- 5.3: replaced `round(i * N / S)` with exact integer half-up math `(2 * i * N + S) / (2 * S)` to avoid Kotlin's ties-to-even `round()` trap on 5-arm, 2-seat boards.
- 5.4, 11 (M6): required documenting exact 5-arm coordinates in `docs/BOARD.md` before implementing M6 UI.
- 6.1: added `BoardSpec` and `LudoEngine` constructor validation; added search-only `forcePassTurnForSearch()`; scoped allocation-free claims specifically to state copying (`copyInto`) with event-free search helpers deferred to profiling.
- 7: rephrased fairness claim to unbiased pseudorandom dice with no state-dependent manipulation; switched consecutive-pair chi-square test to non-overlapping pairs; added rejection-sampling boundary unit test.
- 7, 10.5, 11 (M5): mandated awaiting durable DataStore `updateData()` persistence before displaying rolls or unlocking input (closes save-scumming race), plus process-kill tests across roll, move, bot decision, and animation.
- 8.5, 11 (M4): clarified full-round expectimax terminology; added explicit `NoLegalMove` handling on my bonus roll; added `forcePassTurnForSearch()` turn synchronization for opponent bonus rolls/yard attempts plus dedicated unit tests; added on-device/emulator Hard latency target (p99 <= 300 ms).

**1.2** (pre-M0 polish)

- 6.1, 6.3, 8.1: added `rules`, `consecutiveSixes`, `attemptsLeft` and `finishedSeats` to `GameSnapshot`, plus `LudoEngine.fromSnapshotForSearch(snap)` so bots accurately reconstruct search engines (including third-six forfeit streaks and finished-seat skipping) without access to the dice PRNG.
- 8.5: added a Hard-mode unit test verifying third-six `TurnForfeited` detection when `consecutiveSixes == 2` in `GameSnapshot`.
- 13: added `android:appCategory="game"` manifest requirement alongside the responsive layout rule.
- 14: marked D1 as Resolved (2 to 5 players for Pass and Play).

**1.1** (final-review patches)

- 4.2: one shared `passTurn()` used by every turn-ending path. `FULL_RANKING` defined. Finished seats take no bonus rolls. The `bonusRequiresMove = false` flow is closed.
- 6.1: per-depth preallocated search buffers (`copyInto`), no make/unmake. State array size stated as 4 times the seat count.
- 8.2, 8.5, 8.6: position evaluation separated from the move bonus, so captures are not double counted. Terminal checks added. Bonus expansion capped at one ply. Forfeits handled in chance nodes. Hard-specific tests added.
- 9.3: invariant I9 (M2 now checks I1 to I9).
- 10.2: nearest-legal-token tap resolution replaces the unachievable 48 dp rule. Layout works in any orientation.
- 10.5: `AppSaveState` wrapper with seat controllers, names, colors and bot RNG states.
- 11: M0 agent tooling setup (Android CLI) and an Android Studio note.
- 12: scenario 18 split into 18a to 18f.
- 13: `targetSdk = 36`.
- 14: open questions resolved as D1 to D8.

**1.0** Initial specification.
