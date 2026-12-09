package com.speakup.app.domain.service

import kotlin.math.roundToInt

data class TimedWord(
    val word: String,
    val startSec: Double,
    val endSec: Double
)

data class FluencySummary(
    val wpm: Int,
    val pauseCount: Int,
    val fillers: Map<String, Int>,
    val totalFillerCount: Int
)

object FluencyScorer {

    private val singleFillers = setOf("um", "uh", "like")

    fun calculate(words: List<TimedWord>, durationSeconds: Double? = null): FluencySummary {
        if (words.isEmpty()) {
            return FluencySummary(wpm = 0, pauseCount = 0, fillers = emptyMap(), totalFillerCount = 0)
        }

        var pauseCount = 0
        for (i in 1 until words.size) {
            val gap = words[i].startSec - words[i - 1].endSec
            if (gap > 2.0) {
                pauseCount++
            }
        }

        val normalized = words.map {
            it.word.lowercase().replace(Regex("^[^a-z']+|[^a-z']+$"), "")
        }
        val fillers = linkedMapOf<String, Int>()
        var totalFillers = 0

        var idx = 0
        while (idx < normalized.size) {
            val token = normalized[idx]
            if (token == "you" && idx + 1 < normalized.size && normalized[idx + 1] == "know") {
                fillers["you know"] = (fillers["you know"] ?: 0) + 1
                totalFillers++
                idx += 2
                continue
            }
            if (token in singleFillers) {
                fillers[token] = (fillers[token] ?: 0) + 1
                totalFillers++
            }
            idx++
        }

        val span = durationSeconds?.takeIf { it > 0.0 }
            ?: (words.last().endSec - words.first().startSec)
        val effectiveSec = span.coerceAtLeast(1.0)
        val wpm = ((words.size / effectiveSec) * 60.0).roundToInt()

        return FluencySummary(
            wpm = wpm,
            pauseCount = pauseCount,
            fillers = fillers,
            totalFillerCount = totalFillers
        )
    }
}
