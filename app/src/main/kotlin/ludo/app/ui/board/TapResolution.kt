package ludo.app.ui.board

import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot

const val DEFAULT_TOUCH_RADIUS_DP = 28f
const val DISAMBIGUATION_DELTA_DP = 8f
const val EQUIDISTANT_EPSILON_PX = 1e-3f

/**
 * A currently legal token candidate for tap resolution.
 *
 * @property token Flat token id (`seat * 4 + slot`).
 * @property steps Current engine steps (`0..finish`) for interchangeability grouping.
 * @property centerPx Rendered visual center of the token in canvas pixel coordinates.
 */
data class TapCandidate(
    val token: Int,
    val steps: Int,
    val centerPx: Offset,
)

/**
 * Outcome of resolving a board tap against legal token candidates.
 */
sealed interface TapResolution {
    /** No legal token lies within [touchRadiusPx] of the tap point. */
    data object None : TapResolution

    /** Exactly one distinct move was selected (nearest legal token, or interchangeable tie). */
    data class Pick(val token: Int) : TapResolution

    /** Multiple legal tokens with distinct [TapCandidate.steps] are literally equidistant. */
    data class Disambiguate(
        val candidates: List<TapCandidate>,
        val anchorPx: Offset,
    ) : TapResolution
}

/**
 * Pure tap-resolution function.
 *
 * 1. Considers only candidates within [touchRadiusPx].
 * 2. If all matched tokens occupy the same board square (identical [TapCandidate.steps]),
 *    immediately selects the first/nearest one with no popup.
 * 3. If matched tokens are on different squares, immediately selects the single token
 *    closest to [point].
 * 4. Only returns [TapResolution.Disambiguate] when multiple distinct-[TapCandidate.steps]
 *    tokens are literally equidistant from [point] (within [EQUIDISTANT_EPSILON_PX]).
 */
@Suppress("UNUSED_PARAMETER")
fun resolveTap(
    candidates: List<TapCandidate>,
    point: Offset,
    touchRadiusPx: Float = DEFAULT_TOUCH_RADIUS_DP,
    disambiguationDeltaPx: Float = DISAMBIGUATION_DELTA_DP,
): TapResolution {
    if (candidates.isEmpty()) return TapResolution.None

    val withDistances = candidates
        .map { candidate ->
            candidate to hypot(candidate.centerPx.x - point.x, candidate.centerPx.y - point.y)
        }
        .filter { (_, distance) -> distance <= touchRadiusPx }
        .sortedWith(compareBy<Pair<TapCandidate, Float>> { it.second }.thenBy { it.first.token })

    if (withDistances.isEmpty()) return TapResolution.None

    val (nearestCandidate, minDistance) = withDistances.first()

    // If all matched tokens share the same board square (equivalent moves), pick immediately.
    if (withDistances.all { (candidate, _) -> candidate.steps == nearestCandidate.steps }) {
        return TapResolution.Pick(nearestCandidate.token)
    }

    // Only disambiguate when multiple distinct-position tokens are literally equidistant.
    val equidistant = withDistances.filter { (_, distance) ->
        distance - minDistance <= EQUIDISTANT_EPSILON_PX
    }

    val distinctBySteps = LinkedHashMap<Int, TapCandidate>(equidistant.size)
    for ((candidate, _) in equidistant) {
        if (!distinctBySteps.containsKey(candidate.steps)) {
            distinctBySteps[candidate.steps] = candidate
        }
    }

    return if (distinctBySteps.size <= 1) {
        TapResolution.Pick(nearestCandidate.token)
    } else {
        TapResolution.Disambiguate(
            candidates = distinctBySteps.values.toList(),
            anchorPx = nearestCandidate.centerPx,
        )
    }
}
