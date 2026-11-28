package ludo.sim

import java.util.Locale
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    val config = try {
        parseArgs(args)
    } catch (e: IllegalArgumentException) {
        System.err.println("Error: ${e.message}")
        printUsage()
        exitProcess(2)
    }

    val result = try {
        SimulationRunner.run(config)
    } catch (e: Exception) {
        System.err.println("Simulation failed: ${e.message}")
        exitProcess(1)
    }

    printReport(result)
    if (!result.passed) {
        exitProcess(1)
    }
}

internal fun parseArgs(args: Array<String>): SimConfig {
    var games = 10_000
    var arms = 4
    var seats = 4
    var botsRaw: String? = null
    var seed = 1L
    var rotateSeats = false
    var assertInvariants = false
    var assertSymmetry = false
    var maxTurns = 10_000
    var threads = 1
    var benchmarkHardSamples = 0

    var i = 0
    while (i < args.size) {
        val raw = args[i]
        val (key, inlineValue) = if (raw.contains('=')) {
            val idx = raw.indexOf('=')
            raw.substring(0, idx) to raw.substring(idx + 1)
        } else {
            raw to null
        }

        fun requireValue(): String {
            if (inlineValue != null) return inlineValue
            if (i + 1 >= args.size) throw IllegalArgumentException("Missing value for $key")
            i++
            return args[i]
        }

        when (key) {
            "--games" -> games = requireValue().toIntOrNull()
                ?: throw IllegalArgumentException("Invalid --games integer")
            "--arms" -> arms = requireValue().toIntOrNull()
                ?: throw IllegalArgumentException("Invalid --arms integer")
            "--seats" -> seats = requireValue().toIntOrNull()
                ?: throw IllegalArgumentException("Invalid --seats integer")
            "--bots" -> botsRaw = requireValue()
            "--seed" -> seed = requireValue().toLongOrNull()
                ?: throw IllegalArgumentException("Invalid --seed long")
            "--max-turns" -> maxTurns = requireValue().toIntOrNull()
                ?: throw IllegalArgumentException("Invalid --max-turns integer")
            "--threads" -> threads = requireValue().toIntOrNull()
                ?: throw IllegalArgumentException("Invalid --threads integer")
            "--benchmark-hard-samples" -> benchmarkHardSamples = requireValue().toIntOrNull()
                ?: throw IllegalArgumentException("Invalid --benchmark-hard-samples integer")
            "--rotate-seats" -> rotateSeats = inlineValue?.toBooleanStrictOrNull() ?: true
            "--assert-invariants" -> assertInvariants = inlineValue?.toBooleanStrictOrNull() ?: true
            "--assert-symmetry" -> assertSymmetry = inlineValue?.toBooleanStrictOrNull() ?: true
            "--help", "-h" -> throw IllegalArgumentException("Help requested")
            else -> throw IllegalArgumentException("Unknown option: $key")
        }
        i++
    }

    val bots = botsRaw
        ?.split(',')
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?: throw IllegalArgumentException("Missing required option --bots")

    SimulationRunner.validateBotNames(bots)

    return SimConfig(
        games = games,
        arms = arms,
        seats = seats,
        bots = bots,
        seed = seed,
        rotateSeats = rotateSeats,
        assertInvariants = assertInvariants,
        assertSymmetry = assertSymmetry,
        maxTurns = maxTurns,
        threads = threads,
        benchmarkHardSamples = benchmarkHardSamples,
    )
}

private fun printUsage() {
    System.err.println(
        "Usage: --games <N> --arms <4|5> --seats <2..N> --bots <b0,b1,...> " +
            "[--seed <L>] [--rotate-seats] [--assert-invariants] [--assert-symmetry] " +
            "[--max-turns <M>] [--threads <T>] [--benchmark-hard-samples <K>]",
    )
}

