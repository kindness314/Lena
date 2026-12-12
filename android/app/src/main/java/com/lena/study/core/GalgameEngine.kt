package com.lena.study.core

data class ResolvedScene(
    val titleEn: String,
    val titleZh: String,
    val text: List<Pair<String, String>>,
    val choices: List<StoryChoice>,
)

data class GalBeat(
    val index: Int,
    val speaker: String,
    val en: String,
    val zh: String,
    val backdropIndex: Int,
    val mood: String,
)

object GalgameEngine {
    private val BOOK_BACKDROPS = mapOf(
        "cet6" to listOf("salt-station.webp", "salt-harbor.webp", "salt-archive.webp", "salt-coast.webp"),
        "cet4" to listOf("cet4-plaza.webp", "cet4-hall.webp", "cet4-clinic.webp", "cet4-dusk.webp"),
        "zk" to listOf("zk-gate.webp", "zk-library.webp", "zk-yard.webp", "zk-clock.webp"),
        "gk" to listOf("gk-hall.webp", "gk-corridor.webp", "gk-lab.webp", "gk-rooftop.webp"),
        "ielts" to listOf("ielts-quay.webp", "ielts-boardroom.webp", "ielts-market.webp", "ielts-estuary.webp"),
        "toefl" to listOf("toefl-observatory.webp", "toefl-lab.webp", "toefl-archive.webp", "toefl-ridge.webp"),
    )

    private val BOOK_LENA_OUTFITS = mapOf(
        "zk" to "school-uniform",
        "gk" to "jacket-school",
        "cet4" to "jacket-skirt",
        "cet6" to "jacket-pants",
        "ielts" to "dress",
        "toefl" to "casual",
    )

    fun backdropsForBook(book: String): List<String> =
        BOOK_BACKDROPS[book] ?: BOOK_BACKDROPS["cet6"]!!

    /**
     * 100% 复刻 `src/core/book-story.ts` 的 `bookScene(story, path)` 逻辑，
     * 保证 6 册词书 × 24 条路线 = 144 条路径全量覆盖全部词目与扩展段。
     */
    fun bookScene(story: BookStory, path: List<Int>): ResolvedScene {
        val base = originalScene(story, path)
        val extra = story.expansion.getOrNull(path.size).orEmpty()
            .mapNotNull { p -> if (p.size >= 2) p[0] to p[1] else null }
        if (extra.isEmpty()) return base
        val boundaries = intArrayOf(1, (base.text.size - 1).coerceAtLeast(0), 0, base.text.size, 0, base.text.size)
        val at = boundaries.getOrElse(path.size) { base.text.size }.coerceIn(0, base.text.size)
        val merged = buildList {
            addAll(base.text.subList(0, at))
            addAll(extra)
            addAll(base.text.subList(at, base.text.size))
        }
        return base.copy(text = merged)
    }

    private fun toPairs(raw: List<List<String>>): List<Pair<String, String>> =
        raw.mapNotNull { p -> if (p.size >= 2) p[0] to p[1] else null }

    private fun originalScene(story: BookStory, path: List<Int>): ResolvedScene {
        if (path.isEmpty()) {
            return ResolvedScene(
                titleEn = story.opening.title.getOrElse(0) { "" },
                titleZh = story.opening.title.getOrElse(1) { "" },
                text = toPairs(story.opening.text),
                choices = listOf(story.openingChoice),
            )
        }
        if (path.size == 1) {
            return ResolvedScene(
                titleEn = story.briefing.title.getOrElse(0) { "" },
                titleZh = story.briefing.title.getOrElse(1) { "" },
                text = toPairs(story.briefing.text),
                choices = story.missions.map { it.choice },
            )
        }
        val mission = story.missions.getOrNull(path[1]) ?: story.missions.first()
        if (path.size == 2) {
            return ResolvedScene(
                titleEn = mission.chapter.title.getOrElse(0) { "" },
                titleZh = mission.chapter.title.getOrElse(1) { "" },
                text = toPairs(mission.chapter.text),
                choices = mission.approaches.map { it.choice },
            )
        }
        val approach = mission.approaches.getOrNull(path[2]) ?: mission.approaches.first()
        if (path.size == 3) {
            return ResolvedScene(
                titleEn = story.hearingTitle.getOrElse(0) { "" },
                titleZh = story.hearingTitle.getOrElse(1) { "" },
                text = toPairs(approach.hearing),
                choices = listOf(approach.proceed),
            )
        }
        if (path.size == 4) {
            val resOverride = approach.resolution
            val choices = if (resOverride != null) {
                story.resolutions.mapIndexed { idx, c -> if (idx == resOverride.index) resOverride.choice else c }
            } else {
                story.resolutions
            }
            val lead = if (approach.decisionLead.size >= 2) {
                listOf(approach.decisionLead[0] to approach.decisionLead[1])
            } else emptyList()
            return ResolvedScene(
                titleEn = story.decision.title.getOrElse(0) { "" },
                titleZh = story.decision.title.getOrElse(1) { "" },
                text = lead + toPairs(story.decision.text),
                choices = choices,
            )
        }
        val resIdx = path[4].coerceIn(0, 2)
        val ending = story.endings.getOrNull(path[1])?.getOrNull(resIdx) ?: story.endings.first().first()
        val aftermath = if (approach.aftermath.size >= 2) {
            listOf(approach.aftermath[0] to approach.aftermath[1])
        } else emptyList()
        val outcomes = toPairs(approach.outcomes.getOrNull(resIdx).orEmpty())
        val baseText = toPairs(ending.text)
        val combined = if (story.aftermathPosition == "after") baseText + aftermath + outcomes else aftermath + baseText + outcomes
        return ResolvedScene(
            titleEn = ending.title.getOrElse(0) { "" },
            titleZh = ending.title.getOrElse(1) { "" },
            text = combined,
            choices = emptyList(),
        )
    }

