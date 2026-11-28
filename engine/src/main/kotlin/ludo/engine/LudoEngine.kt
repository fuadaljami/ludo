package ludo.engine

/**
 * Mutable, fast Ludo rules engine parameterized by board arms and rules configuration.
 *
 * UI and bots observe immutable [GameSnapshot]s and [GameEvent] lists; internal search copies
 * use preallocated buffers via [newSearchCopy] and [copyInto].
 */
class LudoEngine private constructor(
    val board: BoardSpec,
    seatArms: List<Int>,
    val rules: RulesConfig,
    private val dice: DiceSource,
    private val isSearchCopy: Boolean,
    startingSeat: Int = 0,
) {
    constructor(
        board: BoardSpec,
        seatArms: List<Int>,
        rules: RulesConfig,
        dice: DiceSource,
        startingSeat: Int = 0,
    ) : this(board, seatArms, rules, dice, isSearchCopy = false, startingSeat = startingSeat)

    val seatArms: List<Int> = seatArms.toList()
    val seatCount: Int = this.seatArms.size

    private val seatStarts: IntArray
    private val tokens: IntArray = IntArray(4 * seatCount)
    private val finishedSeats: ArrayList<Int> = ArrayList(seatCount)

    var currentSeat: Int = startingSeat
        private set
    var phase: GamePhase = GamePhase.AwaitingRoll
        private set
    var pendingRoll: Int? = null
        private set
    var consecutiveSixes: Int = 0
        private set
    var attemptsLeft: Int = rules.yardRollAttempts
        private set

    init {
        validateSeatArms(board, this.seatArms)
        require(startingSeat in 0 until seatCount) {
            "startingSeat $startingSeat out of range 0 until $seatCount"
        }
        seatStarts = IntArray(seatCount) { seat -> board.start(this.seatArms[seat]) }
    }

    /**
     * Draws a die value from [dice] and applies the roll transition.
     */
    fun roll(): List<GameEvent> {
        check(phase == GamePhase.AwaitingRoll) { "Cannot roll in phase $phase" }
        val value = dice.nextRoll()
        return rollWith(value)
    }

    /**
     * Applies a known die [value] (`1..6`). Used by search, tests, and internally by [roll].
     */
    fun rollWith(value: Int): List<GameEvent> {
        check(phase == GamePhase.AwaitingRoll) { "Cannot rollWith in phase $phase" }
        require(value in 1..6) { "Die roll must be in 1..6, got $value" }

        val events = ArrayList<GameEvent>(4)
        val seat = currentSeat
        events.add(GameEvent.DiceRolled(seat, value))

        consecutiveSixes = if (value == 6) consecutiveSixes + 1 else 0

        if (rules.threeSixes == ThreeSixesPolicy.FORFEIT_TURN && consecutiveSixes == 3) {
            events.add(GameEvent.TurnForfeited(seat, ForfeitReason.THREE_SIXES))
            events.add(passTurn())
            return events
        }

        val moves = computeLegalMoves(seat, value)
        if (moves.isEmpty()) {
            events.add(GameEvent.NoLegalMove(seat))
            if (value == 6 && rules.bonusOnSix && !rules.bonusRequiresMove) {
                events.add(GameEvent.BonusRoll(seat, BonusReason.SIX))
                // Stay in AwaitingRoll for the same seat
            } else if (allTokensInYard(seat) && attemptsLeft > 1) {
                attemptsLeft--
                // Stay in AwaitingRoll for the same seat
            } else {
                events.add(passTurn())
            }
            return events
        }

        pendingRoll = value
        phase = GamePhase.AwaitingMove
        return events
    }

    /**
     * Returns the legal moves for the current seat and [pendingRoll] when in [GamePhase.AwaitingMove],
     * or an empty list otherwise.
     */
    fun legalMoves(): List<Move> {
        val roll = pendingRoll
        if (phase != GamePhase.AwaitingMove || roll == null) return emptyList()
        return computeLegalMoves(currentSeat, roll)
    }

    /**
     * Plays [move] for the current seat and returns all resulting [GameEvent]s.
     */
    fun play(move: Move): List<GameEvent> {
        check(phase == GamePhase.AwaitingMove) { "Cannot play in phase $phase" }
        val roll = pendingRoll ?: error("pendingRoll is null in AwaitingMove")
        val seat = currentSeat
        require(isLegalMove(seat, roll, move.token)) {
            "Illegal move ${move.token} for seat $seat with roll $roll"
        }

        val events = ArrayList<GameEvent>(6)
        val fromSteps = tokens[move.token]
        val toSteps = targetSteps(fromSteps, roll)
        tokens[move.token] = toSteps
        pendingRoll = null

        if (fromSteps == 0) {
            events.add(GameEvent.TokenLeftYard(move.token))
        } else {
            events.add(GameEvent.TokenMoved(move.token, fromSteps, toSteps))
        }

        val didCapture = resolveCaptures(seat, move.token, toSteps, events)
        val didFinish = toSteps == board.finish
        if (didFinish) {
            events.add(GameEvent.TokenFinished(move.token))
            if (countFinishedTokens(seat) == 4) {
                val rank = finishedSeats.size + 1
                finishedSeats.add(seat)
                events.add(GameEvent.SeatFinished(seat, rank))
                when (rules.endCondition) {
                    EndCondition.FIRST_FINISHER -> {
                        phase = GamePhase.GameOver
                        events.add(GameEvent.GameOver(winnerSeat = finishedSeats[0]))
                        return events
                    }
                    EndCondition.FULL_RANKING -> {
                        if (finishedSeats.size >= seatCount - 1) {
                            val lastSeat = firstUnfinishedSeat()
                            val lastRank = finishedSeats.size + 1
                            finishedSeats.add(lastSeat)
                            events.add(GameEvent.SeatFinished(lastSeat, lastRank))
                            phase = GamePhase.GameOver
                            events.add(GameEvent.GameOver(winnerSeat = finishedSeats[0]))
                            return events
                        } else {
                            events.add(passTurn())
                            return events
                        }
                    }
                }
            }
        }

        val bonusReason = selectBonusReason(roll, didCapture, didFinish)
        if (bonusReason != null) {
            phase = GamePhase.AwaitingRoll
            events.add(GameEvent.BonusRoll(seat, bonusReason))
        } else {
            events.add(passTurn())
        }
        return events
    }

    /**
     * Shared turn-passing transition (Section 4.2): resets [consecutiveSixes], advances
     * [currentSeat] to the next unfinished seat, resets [attemptsLeft], clears [pendingRoll],
     * sets [phase] to [GamePhase.AwaitingRoll], and returns [GameEvent.TurnPassed].
     */
    internal fun passTurn(): GameEvent.TurnPassed {
        consecutiveSixes = 0
        currentSeat = nextUnfinishedSeat(currentSeat)
        attemptsLeft = rules.yardRollAttempts
        pendingRoll = null
        phase = GamePhase.AwaitingRoll
        return GameEvent.TurnPassed(currentSeat)
    }

    /**
     * Search-only helper (Section 6.1): truncates remaining bonus rolls or yard attempts and
     * advances to the next unfinished seat. Throws [IllegalStateException] on non-search engines
     * or when [phase] is [GamePhase.GameOver].
     */
    fun forcePassTurnForSearch() {
        check(isSearchCopy) { "forcePassTurnForSearch() is only allowed on search copies" }
        check(phase != GamePhase.GameOver) { "forcePassTurnForSearch() cannot be called when GameOver" }
        passTurn()
    }

    internal fun stepsOf(token: Int): Int = tokens[token]

    internal fun seatStart(seat: Int): Int = seatStarts[seat]

    internal fun finishedSeatsFirstOrNull(): Int? = if (finishedSeats.isEmpty()) null else finishedSeats[0]

    internal fun rankOf(seat: Int): Int {
        for (i in 0 until finishedSeats.size) {
            if (finishedSeats[i] == seat) return i + 1
        }
        return 0
    }

    /** Returns an immutable [GameSnapshot] of the current engine state. */
    fun snapshot(): GameSnapshot {
        val finishedCounts = List(seatCount) { seat -> countFinishedTokens(seat) }
        return GameSnapshot(
            board = board,
            seatArms = seatArms,
            rules = rules,
            tokenSteps = tokens.toList(),
            currentSeat = currentSeat,
            phase = phase,
            pendingRoll = pendingRoll,
            consecutiveSixes = consecutiveSixes,
            attemptsLeft = attemptsLeft,
            finishedSeats = finishedSeats.toList(),
            perSeatFinishedCounts = finishedCounts,
            legalMoves = legalMoves(),
        )
    }

    /** Allocates a search buffer whose dice source throws if called. */
    fun newSearchCopy(): LudoEngine {
        val copy = LudoEngine(board, seatArms, rules, ThrowingSearchDice, isSearchCopy = true)
        copyInto(copy)
        return copy
    }

    /** Overwrites [target]'s mutable state in place without allocating. */
    fun copyInto(target: LudoEngine) {
        require(target.isSearchCopy) { "copyInto target must be a search copy" }
        require(target.board == board && target.seatArms == seatArms && target.rules == rules) {
            "copyInto target configuration does not match source engine"
        }
        tokens.copyInto(target.tokens)
        target.currentSeat = currentSeat
        target.phase = phase
        target.pendingRoll = pendingRoll
        target.consecutiveSixes = consecutiveSixes
        target.attemptsLeft = attemptsLeft
        target.finishedSeats.clear()
        for (i in 0 until finishedSeats.size) {
            target.finishedSeats.add(finishedSeats[i])
        }
    }

    /** Exports plain serializable [SaveState], including pending roll and SplitMix64 state. */
    fun save(): SaveState {
        check(!isSearchCopy) { "Cannot save a search copy" }
        val splitMixDice = dice as? SplitMix64Dice
            ?: throw IllegalStateException("Cannot save engine without SplitMix64Dice")
        return SaveState(
            arms = board.arms,
            seatArms = seatArms.toIntArray(),
            rules = rules,
            tokenSteps = tokens.copyOf(),
            currentSeat = currentSeat,
            phase = phase,
            pendingRoll = pendingRoll,
            consecutiveSixes = consecutiveSixes,
            attemptsLeft = attemptsLeft,
            finishedSeats = finishedSeats.toIntArray(),
            diceState = splitMixDice.state,
        )
    }

    private fun resolveCaptures(
        movingSeat: Int,
        movingToken: Int,
        toSteps: Int,
        events: MutableList<GameEvent>,
    ): Boolean {
        if (toSteps !in 1..board.mainLast) return false
        val absSq = board.absIndex(seatStarts[movingSeat], toSteps)
        if (board.isSafe(absSq)) return false

        var captured = false
        val ownStart = movingSeat * 4
        val ownEnd = ownStart + 4
        for (other in tokens.indices) {
            if (other in ownStart until ownEnd) continue
            val otherSteps = tokens[other]
            if (otherSteps in 1..board.mainLast) {
                val otherSeat = other / 4
                val otherAbs = board.absIndex(seatStarts[otherSeat], otherSteps)
                if (otherAbs == absSq) {
                    tokens[other] = 0
                    captured = true
                    events.add(GameEvent.TokenCaptured(victim = other, by = movingToken, absSquare = absSq))
                }
            }
        }
        return captured
    }

    private fun selectBonusReason(roll: Int, didCapture: Boolean, didFinish: Boolean): BonusReason? =
        when {
            rules.bonusOnCapture && didCapture -> BonusReason.CAPTURE
            rules.bonusOnFinish && didFinish -> BonusReason.FINISH
            rules.bonusOnSix && roll == 6 -> BonusReason.SIX
            else -> null
        }

    private fun computeLegalMoves(seat: Int, roll: Int): List<Move> {
        val startToken = seat * 4
        var result: ArrayList<Move>? = null
        for (k in 0 until 4) {
            val token = startToken + k
            if (isLegalMove(seat, roll, token)) {
                if (result == null) result = ArrayList(4)
                result.add(Move(token))
            }
        }
        return result ?: emptyList()
    }

    private fun isLegalMove(seat: Int, roll: Int, token: Int): Boolean {
        val startToken = seat * 4
        if (token !in startToken until (startToken + 4)) return false
        val s = tokens[token]
        return when {
            s == 0 -> roll in rules.exitRolls
            s < board.finish -> !rules.exactFinish || (s + roll <= board.finish)
            else -> false
        }
    }

    private fun targetSteps(fromSteps: Int, roll: Int): Int {
        if (fromSteps == 0) return 1
        val raw = fromSteps + roll
        return if (raw > board.finish) board.finish else raw
    }

    private fun allTokensInYard(seat: Int): Boolean {
        val base = seat * 4
        return tokens[base] == 0 &&
            tokens[base + 1] == 0 &&
            tokens[base + 2] == 0 &&
            tokens[base + 3] == 0
    }

    private fun countFinishedTokens(seat: Int): Int {
        val base = seat * 4
        var count = 0
        for (k in 0 until 4) {
            if (tokens[base + k] == board.finish) count++
        }
        return count
    }

    private fun nextUnfinishedSeat(fromSeat: Int): Int {
        for (offset in 1..seatCount) {
            val candidate = (fromSeat + offset) % seatCount
            if (!isSeatFinished(candidate)) return candidate
        }
        error("No unfinished seat remaining")
    }

    private fun firstUnfinishedSeat(): Int {
        for (seat in 0 until seatCount) {
            if (!isSeatFinished(seat)) return seat
        }
        error("No unfinished seat remaining")
    }

    private fun isSeatFinished(seat: Int): Boolean {
        for (i in 0 until finishedSeats.size) {
            if (finishedSeats[i] == seat) return true
        }
        return false
    }

    companion object {
        /**
         * Restores an engine from [s] after validating all structural and game invariants.
         * Throws [IllegalArgumentException] if validation fails.
         */
        fun restore(s: SaveState): LudoEngine {
            val board = BoardSpec(s.arms)
            val seatArms = s.seatArms.toList()
            validateFullState(
                board = board,
                seatArms = seatArms,
                rules = s.rules,
                tokenSteps = s.tokenSteps,
                currentSeat = s.currentSeat,
                phase = s.phase,
                pendingRoll = s.pendingRoll,
                consecutiveSixes = s.consecutiveSixes,
                attemptsLeft = s.attemptsLeft,
                finishedSeats = s.finishedSeats,
            )
            val engine = LudoEngine(
                board = board,
                seatArms = seatArms,
                rules = s.rules,
                dice = SplitMix64Dice(s.diceState),
                isSearchCopy = false,
            )
            s.tokenSteps.copyInto(engine.tokens)
            engine.currentSeat = s.currentSeat
            engine.phase = s.phase
            engine.pendingRoll = s.pendingRoll
            engine.consecutiveSixes = s.consecutiveSixes
            engine.attemptsLeft = s.attemptsLeft
            for (seat in s.finishedSeats) {
                engine.finishedSeats.add(seat)
            }
            return engine
        }

        /**
         * Builds a private search engine from [snap] whose dice source throws if called.
         * Throws [IllegalArgumentException] if [snap] fails invariant validation.
         */
        fun fromSnapshotForSearch(snap: GameSnapshot): LudoEngine {
            val tokenArray = snap.tokenSteps.toIntArray()
            val finishedArray = snap.finishedSeats.toIntArray()
            validateFullState(
                board = snap.board,
                seatArms = snap.seatArms,
                rules = snap.rules,
                tokenSteps = tokenArray,
                currentSeat = snap.currentSeat,
                phase = snap.phase,
                pendingRoll = snap.pendingRoll,
                consecutiveSixes = snap.consecutiveSixes,
                attemptsLeft = snap.attemptsLeft,
                finishedSeats = finishedArray,
            )
            val engine = LudoEngine(
                board = snap.board,
                seatArms = snap.seatArms,
                rules = snap.rules,
                dice = ThrowingSearchDice,
                isSearchCopy = true,
            )
            tokenArray.copyInto(engine.tokens)
            engine.currentSeat = snap.currentSeat
            engine.phase = snap.phase
            engine.pendingRoll = snap.pendingRoll
            engine.consecutiveSixes = snap.consecutiveSixes
            engine.attemptsLeft = snap.attemptsLeft
            for (seat in finishedArray) {
                engine.finishedSeats.add(seat)
            }
            return engine
        }

        private fun validateSeatArms(board: BoardSpec, seatArms: List<Int>) {
            require(seatArms.size in 2..board.arms) {
                "Seat count ${seatArms.size} must be in 2..${board.arms}"
            }
            val seen = HashSet<Int>(seatArms.size)
            for (arm in seatArms) {
                require(arm in 0 until board.arms) {
                    "Seat arm $arm out of range 0 until ${board.arms}"
                }
                require(seen.add(arm)) {
                    "Duplicate arm $arm in seatArms $seatArms"
                }
            }
        }

        private fun validateFullState(
            board: BoardSpec,
            seatArms: List<Int>,
            rules: RulesConfig,
            tokenSteps: IntArray,
            currentSeat: Int,
            phase: GamePhase,
            pendingRoll: Int?,
            consecutiveSixes: Int,
            attemptsLeft: Int,
            finishedSeats: IntArray,
        ) {
            validateSeatArms(board, seatArms)
            val seatCount = seatArms.size

            require(rules.exitRolls.isNotEmpty() && rules.exitRolls.all { it in 1..6 }) {
                "Invalid exitRolls: ${rules.exitRolls}"
            }
            require(rules.yardRollAttempts >= 1) {
                "Invalid yardRollAttempts: ${rules.yardRollAttempts}"
            }

            require(tokenSteps.size == 4 * seatCount) {
                "Expected ${4 * seatCount} token steps, got ${tokenSteps.size}"
            }
            for (i in tokenSteps.indices) {
                require(tokenSteps[i] in 0..board.finish) {
                    "Token $i steps ${tokenSteps[i]} out of 0..${board.finish}"
                }
            }

            // Invariant I2: a non-safe loop square holds tokens of at most one seat.
            val loopOccupantSeat = IntArray(board.loop) { -1 }
            for (token in tokenSteps.indices) {
                val steps = tokenSteps[token]
                if (steps in 1..board.mainLast) {
                    val seat = token / 4
                    val absSq = board.absIndex(board.start(seatArms[seat]), steps)
                    if (!board.isSafe(absSq)) {
                        val existing = loopOccupantSeat[absSq]
                        require(existing == -1 || existing == seat) {
                            "Non-safe square $absSq occupied by multiple seats ($existing and $seat)"
                        }
                        loopOccupantSeat[absSq] = seat
                    }
                }
            }

            // Finished seats validation
            val finishedSet = HashSet<Int>(finishedSeats.size)
            for (seat in finishedSeats) {
                require(seat in 0 until seatCount) {
                    "Finished seat $seat out of range 0 until $seatCount"
                }
                require(finishedSet.add(seat)) {
                    "Duplicate finished seat $seat"
                }
            }

            val seatFinishedCount = IntArray(seatCount) { seat ->
                var count = 0
                val base = seat * 4
                for (k in 0 until 4) {
                    if (tokenSteps[base + k] == board.finish) count++
                }
                count
            }

            when (rules.endCondition) {
                EndCondition.FIRST_FINISHER -> {
                    if (phase == GamePhase.GameOver) {
                        require(finishedSeats.size == 1) {
                            "FIRST_FINISHER GameOver must have 1 finished seat, got ${finishedSeats.size}"
                        }
                        val winner = finishedSeats[0]
                        require(seatFinishedCount[winner] == 4) {
                            "Finished seat $winner does not have 4 finished tokens"
                        }
                    } else {
                        require(finishedSeats.isEmpty()) {
                            "Active FIRST_FINISHER game cannot have finished seats"
                        }
                        for (seat in 0 until seatCount) {
                            require(seatFinishedCount[seat] < 4) {
                                "Seat $seat has 4 finished tokens without GameOver"
                            }
                        }
                    }
                }
                EndCondition.FULL_RANKING -> {
                    if (phase == GamePhase.GameOver) {
                        require(finishedSeats.size == seatCount) {
                            "FULL_RANKING GameOver must rank all $seatCount seats, got ${finishedSeats.size}"
                        }
                        for (i in 0 until seatCount - 1) {
                            val seat = finishedSeats[i]
                            require(seatFinishedCount[seat] == 4) {
                                "Ranked finisher $seat does not have 4 finished tokens"
                            }
                        }
                        val lastSeat = finishedSeats[seatCount - 1]
                        require(seatFinishedCount[lastSeat] < 4) {
                            "Last ranked seat $lastSeat should not have 4 finished tokens"
                        }
                    } else {
                        require(finishedSeats.size <= seatCount - 2) {
                            "Active FULL_RANKING game cannot have ${finishedSeats.size} finished seats"
                        }
                        for (seat in 0 until seatCount) {
                            val hasFour = seatFinishedCount[seat] == 4
                            val isRanked = seat in finishedSet
                            require(hasFour == isRanked) {
                                "Seat $seat finished-token status ($hasFour) mismatches finishedSeats ($isRanked)"
                            }
                        }
                    }
                }
            }

            require(currentSeat in 0 until seatCount) {
                "currentSeat $currentSeat out of range 0 until $seatCount"
            }
            if (phase != GamePhase.GameOver) {
                require(currentSeat !in finishedSet) {
                    "Finished seat $currentSeat cannot be currentSeat in phase $phase"
                }
            }

            require(consecutiveSixes >= 0) {
                "consecutiveSixes must be >= 0, got $consecutiveSixes"
            }
            if (rules.threeSixes == ThreeSixesPolicy.FORFEIT_TURN) {
                require(consecutiveSixes <= 2) {
                    "consecutiveSixes $consecutiveSixes exceeds 2 under FORFEIT_TURN"
                }
            }

            require(attemptsLeft in 1..rules.yardRollAttempts) {
                "attemptsLeft $attemptsLeft out of 1..${rules.yardRollAttempts}"
            }

            when (phase) {
                GamePhase.AwaitingRoll, GamePhase.GameOver -> {
                    require(pendingRoll == null) {
                        "pendingRoll must be null in phase $phase, got $pendingRoll"
                    }
                }
                GamePhase.AwaitingMove -> {
                    require(pendingRoll != null && pendingRoll in 1..6) {
                        "pendingRoll must be in 1..6 in AwaitingMove, got $pendingRoll"
                    }
                    if (pendingRoll == 6) {
                        require(consecutiveSixes >= 1) {
                            "consecutiveSixes must be >= 1 when pendingRoll == 6"
                        }
                    } else {
                        require(consecutiveSixes == 0) {
                            "consecutiveSixes must be 0 when pendingRoll == $pendingRoll"
                        }
                    }
                    // Must have at least one legal move in AwaitingMove
                    val base = currentSeat * 4
                    var hasLegal = false
                    for (k in 0 until 4) {
                        val s = tokenSteps[base + k]
                        val legal = when {
                            s == 0 -> pendingRoll in rules.exitRolls
                            s < board.finish -> !rules.exactFinish || (s + pendingRoll <= board.finish)
                            else -> false
                        }
                        if (legal) {
                            hasLegal = true
                            break
                        }
                    }
                    require(hasLegal) {
                        "Phase is AwaitingMove for seat $currentSeat with roll $pendingRoll, but no legal move exists"
                    }
                }
            }
        }
    }
}

private object ThrowingSearchDice : DiceSource {
    override fun nextRoll(): Int {
        throw IllegalStateException("Search engine cannot draw from DiceSource")
    }
}