private fun printReport(result: SimResult) {
    val cfg = result.config
    println(
        "=== Ludo Simulation: games=${cfg.games}, arms=${cfg.arms}, seats=${cfg.seats}, " +
            "bots=${cfg.bots.joinToString(",")}, seed=${cfg.seed}, rotateSeats=${cfg.rotateSeats}, " +
            "assertInvariants=${cfg.assertInvariants}, maxTurns=${cfg.maxTurns}, threads=${cfg.threads} ===",
    )
    println("Per-bot win rates:")
    result.botStats.forEachIndexed { idx, s ->
        println(
            String.format(
                Locale.US,
                "  bot[%d] (%s): %d/%d = %.2f%% (95%% CI [%.2f%%, %.2f%%], SE=%.2f%%)",
                idx,
                cfg.bots[idx],
                s.wins,
                s.games,
                s.rate * 100.0,
                s.ciLow * 100.0,
                s.ciHigh * 100.0,
                s.standardError * 100.0,
            ),
        )
    }
    println("Per-seat win rates:")
    result.seatStats.forEachIndexed { seat, s ->
        println(
            String.format(
                Locale.US,
                "  seat[%d]: %d/%d = %.2f%% (95%% CI [%.2f%%, %.2f%%], SE=%.2f%%)",
                seat,
                s.wins,
                s.games,
                s.rate * 100.0,
                s.ciLow * 100.0,
                s.ciHigh * 100.0,
                s.standardError * 100.0,
            ),
        )
    }
    println(
        String.format(
            Locale.US,
            "Summary: avgTurns=%.2f, avgCaptures=%.2f, elapsed=%dms, gamesPerSec=%.1f, " +
                "invariantViolations=%d, maxTurnsExceeded=%d",
            result.avgTurns,
            result.avgCaptures,
            result.elapsedMillis,
            result.gamesPerSec,
            result.invariantViolations,
            result.maxTurnsExceeded,
        ),
    )
    if (!cfg.rotateSeats) {
        val seat0 = result.seatStats[0].rate
        val expected = 1.0 / cfg.seats
        println(
            String.format(
                Locale.US,
                "First-mover advantage (unrotated seat 0 vs 1/%d=%.2f%%): %+.2f pp",
                cfg.seats,
                expected * 100.0,
                (seat0 - expected) * 100.0,
            ),
        )
    }
    result.symmetryCheck?.let { sym ->
        println(
            String.format(
                Locale.US,
                "Rotational symmetry (9.4.1): expected=%.2f%%, maxDev=%.2f%%, limit=%.2f%% -> %s",
                sym.expectedRate * 100.0,
                sym.maxDeviation * 100.0,
                sym.tolerance * 100.0,
                if (sym.passed) "PASS" else "FAIL",
            ),
        )
    }
    result.hardSearchStats?.let { hs ->
        println(
            String.format(
                Locale.US,
                "Hard search stats: totalDecisions=%d, searchedDecisions=%d, nodeCapHits=%d, timeCapHits=%d, " +
                    "capHitRate=%.4f%%, avgLeaves=%.1f, maxLeaves=%d, maxBonusDepth=%d",
                hs.totalDecisions,
                hs.searchedDecisions,
                hs.nodeCapHits,
                hs.timeCapHits,
                hs.capHitRate * 100.0,
                hs.avgLeavesPerSearch,
                hs.maxLeavesInDecision,
                hs.maxBonusDepthSeen,
            ),
        )
    }
    result.hardLatencyReport?.let { lat ->
        val hs = lat.searchStats
        println(
            String.format(
                Locale.US,
                "Hard latency benchmark (samples=%d, timeLimit=250ms): p50=%.3fms, p95=%.3fms, p99=%.3fms, " +
                    "max=%.3fms, capHits=%d (%.2f%%)",
                lat.samples,
                lat.p50Ms,
                lat.p95Ms,
                lat.p99Ms,
                lat.maxMs,
                hs.capHits,
                hs.capHitRate * 100.0,
            ),
        )
    }
    if (result.firstViolations.isNotEmpty()) {
        println("Sample invariant violations:")
        result.firstViolations.forEach { println("  - $it") }
    }
}
