package ludo.sim

import ludo.engine.GameEvent
import ludo.engine.GamePhase
import ludo.engine.GameSnapshot
import ludo.engine.ThreeSixesPolicy

/**
 * Verifies Section 9.3 invariants I1 through I9 across every roll and play transition.
 */
object InvariantChecker {

    /**
     * Checks invariants I1-I6, I8, and I9 on the transition from [prev] to [curr] producing [events],
     * plus I7 ([turns] < [maxTurns] unless [curr] is [GamePhase.GameOver]).
     *
     * Returns a list of human-readable violation messages (empty if all invariants hold).
     */
    fun checkTransition(
        prev: GameSnapshot,
        curr: GameSnapshot,
        events: List<GameEvent>,
        turns: Int,
        maxTurns: Int,
        isRollAction: Boolean,
    ): List<String> {
        val violations = ArrayList<String>()
        val board = curr.board
        val seatCount = curr.seatArms.size

        // I9 (pre-action): nothing called on GameOver, and finished seat never rolls or moves again
        if (prev.phase == GamePhase.GameOver) {
            violations += "I9: action invoked on engine already in GameOver"
        }
        if (prev.currentSeat in prev.finishedSeats) {
            violations += "I9: finished seat ${prev.currentSeat} was currentSeat in phase ${prev.phase}"
        }
        for (event in events) {
            when (event) {
                is GameEvent.DiceRolled -> {
                    if (event.seat in prev.finishedSeats) {
                        violations += "I9: finished seat ${event.seat} rolled dice"
                    }
                }
                is GameEvent.TokenLeftYard -> {
                    val seat = event.token / 4
                    if (seat in prev.finishedSeats) {
                        violations += "I9: finished seat $seat moved token ${event.token} out of yard"
                    }
                }
                is GameEvent.TokenMoved -> {
                    val seat = event.token / 4
                    if (seat in prev.finishedSeats) {
                        violations += "I9: finished seat $seat moved token ${event.token}"
                    }
                }
                else -> Unit
            }
        }

        // I3 (token count): each seat has exactly 4 tokens
        if (curr.tokenSteps.size != 4 * seatCount) {
            violations += "I3: expected ${4 * seatCount} tokens for $seatCount seats, got ${curr.tokenSteps.size}"
            return violations
        }

        // I1: every token's steps is in 0..FINISH
        for (t in curr.tokenSteps.indices) {
            val s = curr.tokenSteps[t]
            if (s !in 0..board.finish) {
                violations += "I1: token $t has out-of-range steps $s (expected 0..${board.finish})"
            }
        }

        // I2: non-safe loop square holds tokens of at most one seat
        val loopOccupantSeat = IntArray(board.loop) { -1 }
        for (t in curr.tokenSteps.indices) {
            val s = curr.tokenSteps[t]
            if (s in 1..board.mainLast) {
                val seat = t / 4
                val absSq = board.absIndex(board.start(curr.seatArms[seat]), s)
                if (!board.isSafe(absSq)) {
                    val existing = loopOccupantSeat[absSq]
                    if (existing != -1 && existing != seat) {
                        violations += "I2: non-safe loop square $absSq occupied by seats $existing and $seat"
                    } else {
                        loopOccupantSeat[absSq] = seat
                    }
                }
            }
        }

        // I3 (monotonic finish) & I4 (steps never decrease except capture to 0) & I8 (home/finish never captured)
        val capturedVictims = HashSet<Int>()
        for (event in events) {
            if (event is GameEvent.TokenCaptured) {
                capturedVictims += event.victim
            }
        }
        for (t in curr.tokenSteps.indices) {
            val prevSteps = prev.tokenSteps[t]
            val currSteps = curr.tokenSteps[t]
            if (prevSteps == board.finish && currSteps != board.finish) {
                violations += "I3: finished token $t changed steps from $prevSteps to $currSteps"
            }
            if (isRollAction && currSteps != prevSteps) {
                violations += "I4: token $t changed steps ($prevSteps -> $currSteps) during roll()"
            }
            if (currSteps < prevSteps) {
                if (prevSteps >= board.homeFirst) {
                    violations += "I8: token $t in home/finish ($prevSteps) decreased to $currSteps"
                }
                if (currSteps != 0 || t !in capturedVictims) {
                    violations += "I4: token $t decreased ($prevSteps -> $currSteps) without capture reset to 0"
                }
            }
        }

        // I5: consecutiveSixes <= 2 whenever threeSixes == FORFEIT_TURN
        if (curr.rules.threeSixes == ThreeSixesPolicy.FORFEIT_TURN && curr.consecutiveSixes !in 0..2) {
            violations += "I5: consecutiveSixes=${curr.consecutiveSixes} exceeds 2 under FORFEIT_TURN"
        }

        // I6 & I8: replay events on prev token array and verify exact match with curr token array
        val replayed = prev.tokenSteps.toIntArray()
        for (event in events) {
            when (event) {
                is GameEvent.TokenLeftYard -> {
                    val tok = event.token
                    if (tok !in replayed.indices) {
                        violations += "I6: TokenLeftYard invalid token $tok"
                    } else {
                        if (replayed[tok] != 0) {
                            violations += "I6: TokenLeftYard($tok) when prev steps=${replayed[tok]}"
                        }
                        replayed[tok] = 1
                    }
                }
                is GameEvent.TokenMoved -> {
                    val tok = event.token
                    if (tok !in replayed.indices) {
                        violations += "I6: TokenMoved invalid token $tok"
                    } else {
                        if (replayed[tok] != event.fromSteps) {
                            violations += "I6: TokenMoved($tok) expected from=${replayed[tok]}, got ${event.fromSteps}"
                        }
                        replayed[tok] = event.toSteps
                    }
                }
                is GameEvent.TokenCaptured -> {
                    val victim = event.victim
                    if (victim !in replayed.indices) {
                        violations += "I6: TokenCaptured invalid victim $victim"
                    } else {
                        val victimSteps = replayed[victim]
                        if (victimSteps !in 1..board.mainLast) {
                            violations += "I8: TokenCaptured victim $victim had non-loop steps $victimSteps"
                        } else {
                            val expectedAbs = board.absIndex(board.start(prev.seatArms[victim / 4]), victimSteps)
                            if (expectedAbs != event.absSquare) {
                                violations += "I6: TokenCaptured($victim) expected abs=$expectedAbs, got ${event.absSquare}"
                            }
                            if (board.isSafe(event.absSquare)) {
                                violations += "I6: TokenCaptured($victim) on safe square ${event.absSquare}"
                            }
                        }
                        replayed[victim] = 0
                    }
                }
                is GameEvent.TokenFinished -> {
                    val tok = event.token
                    if (tok !in replayed.indices || replayed[tok] != board.finish) {
                        violations += "I6: TokenFinished($tok) when replayed steps=${replayed.getOrNull(tok)}"
                    }
                }
                else -> Unit
            }
        }
        val currArray = curr.tokenSteps.toIntArray()
        if (!replayed.contentEquals(currArray)) {
            violations += "I6: event replay token array ${replayed.toList()} != actual ${curr.tokenSteps}"
        }

        // I7: every game terminates before --max-turns
        if (curr.phase != GamePhase.GameOver && turns >= maxTurns) {
            violations += "I7: game reached maxTurns=$maxTurns without terminating"
        }

        return violations
    }
}