    private fun splitEnSentences(text: String): List<String> {
        val parts = Regex("[^.!?]+[.!?]+[\"”’)]?|[^.!?]+$").findAll(text).map { it.value.trim() }.filter { it.isNotEmpty() }.toList()
        return if (parts.isNotEmpty()) parts else listOf(text.trim())
    }

    private fun splitZhSentences(text: String): List<String> {
        val parts = Regex("[^。！？]+[。！？]+[\"”’）)]?|[^。！？]+$").findAll(text).map { it.value.trim() }.filter { it.isNotEmpty() }.toList()
        return if (parts.isNotEmpty()) parts else listOf(text.trim())
    }

    private fun inferSpeaker(en: String, zh: String): String {
        val low = en.lowercase()
        return when {
            low.contains("lena") || zh.contains("Lena") -> "Lena"
            low.contains("\"") || zh.contains("“") -> "对话"
            else -> "旁白"
        }
    }

    private fun inferMood(en: String, zh: String): String {
        val low = en.lowercase()
        return when {
            Regex("smile|laugh|warm|relief|glad|thank").containsMatchIn(low) || Regex("笑|暖|松了口气").containsMatchIn(zh) -> "smile"
            Regex("blush|shy|whisper|softly").containsMatchIn(low) || Regex("脸红|轻声|不好意思").containsMatchIn(zh) -> "smile-blush"
            Regex("angry|frown|strict|refuse|warn|urgent").containsMatchIn(low) || Regex("皱眉|严肃|警告|争执").containsMatchIn(zh) -> "pissed"
            else -> "neutral"
        }
    }

    fun buildBeats(scene: ResolvedScene, backdropCount: Int): List<GalBeat> {
        val beats = mutableListOf<GalBeat>()
        val safeBg = backdropCount.coerceAtLeast(1)
        scene.text.forEachIndexed { pIdx, (en, zh) ->
            val enSents = splitEnSentences(en)
            val zhSents = splitZhSentences(zh)
            val bg = (pIdx / 4) % safeBg
            if (enSents.size == zhSents.size && enSents.size > 1) {
                for (i in enSents.indices) {
                    val e = enSents[i]
                    val z = zhSents[i]
                    beats.add(GalBeat(beats.size, inferSpeaker(e, z), e, z, bg, inferMood(e, z)))
                }
            } else {
                beats.add(GalBeat(beats.size, inferSpeaker(en, zh), en, zh, bg, inferMood(en, zh)))
            }
        }
        return beats
    }

    fun resolveSpritePath(
        book: String,
        beat: GalBeat,
        catalog: List<SpriteEntry>,
        pinnedChar: String = "lena",
        pinnedOutfit: String = "auto",
    ): String? {
        val charEntries = catalog.filter { it.char == pinnedChar }
        if (charEntries.isEmpty()) return catalog.firstOrNull()?.file
        if (pinnedChar == "lena") {
            val outfit = if (pinnedOutfit == "auto") BOOK_LENA_OUTFITS[book] ?: "jacket-pants" else pinnedOutfit
            val pose = if (beat.speaker == "旁白") "down" else "up"
            return charEntries.firstOrNull { it.outfit == outfit && it.pose == pose && it.expr == beat.mood }?.file
                ?: charEntries.firstOrNull { it.outfit == outfit && it.expr == beat.mood }?.file
                ?: charEntries.firstOrNull { it.outfit == outfit }?.file
                ?: charEntries.first().file
        }
        return charEntries[beat.index % charEntries.size].file
    }
}
