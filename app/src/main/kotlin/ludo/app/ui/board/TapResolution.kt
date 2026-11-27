package ludo.app.ui.board

import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot

const val DEFAULT_TOUCH_RADIUS_DP = 28f
const val DISAMBIGUATION_DELTA_DP = 8f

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

    /** Multiple legal tokens with distinct [TapCandidate.steps] are nearly equidistant. */
    data class Disambiguate(
        val candidates: List<TapCandidate>,
        val anchorPx: Offset,
    ) : TapResolution
}

/**
 * Pure tap-resolution function (Spec Section 10.2).
 *
 * 1. Considers only candidates within [touchRadiusPx] (must be >= 24 dp in caller's pixels).
 * 2. Picks the nearest candidate if no candidate with a different [TapCandidate.steps]
 *    lies within `minDistance + disambiguationDeltaPx` (8 dp in pixels).
 * 3. Tokens with identical [TapCandidate.steps] are interchangeable and never require
 *    disambiguation against each other.
 * 4. When two or more distinct-`steps` candidates are within [disambiguationDeltaPx] of the
 *    nearest distance, returns [TapResolution.Disambiguate] with one representative per
 *    distinct `steps` anchored at the nearest candidate's square.
 */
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
    val nearTies = withDistances.filter { (_, distance) ->
        distance - minDistance < disambiguationDeltaPx
    }

    // Group interchangeable tokens (same `steps`), preserving nearest representative per distinct `steps`.
    val distinctBySteps = LinkedHashMap<Int, TapCandidate>(nearTies.size)
    for ((candidate, _) in nearTies) {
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
