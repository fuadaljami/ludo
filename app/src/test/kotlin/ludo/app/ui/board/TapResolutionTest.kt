package ludo.app.ui.board

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TapResolutionTest {

    private val touchRadius = 24f
    private val delta = 8f

    @Test
    fun emptyCandidates_returnsNone() {
        assertEquals(
            TapResolution.None,
            resolveTap(emptyList(), Offset(100f, 100f), touchRadius, delta),
        )
    }

    @Test
    fun tapOutsideTouchRadius_returnsNone() {
        val candidates = listOf(
            TapCandidate(token = 0, steps = 1, centerPx = Offset(100f, 100f)),
        )
        assertEquals(
            TapResolution.None,
            resolveTap(candidates, Offset(125f, 100f), touchRadius, delta),
        )
    }

    @Test
    fun tapWithinTouchRadius_picksSingleCandidate() {
        val candidates = listOf(
            TapCandidate(token = 2, steps = 5, centerPx = Offset(100f, 100f)),
        )
        assertEquals(
            TapResolution.Pick(2),
            resolveTap(candidates, Offset(124f, 100f), touchRadius, delta),
        )
    }

    @Test
    fun distinctStepsClearlySeparated_picksNearestWithoutDisambiguation() {
        val candidates = listOf(
            TapCandidate(token = 0, steps = 4, centerPx = Offset(100f, 100f)),
            TapCandidate(token = 1, steps = 15, centerPx = Offset(120f, 100f)),
        )
        // Tap at x=104 -> dist to token 0 is 4, dist to token 1 is 16 (diff 12 >= 8)
        assertEquals(
            TapResolution.Pick(0),
            resolveTap(candidates, Offset(104f, 100f), touchRadius, delta),
        )
    }

    @Test
    fun identicalStepsEquidistant_areInterchangeableAndDoNotDisambiguate() {
        val candidates = listOf(
            TapCandidate(token = 0, steps = 0, centerPx = Offset(90f, 100f)),
            TapCandidate(token = 1, steps = 0, centerPx = Offset(110f, 100f)),
        )
        // Exact midpoint: both distance 10, diff 0 < 8, but same steps -> picks lowest/nearest
        assertEquals(
            TapResolution.Pick(0),
            resolveTap(candidates, Offset(100f, 100f), touchRadius, delta),
        )
    }

    @Test
    fun distinctStepsNearlyEquidistant_returnsDisambiguateAnchoredAtNearestSquare() {
        val candidates = listOf(
            TapCandidate(token = 0, steps = 5, centerPx = Offset(100f, 100f)),
            TapCandidate(token = 1, steps = 6, centerPx = Offset(124f, 100f)),
        )
        // Tap at x=111 -> dist to t0 is 11, dist to t1 is 13 (diff 2 < 8, both <= 24)
        val result = resolveTap(candidates, Offset(111f, 100f), touchRadius, delta)
        assertTrue(result is TapResolution.Disambiguate)
        val disambiguate = result as TapResolution.Disambiguate
        assertEquals(listOf(0, 1), disambiguate.candidates.map { it.token })
        assertEquals(Offset(100f, 100f), disambiguate.anchorPx)
    }

    @Test
    fun mixedInterchangeableAndDistinctNearTies_deduplicatesSameSteps() {
        val candidates = listOf(
            TapCandidate(token = 0, steps = 10, centerPx = Offset(100f, 100f)),
            TapCandidate(token = 1, steps = 10, centerPx = Offset(104f, 100f)),
            TapCandidate(token = 2, steps = 25, centerPx = Offset(120f, 100f)),
        )
        // Tap at x=108 -> dist to t0=8, t1=4, t2=12 (diff between t1 and t2 is 8? wait: use x=109 -> t1=5, t0=9, t2=11; diff(t2, t1)=6 < 8)
        val result = resolveTap(candidates, Offset(109f, 100f), touchRadius, delta)
        assertTrue(result is TapResolution.Disambiguate)
        val disambiguate = result as TapResolution.Disambiguate
        // t1 (steps=10) is nearest for steps=10, t2 (steps=25) is only representative for steps=25
        assertEquals(listOf(1, 2), disambiguate.candidates.map { it.token })
        assertEquals(Offset(104f, 100f), disambiguate.anchorPx)
    }

    @Test
    fun secondCandidateOutsideTouchRadius_isIgnoredEvenIfCloseToMinDistance() {
        val candidates = listOf(
            TapCandidate(token = 0, steps = 3, centerPx = Offset(100f, 100f)),
            TapCandidate(token = 1, steps = 18, centerPx = Offset(146f, 100f)),
        )
        // Tap at x=121 -> dist to t0=21 (<=24), dist to t1=25 (>24, outside radius!)
        assertEquals(
            TapResolution.Pick(0),
            resolveTap(candidates, Offset(121f, 100f), touchRadius, delta),
        )
    }
}
