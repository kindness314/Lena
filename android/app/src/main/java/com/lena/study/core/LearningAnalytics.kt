package com.lena.study.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

data class RetentionBucket(
    val label: String,
    val total: Int,
    val passed: Int,
    val rate: Double?,
)

data class DueForecastDay(
    val day: String,
    val label: String,
    val count: Int,
)

data class LeechSummary(
    val w: String,
    val zh: String,
    val seen: Int,
    val wrong: Int,
    val accuracy: Double,
)

data class LearningReport(
    val totalReviews: Int,
    val retentionSamples: Int,
    val overallRetention: Double?,
    val retentionBuckets: List<RetentionBucket>,
    val forecast14Days: List<DueForecastDay>,
    val leeches: List<LeechSummary>,
)

data class ClozePrompt(
    val masked: String,
    val answer: String,
    val hint: String,
)

object LearningAnalytics {
    private val bucketSpecs: List<Pair<String, (Double) -> Boolean>> = listOf(
        "1天内" to { d -> d > 0.0 && d <= 1.0 },
        "2-3天" to { d -> d > 1.0 && d <= 3.0 },
        "4-7天" to { d -> d > 3.0 && d <= 7.0 },
        "8-15天" to { d -> d > 7.0 && d <= 15.0 },
        "16天+" to { d -> d > 15.0 },
    )

    fun computeLearningReport(
        words: List<Word>,
        wordsState: Map<String, WordState>,
        log: List<JsonElement>,
        nowMs: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): LearningReport {
        val totals = IntArray(bucketSpecs.size)
        val passed = IntArray(bucketSpecs.size)
        var retentionSamples = 0
        var retentionPassed = 0
        var totalReviews = 0

        for (elem in log) {
            val row = elem as? JsonArray ?: continue
            if (row.size != 4) continue
            val rating = (row[2] as? JsonPrimitive)?.intOrNull ?: continue
            val intervalDays = (row[3] as? JsonPrimitive)?.doubleOrNull ?: continue
            if (rating !in 0..3 || !intervalDays.isFinite()) continue
            totalReviews++
            if (intervalDays <= 0.0) continue
            val ok = rating >= 1
            retentionSamples++
            if (ok) retentionPassed++
            val idx = bucketSpecs.indexOfFirst { (_, pred) -> pred(intervalDays) }
            if (idx >= 0) {
                totals[idx]++
                if (ok) passed[idx]++
            }
        }

        val buckets = bucketSpecs.mapIndexed { idx, (label, _) ->
            val t = totals[idx]
            val p = passed[idx]
            RetentionBucket(
                label = label,
                total = t,
                passed = p,
                rate = if (t > 0) p.toDouble() / t else null,
            )
        }

        val todayDate = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val dayStarts = LongArray(15) { i ->
            todayDate.plusDays(i.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        }
        val forecastCounts = IntArray(14)
        val leeches = mutableListOf<LeechSummary>()

        for (word in words) {
            val ws = wordsState[word.w]
            if (!SrsEngine.isTouched(ws)) continue
            val due = ws!!.due
            if (due < dayStarts[1]) {
                forecastCounts[0]++
            } else if (due < dayStarts[14]) {
                for (i in 1..13) {
                    if (due < dayStarts[i + 1]) {
                        forecastCounts[i]++
                        break
                    }
                }
            }
            if (SrsEngine.isLeech(ws)) {
                val sum = ws.seen + ws.wrong
                leeches.add(
                    LeechSummary(
                        w = word.w,
                        zh = word.zh,
                        seen = ws.seen,
                        wrong = ws.wrong,
                        accuracy = if (sum > 0) ws.seen.toDouble() / sum else 0.0,
                    ),
                )
            }
        }

        leeches.sortWith(compareByDescending<LeechSummary> { it.wrong }.thenBy { it.accuracy }.thenBy { it.w })

        val forecast = (0 until 14).map { i ->
            val d = todayDate.plusDays(i.toLong())
            DueForecastDay(
                day = d.toString(),
                label = when (i) {
                    0 -> "今"
                    1 -> "明"
                    else -> "+$i"
                },
                count = forecastCounts[i],
            )
        }

        return LearningReport(
            totalReviews = totalReviews,
            retentionSamples = retentionSamples,
            overallRetention = if (retentionSamples > 0) retentionPassed.toDouble() / retentionSamples else null,
            retentionBuckets = buckets,
            forecast14Days = forecast,
            leeches = leeches.take(6),
        )
    }

    /** 从阅读原句构造挖空填空题：仅匹配唯一出现且不切裂连字符/撇号词。 */
    fun buildClozeFromContext(sentence: String, headword: String, surface: String? = null): ClozePrompt? {
        val candidates = listOfNotNull(surface?.trim()?.takeIf { it.isNotEmpty() }, headword.trim().takeIf { it.isNotEmpty() })
            .distinctBy { it.lowercase() }
        for (cand in candidates) {
            val escaped = Regex.escape(cand)
            val rx = Regex("(?<![\\p{L}'’-])$escaped(?![\\p{L}'’-])", RegexOption.IGNORE_CASE)
            val matches = rx.findAll(sentence).toList()
            if (matches.size != 1) continue
            val m = matches[0]
            val answer = m.value
            val masked = sentence.substring(0, m.range.first) + "____" + sentence.substring(m.range.last + 1)
            val lettersOnly = answer.count { it in 'a'..'z' || it in 'A'..'Z' }
            val len = if (lettersOnly > 0) lettersOnly else answer.length
            val first = answer.firstOrNull() ?: ""
            val hint = if (len <= 2) "$len 个字母" else "$first${"_".repeat((len - 1).coerceAtMost(6))}（$len 字母）"
            return ClozePrompt(masked = masked, answer = answer, hint = hint)
        }
        return null
    }

    fun scoreClozeAnswer(input: String, answer: String, headword: String): Boolean {
        fun norm(s: String) = s.trim().lowercase().replace(Regex("[\\s'’-]+"), "")
        val clean = norm(input)
        if (clean.isEmpty()) return false
        return clean == norm(answer) || clean == norm(headword)
    }

    fun pctText(rate: Double?): String = if (rate == null) "—" else "${(rate * 100.0).roundToInt()}%"
}
