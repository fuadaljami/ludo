# Ludo Rules (As Implemented in `:engine`)

This document describes the exact game rules implemented by `LudoEngine`, `RulesConfig`, and `BoardSpec` in `:engine`.

## 1. Setup & Seat-to-Arm Assignment

- Supported boards: **4-arm** (`N = 4`, loop length `L = 52`, finish `57`) and **5-arm** (`N = 5`, loop length `L = 65`, finish `70`).
- Supported seat counts: `S` in `2..N`. Seats are numbered `0 .. S-1` in clockwise turn order.
- Each seat owns **4 tokens** with flat IDs `seat * 4 + k` (`k in 0..3`), initialized in the yard (`steps = 0`).
- Default arm assignment spreads seats evenly using exact integer half-up rounding:
  ```
  arm_i = (2 * i * N + S) / (2 * S)
  ```
- Constructor validation requires `N in {4, 5}`, `S in 2..N`, every arm in `0 until N`, and no duplicate arms.

## 2. Configuration (`RulesConfig`)

| Option | Default | Allowed / Meaning |
|---|---|---|
| `exitRolls` | `{6}` | Non-empty subset of `1..6` that allow a token to leave the yard (`steps = 0 -> 1`). |
| `exactFinish` | `true` | If `true`, `steps + roll <= FINISH` is required. If `false`, overshoots clamp to `FINISH`. |
| `bonusOnSix` | `true` | Rolling a `6` grants a bonus roll after the move. |
| `bonusOnCapture` | `true` | Capturing one or more opponent tokens grants a bonus roll. |
| `bonusOnFinish` | `true` | Moving a token onto `FINISH` grants a bonus roll (unless the entire seat just finished under `FULL_RANKING`). |
| `bonusRequiresMove` | `true` | If `true`, rolling a `6` with no legal moves passes the turn (or uses a yard attempt) instead of granting a bonus roll. |
| `threeSixes` | `FORFEIT_TURN` | `FORFEIT_TURN`: rolling a 3rd consecutive `6` in one turn voids that roll and passes the turn. `NONE`: no limit on consecutive `6`s. |
| `yardRollAttempts` | `1` | Rolls allowed per turn (`>= 1`) while **all** 4 tokens of the active seat are in the yard. Common variant: `3`. |
| `blockade` | `OFF` | Only `OFF` is implemented in v1. Own and safe-square stacks never block movement. |
| `endCondition` | `FIRST_FINISHER` | `FIRST_FINISHER`: game ends when one seat finishes all 4 tokens. `FULL_RANKING`: play continues until `S - 1` seats have finished; the remaining seat takes rank `S`. |

## 3. Fixed Movement & Capture Rules

- **Yard (`steps = 0`):** A token may leave the yard iff `roll in exitRolls`. It moves to `steps = 1` (its own `start` square) and emits `TokenLeftYard`.
- **Main loop (`1 .. L - 1`):** Absolute clockwise index is `(start(arm) + steps - 1) mod L`. A token walks `L - 1` loop squares, skipping the square `start(arm) - 1`, then enters its home column at `steps = L`.
- **Home column (`L .. L + 4`):** Private to the seat. Tokens in a home column are never captured and do not affect loop occupancy.
- **Finish (`L + 5`):** Finished tokens stay at `FINISH` and never move again.
- **Safe squares:** Every `start(arm) = 13 * arm` and `star(arm) = 13 * arm + 8` for **all** `N` arms (including unoccupied arms) are safe. Multiple seats may coexist on a safe square without capture.
- **Captures:** Landing on a non-safe loop square (`1 .. L - 1`) captures **all** opponent tokens currently on that absolute square, returning them to `steps = 0` and emitting `TokenCaptured` for each victim.
- **Own tokens:** Multiple tokens of the same seat may share any square without blocking each other.

## 4. Turn State Machine

Game phases: `AwaitingRoll`, `AwaitingMove`, `GameOver`.

### `passTurn()`
1. Reset `consecutiveSixes = 0`.
2. Advance `currentSeat` clockwise to the next unfinished seat.
3. Reset `attemptsLeft = yardRollAttempts`.
4. Clear `pendingRoll = null`, set `phase = AwaitingRoll`, emit `TurnPassed(toSeat)`.

### `roll()` / `rollWith(v)` (valid only in `AwaitingRoll`)
1. Draw `v` (`1..6`) and emit `DiceRolled(seat, v)`.
2. If `v == 6`, increment `consecutiveSixes`; else reset `consecutiveSixes = 0`.
3. If `threeSixes == FORFEIT_TURN` and `consecutiveSixes == 3`: emit `TurnForfeited(seat, THREE_SIXES)`, call `passTurn()`, stop.
4. Compute legal moves for `v`.
5. If no legal moves exist, emit `NoLegalMove(seat)`, then:
   - If `v == 6 && bonusOnSix && !bonusRequiresMove`: emit `BonusRoll(seat, SIX)` and remain in `AwaitingRoll`.
   - Else if all 4 tokens of `seat` are in the yard (`steps == 0`) and `attemptsLeft > 1`: decrement `attemptsLeft` and remain in `AwaitingRoll`.
   - Else call `passTurn()`.
6. Otherwise store `pendingRoll = v` and set `phase = AwaitingMove`.

### `play(move)` (valid only in `AwaitingMove`)
1. Advance token (`TokenLeftYard` from `0 -> 1`, otherwise `TokenMoved`) and clear `pendingRoll = null`.
2. Resolve any captures on non-safe loop squares (`TokenCaptured`).
3. If the token reached `FINISH`: emit `TokenFinished`. If all 4 tokens of `seat` are now at `FINISH`, record `seat` in `finishedSeats` and emit `SeatFinished(seat, rank)`:
   - Under `FIRST_FINISHER`: set `phase = GameOver`, emit `GameOver(winnerSeat)`, stop.
   - Under `FULL_RANKING`: if `S - 1` seats have finished, assign rank `S` to the remaining unfinished seat (`SeatFinished`), set `phase = GameOver`, emit `GameOver(winnerSeat)`, stop. Otherwise call `passTurn()` (no bonus roll is granted to a finished seat) and stop.
4. Check enabled bonus conditions in priority order: `CAPTURE` (`bonusOnCapture && didCapture`) > `FINISH` (`bonusOnFinish && didFinish`) > `SIX` (`bonusOnSix && roll == 6`). If any applies, set `phase = AwaitingRoll`, emit `BonusRoll(seat, reason)` (preserving `consecutiveSixes`).
5. Otherwise call `passTurn()`.

Calling `roll()`, `rollWith()`, or `play()` in `GameOver` (or in the wrong phase) throws `IllegalStateException`.

## 5. Dice Fairness & Persistence

- Dice rolls come from a seeded **SplitMix64** PRNG (`SplitMix64Dice`) using **32-bit unsigned rejection sampling** (`bits < 0xFFFFFFFCu`, mapping `(bits % 6u) + 1`), eliminating modulo bias.
- `SaveState` captures board arms, seat arms, rules, token steps, turn state (`currentSeat`, `phase`, `pendingRoll`, `consecutiveSixes`, `attemptsLeft`, `finishedSeats`), and `diceState`, and validates all engine invariants on `restore()`.
