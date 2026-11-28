package ludo.app.ui.board

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Active per-step hop animation state for a single moving token.
 */
data class TokenHopAnimation(
    val token: Int,
    val fromSteps: Int,
    val toSteps: Int,
    val progress: Float,
)

/**
 * Computed visual placement for a token on the board.
 *
 * @property token Flat token id (`seat * 4 + slot`).
 * @property seat Seat index (`0 until seatCount`).
 * @property arm Board arm (`seatArms[seat]`).
 * @property slot Token slot within the seat (`0..3`).
 * @property steps Logical step value displayed (`0..finish`).
 * @property centerPx Rendered center in canvas pixel coordinates (including stack offsets or hop arc).
 * @property radiusPx Rendered token radius in canvas pixels.
 * @property isLegal Whether this token is a legal move in the current state.
 */
data class RenderedToken(
    val token: Int,
    val seat: Int,
    val arm: Int,
    val slot: Int,
    val steps: Int,
    val centerPx: Offset,
    val radiusPx: Float,
    val isLegal: Boolean,
)

private sealed interface SquareGroupKey {
    data class Loop(val absIndex: Int) : SquareGroupKey
    data class Home(val arm: Int, val steps: Int) : SquareGroupKey
    data class Finish(val arm: Int) : SquareGroupKey
}

/**
 * Computes rendered positions and stack offsets for all tokens given [displayedTokenSteps],
 * [seatArms], [geometry], [legalTokens], and optional [activeHop].
 */
fun computeRenderedTokens(
    geometry: BoardGeometry,
    seatArms: List<Int>,
    displayedTokenSteps: List<Int>,
    legalTokens: Set<Int> = emptySet(),
    activeHop: TokenHopAnimation? = null,
    reduceMotion: Boolean = false,
): List<RenderedToken> {
    val board = geometry.board
    val seatCount = seatArms.size
    require(displayedTokenSteps.size == seatCount * 4) {
        "Expected ${seatCount * 4} tokens, got ${displayedTokenSteps.size}"
    }

    val result = ArrayList<RenderedToken>(displayedTokenSteps.size)
    val sharedGroups = LinkedHashMap<SquareGroupKey, MutableList<Int>>()

    for (token in displayedTokenSteps.indices) {
        val seat = token / 4
        val slot = token % 4
        val arm = seatArms[seat]
        val steps = displayedTokenSteps[token]

        if (activeHop != null && activeHop.token == token) {
            val fromCenter = geometry.tokenCenter(arm, slot, activeHop.fromSteps)
            val toCenter = geometry.tokenCenter(arm, slot, activeHop.toSteps)
            val t = activeHop.progress.coerceIn(0f, 1f)
            val arcLiftPx = if (reduceMotion) 0f else sin(t * PI.toFloat()) * (geometry.cellSizePx * 0.34f)
            val scale = if (reduceMotion) 1f else 1f + 0.16f * sin(t * PI.toFloat())
            val pos = Offset(
                x = fromCenter.x + (toCenter.x - fromCenter.x) * t,
                y = fromCenter.y + (toCenter.y - fromCenter.y) * t - arcLiftPx,
            )
            result.add(
                RenderedToken(
                    token = token,
                    seat = seat,
                    arm = arm,
                    slot = slot,
                    steps = steps,
                    centerPx = pos,
                    radiusPx = geometry.tokenRadiusPx * scale,
                    isLegal = token in legalTokens,
                )
            )
            continue
        }

        when {
            steps == 0 -> {
                result.add(
                    RenderedToken(
                        token = token,
                        seat = seat,
                        arm = arm,
                        slot = slot,
                        steps = steps,
                        centerPx = geometry.yardSlotCenter(arm, slot),
                        radiusPx = geometry.tokenRadiusPx,
                        isLegal = token in legalTokens,
                    )
                )
            }
            steps in 1..board.mainLast -> {
                val absSq = board.absIndex(board.start(arm), steps)
                sharedGroups.getOrPut(SquareGroupKey.Loop(absSq)) { ArrayList(2) }.add(token)
            }
            steps in board.homeFirst..board.homeLast -> {
                sharedGroups.getOrPut(SquareGroupKey.Home(arm, steps)) { ArrayList(2) }.add(token)
            }
            steps == board.finish -> {
                sharedGroups.getOrPut(SquareGroupKey.Finish(arm)) { ArrayList(4) }.add(token)
            }
        }
    }

    for ((key, tokensInSquare) in sharedGroups) {
        val baseCenter = when (key) {
            is SquareGroupKey.Loop -> geometry.loopSquareCenter(key.absIndex)
            is SquareGroupKey.Home -> geometry.homeSquareCenter(key.arm, key.steps - board.homeFirst)
            is SquareGroupKey.Finish -> geometry.finishCenter(key.arm)
        }
        val count = tokensInSquare.size
        val radiusScale = when {
            count <= 1 -> 1f
            count == 2 -> 0.76f
            count == 3 -> 0.66f
            else -> 0.62f
        }
        val spreadRadiusPx = when {
            count <= 1 -> 0f
            count == 2 -> geometry.cellSizePx * 0.23f
            count == 3 -> geometry.cellSizePx * 0.25f
            else -> geometry.cellSizePx * 0.27f
        }
        val startAngle = when {
            count == 2 -> -PI.toFloat() / 5f
            count >= 4 -> -3f * PI.toFloat() / 4f
            else -> -PI.toFloat() / 2f
        }

        for (index in tokensInSquare.indices) {
            val token = tokensInSquare[index]
            val seat = token / 4
            val slot = token % 4
            val arm = seatArms[seat]
            val steps = displayedTokenSteps[token]
            val offset = if (count <= 1) {
                Offset.Zero
            } else {
                val angle = startAngle + (2f * PI.toFloat() * index / count)
                Offset(cos(angle) * spreadRadiusPx, sin(angle) * spreadRadiusPx)
            }
            result.add(
                RenderedToken(
                    token = token,
                    seat = seat,
                    arm = arm,
                    slot = slot,
                    steps = steps,
                    centerPx = baseCenter + offset,
                    radiusPx = geometry.tokenRadiusPx * radiusScale,
                    isLegal = token in legalTokens,
                )
            )
        }
    }

    result.sortBy { it.token }
    return result
}

/**
 * Sorts rendered pawns in painter's order for 2.5D standing pawns:
 * upper rows (`smaller y`) draw first so lower rows (`larger y`) overlap cleanly in front,
 * with any actively hopping pawn always drawn last on top.
 */
fun sortTokensForDrawing(
    tokens: List<RenderedToken>,
    activeHopToken: Int? = null,
): List<RenderedToken> =
    tokens.sortedWith(
        compareBy<RenderedToken> { it.token == activeHopToken }
            .thenBy { it.centerPx.y }
            .thenBy { it.centerPx.x }
            .thenBy { it.isLegal }
            .thenBy { it.token },
    )

/**
 * Extracts tap candidates for currently legal tokens using their rendered centers.
 */
fun List<RenderedToken>.toTapCandidates(): List<TapCandidate> =
    asSequence()
        .filter { it.isLegal }
        .map { TapCandidate(token = it.token, steps = it.steps, centerPx = it.centerPx) }
        .toList()
