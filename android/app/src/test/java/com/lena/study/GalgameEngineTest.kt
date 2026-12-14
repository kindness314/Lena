package com.lena.study

import com.lena.study.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalgameEngineTest {
    @Test
    fun buildsSceneAndSplitsAlignedBeatsWithoutDroppingText() {
        val stubStory = BookStory(
            title = listOf("Salt Line", "盐线以北"),
            opening = StoryChapter(
                title = listOf("Ch 1", "第一章"),
                text = listOf(
                    listOf("Rain fell on the pier. Lena opened the notebook.", "雨落在码头上。Lena 翻开了笔记本。"),
                    listOf("Five lines used to run here.", "这里曾有五条线路。"),
                ),
            ),
            openingChoice = StoryChoice(listOf("Go", "出发"), listOf("Next", "下一章")),
            expansion = listOf(
                listOf(listOf("An anchor rested by the gate.", "一只锚搁在门边。")),
            ),
        )
        val scene = GalgameEngine.bookScene(stubStory, emptyList())
        assertEquals(3, scene.text.size)
        val beats = GalgameEngine.buildBeats(scene, 4)
        assertTrue(beats.size >= 3)
        val allEn = beats.joinToString(" ") { it.en }
        assertTrue(allEn.contains("Rain fell on the pier."))
        assertTrue(allEn.contains("Lena opened the notebook."))
        assertTrue(allEn.contains("Five lines used to run here."))
        assertTrue(allEn.contains("anchor"))

        val anchorBeat = beats.first { it.en.contains("anchor") }
        assertNull("Article 'An' must not be misidentified as character 'An'", anchorBeat.speakerName)
        assertEquals("旁白", anchorBeat.speaker)
    }

    @Test
    fun speakerExtractionDistinguishesArticleAnFromCharacters() {
        assertNull(GalgameEngine.extractSpeakerName("An investigation revealed the missing ledger.", "一项调查揭露了遗失的账簿。"))
        assertEquals("An Qing", GalgameEngine.extractSpeakerName("An Qing checked the harbor timetable.", "安晴核对了港口时刻表。"))
        assertEquals("An", GalgameEngine.extractSpeakerName("\"Stay inside,\" An whispered softly.", "“待在屋里，”安轻声说道。"))
        assertEquals("Wen Lu", GalgameEngine.extractSpeakerName("Wen Lu closed the ledger.", "温路合上了账本。"))
        assertEquals("母亲", GalgameEngine.extractSpeakerName("Your mother left a warm thermos.", "母亲留下一只温热的保温杯。"))
    }

    @Test
    fun galeChurchAlignHandlesAbbreviationsAndUnequalSentenceCounts() {
        val en = "Mr. Chen stood near the gate. Rain poured down steadily. Nobody spoke a word for three minutes."
        val zh = "陈先生站在门边，雨下个不停。整整三分钟没人说一句话。"
        val enSents = GalgameEngine.splitEnSentences(en)
        assertEquals(3, enSents.size)
        assertTrue(enSents.first().startsWith("Mr. Chen"))

        val aligned = GalgameEngine.alignSentences(enSents, GalgameEngine.splitZhSentences(zh))
        assertEquals(2, aligned.size)
        assertEquals(en, aligned.joinToString(" ") { it.first })
        assertEquals(zh, aligned.joinToString("") { it.second })
    }

    @Test
    fun journalScoreNormalizesCaseAndHyphens() {
        assertNull(GalgameEngine.journalScore("seam", "   "))
        assertEquals(true, GalgameEngine.journalScore("well-known", "Well Known"))
        assertEquals(false, GalgameEngine.journalScore("seam", "seem"))
    }

    @Test
    fun extractContextSentenceFindsMatchingSentence() {
        val para = "Dr. Lin opened the archive. The narrow seam along the window leaked freezing rain. Everyone stepped back."
        val hit = WordDetailsHelper.extractContextSentence(para, "seam")
        assertEquals("The narrow seam along the window leaked freezing rain.", hit)
        assertFalse(hit.orEmpty().contains("Everyone"))
    }

    @Test
    fun storyCgCatalogMergesDownloadedManifestAndEvaluatesQuests() {
        val baseCgs = StoryCgCatalog.cgsForBook("cet6", null)
        assertEquals(10, baseCgs.size)
        val ch1Beat0 = StoryCgCatalog.matchCgForBeat("cet6", emptyList(), 0, null)
        assertEquals("cg_cet6_01_station_rain", ch1Beat0?.id)
        val ch1Beat8 = StoryCgCatalog.matchCgForBeat("cet6", emptyList(), 8, null)
        assertEquals("cg_cet6_02_tide_paper", ch1Beat8?.id)
        // 全六级共享六级二次元 CG 池；未装图包的词书返回 null（回退至上下文高清场景 + 透明二次元立绘）
        assertEquals("cg_cet6_01_station_rain", StoryCgCatalog.matchCgForBeat("cet6_full", emptyList(), 0, null)?.id)
        assertNull(StoryCgCatalog.matchCgForBeat("zk", emptyList(), 0, null))

        // 模拟下载 100+ CG 扩展图包后的动态合并
        val manifest = StoryPackManifest(
            book = "cet6",
            version = 4,
            cgs = (1..100).map { i ->
                StoryCgManifestItem(
                    id = "cg_cet6_pack_$i",
                    chapterIdx = i % 6,
                    missionIdx = -1,
                    beatHint = -1,
                    titleZh = "扩展CG $i",
                    filePath = "cg/pack_$i.webp",
                )
            },
        )
        val merged = StoryCgCatalog.cgsForBook("cet6", manifest)
        assertEquals(110, merged.size)

        val quests = StoryCgCatalog.evaluateBookQuests(
            book = "cet6",
            routeSave = BookRouteSave(path = listOf(0, 1, 0), completed = listOf(listOf(0, 1, 0, 0, 2))),
            journalEntries = emptyList(),
            unlockedCgs = setOf("cg_cet6_01_station_rain"),
            allBookCgs = baseCgs,
        )
        assertTrue(quests.any { it.id == "cet6:q_cg_first" && it.done })
        assertTrue(quests.any { it.id == "cet6:q_route1" && it.done })

        // 严格同章隔离 + 段落级语义驱动：
        // - 第 1 章绝不跨章串图到第 3 章诊所或第 4 章听证会；
        // - 进入对应章/支线后精准命中对应 CG；
        // - 透明立绘（kind="sprite"）绝不替代背景层。
        val semanticBeats = listOf(
            GalBeat(0, "旁白", null, "The first freezing rain of December hit Nanbu Station.", "十二月的冻雨落进南埠站。", "salt-station-rain.webp", "雨夜车站", "sad", paragraphIndex = 0),
            GalBeat(1, "Su", "Su", "Su broke the lead seal on the dispatch cabinet and unfolded the tide paper timed 00:43 beside the porridge bowl.", "苏婶拆开调度台旁铁柜的铅封，摊开 00:43 的潮纸与白粥。", "bg_cet6_dispatch_office.webp", "调度室", "think", paragraphIndex = 1),
            GalBeat(2, "Luo", "Luo", "Dr. Luo handed a clean teacup beside the oxygen cylinder in the clinic ward.", "罗医生在诊所留观室递来干净茶杯。", "clinic.webp", "医务室", "neutral", paragraphIndex = 2),
            GalBeat(3, "旁白", null, "At the council hearing, she turned the cadastral map to the hall.", "听证会场长桌前，她把地籍图转向观众。", "microphone-room.webp", "听证会", "angry", paragraphIndex = 3),
        )
        val ch1Plan = StoryCgCatalog.planAnimeArtForChapter("cet6", emptyList(), semanticBeats, null)
        assertEquals(4, ch1Plan.size)
        assertEquals("cg_cet6_01_station_rain", ch1Plan[0]?.id)
        assertEquals("cg_cet6_02_tide_paper", ch1Plan[1]?.id)
        assertFalse(ch1Plan.any { it?.id == "cg_cet6_07_clinic_cup" }) // 第 1 章严禁串图第 3 章诊所 CG
        assertFalse(ch1Plan.any { it?.id == "cg_cet6_05_cadastral_hearing" }) // 第 1 章严禁串图第 4 章听证会 CG
        assertFalse(ch1Plan.any { it?.kind == "sprite" }) // 透明立绘绝不顶替场景底图

        val ch3ClinicBranchPlan = StoryCgCatalog.planAnimeArtForChapter("cet6", listOf(0, 3), semanticBeats, null)
        assertEquals("cg_cet6_07_clinic_cup", ch3ClinicBranchPlan[2]?.id)

        val ch4HearingPlan = StoryCgCatalog.planAnimeArtForChapter("cet6", listOf(0, 0, 0), semanticBeats, null)
        assertEquals("cg_cet6_05_cadastral_hearing", ch4HearingPlan[3]?.id)

        // 1) 纯英文多词短语正则验证（防止双重转义导致空格无法匹配）：仅靠英文短语 "tide paper" + "lead seal" 即可命中，且绝不依赖中文
        val englishPhraseOnlyBeats = listOf(
            GalBeat(0, "旁白", null, "Rain fell outside the quiet hall.", "雨落在寂静的厅外。", "salt-station-rain.webp", "雨夜车站", "neutral", paragraphIndex = 0),
            GalBeat(1, "Su", "Su", "She broke the lead seal and unfolded the tide paper.", "她拆开封口展开那张纸。", "bg_cet6_dispatch_office.webp", "调度室", "think", paragraphIndex = 1),
        )
        val phrasePlan = StoryCgCatalog.planAnimeArtForChapter("cet6", emptyList(), englishPhraseOnlyBeats, null)
        assertEquals("cg_cet6_02_tide_paper", phrasePlan[1]?.id)

        // 2) 同段因果防剧透：同段 Beat 0 尚未演到事件时，绝不被同段 Beat 2 的关键词提前剧透事件 CG
        val sameParaSpoilerBeats = listOf(
            GalBeat(0, "旁白", null, "She paused outside the quiet corridor.", "她在安静的走廊外停下脚步。", "clinic.webp", "医务室", "neutral", paragraphIndex = 0),
            GalBeat(1, "旁白", null, "Nobody answered at first.", "起初没有人应声。", "clinic.webp", "医务室", "neutral", paragraphIndex = 0),
            GalBeat(2, "Luo", "Luo", "Dr. Luo handed her a clean cup beside the oxygen cylinder.", "罗医生在氧气瓶旁递来一只干净茶杯。", "clinic.webp", "医务室", "neutral", paragraphIndex = 0),
            GalBeat(3, "Luo", "Luo", "\"Drink slowly,\" he added.", "“慢慢喝，”他又补充道。", "clinic.webp", "医务室", "smile", paragraphIndex = 0),
        )
        val causalPlan = StoryCgCatalog.planAnimeArtForChapter("cet6", listOf(0, 3), sameParaSpoilerBeats, null)
        assertNull("Beat 0 must NOT trigger Beat 2 Event CG early", causalPlan[0])
        assertNull("Beat 1 must NOT trigger Beat 2 Event CG early", causalPlan[1])
        assertEquals("cg_cet6_07_clinic_cup", causalPlan[2]?.id)
        assertEquals("cg_cet6_07_clinic_cup", causalPlan[3]?.id) // 已触发事件 CG 在同段后续台词平稳延续

        // 3) 真正可触发的停用词防误触：若未过滤停用词，文本中的精确词 "clear" + "morning" 会满足双命中并触发 noise_test_char
        val noisyManifest = StoryPackManifest(
            book = "zk",
            version = 2,
            cgs = listOf(
                StoryCgManifestItem(
                    id = "noise_test_char",
                    chapterIdx = -1,
                    kind = "char",
                    titleZh = "晴朗晨风",
                    filePath = "cg/noise.webp",
                    keywords = listOf("clear", "morning", "go", "亮"),
                    speakers = listOf("Lena"),
                    moods = listOf("smile"),
                ),
            ),
        )
        val evacuationBeats = listOf(
            GalBeat(0, "Lena", "Lena", "It was a clear morning to go out.", "这是一个晴朗的早晨，他亮着嗓子出门。", "moon-school.webp", "校园", "smile", paragraphIndex = 0),
        )
        val noisePlan = StoryCgCatalog.planAnimeArtForChapter("zk", emptyList(), evacuationBeats, noisyManifest, packRev = 99)
        assertFalse(noisePlan.any { it?.id == "noise_test_char" })

        // 4) 跨词书背景隔离 + 情绪正则防误触：toefl 出现 dispatch 不切六级调度室；stern/ready/kindergarten 不误触发情绪
        val toeflScene = ResolvedScene(
            titleEn = "Archive",
            titleZh = "档案室",
            text = listOf(
                "They will dispatch the ready notice from the stern of the boat near the kindergarten." to "他们将从幼儿园旁的船尾发出准备好的通知。",
            ),
            choices = emptyList(),
        )
        val toeflBeats = GalgameEngine.buildBeats(toeflScene, GalgameEngine.chapterBackdrops("toefl", emptyList()), "toefl")
        assertFalse(toeflBeats.first().backdropFile == "bg_cet6_dispatch_office.webp")
        assertFalse(toeflBeats.first().backdropFile == "bg_cet6_harbor_mist.webp")
        assertEquals("neutral", toeflBeats.first().mood)

        // 5) 全局场景（chapterIdx == -1, kind == "scene"）仅在精准关键词命中时触发，无关键词对照拍不得兜底轮换命中
        val globalSceneManifest = StoryPackManifest(
            book = "ielts",
            version = 4,
            cgs = listOf(
                StoryCgManifestItem(
                    id = "ielts_global_estuary",
                    chapterIdx = -1,
                    kind = "scene",
                    titleZh = "清晨河口全景",
                    filePath = "cg/ielts_global_estuary.webp",
                    keywords = listOf("estuary", "河口"),
                ),
                StoryCgManifestItem(
                    id = "char_wenlu_global",
                    chapterIdx = -1,
                    kind = "char",
                    titleZh = "闻芦 · 提灯老渡工",
                    filePath = "cg/char_wenlu.webp",
                    keywords = listOf("lantern", "ferryman", "提灯", "渡工"),
                    speakers = listOf("Wen Lu"),
                    moods = listOf("sad"),
                ),
            ),
        )
        val estuaryBeats = listOf(
            GalBeat(0, "旁白", null, "Mist drifted across the wide estuary.", "雾气漫过开阔的河口。", "bell-river.webp", "河道", "neutral", paragraphIndex = 0),
            GalBeat(1, "旁白", null, "She folded the blank envelope quietly.", "她安静地折好空白信封。", "bell-river.webp", "河道", "neutral", paragraphIndex = 1),
            // 6) 全局角色特写严防错角：错误说话人即使同时匹配情绪（sad）与两个同语言关键词也绝不触发
            GalBeat(2, "An Qing", "An Qing", "The ferryman lifted his lantern outside.", "老渡工在外面提起灯笼。", "bell-river.webp", "河道", "sad", paragraphIndex = 2),
            // 匹配说话人 + 关键词 -> 正常触发
            GalBeat(3, "Wen Lu", "Wen Lu", "Keep the lantern low.", "把提灯压低些。", "bell-river.webp", "河道", "neutral", paragraphIndex = 3),
        )
        val estuaryPlan = StoryCgCatalog.planAnimeArtForChapter("ielts", emptyList(), estuaryBeats, globalSceneManifest, packRev = 101)
        assertEquals("ielts_global_estuary", estuaryPlan[0]?.id)
        assertNull(estuaryPlan[1])
        assertNull(estuaryPlan[2])
        assertEquals("char_wenlu_global", estuaryPlan[3]?.id)

        // 可组合两层舞台（Layer 2 透明二次元立绘）：
        // - 事件 CG 上不叠立绘；
        // - 纯环境旁白不硬塞立绘；
        // - 场景底图 + 说话人按角色与情绪自由组合透明立绘
        val eventCg = baseCgs.first { it.id == "cg_cet6_01_station_rain" }
        val sceneEntry = StoryCgEntry(
            id = "scene_dispatch",
            book = "cet6",
            chapterIdx = 0,
            kind = "scene",
            titleZh = "旧调度室",
            titleEn = "Dispatch Room",
            captionZh = "",
            filePath = "cg/scene_dispatch.webp",
            unlockHint = "",
        )
        val narrationBeat = semanticBeats[0]
        val suBeat = semanticBeats[1]
        val luoBeat = semanticBeats[2]
        assertNull(StoryCgCatalog.resolveAnimeSpritePath("cet6", suBeat, eventCg))
        assertNull(StoryCgCatalog.resolveAnimeSpritePath("cet6", narrationBeat, sceneEntry))
        assertEquals("anime_sprites/elder_woman_serious.webp", StoryCgCatalog.resolveAnimeSpritePath("cet6", suBeat, sceneEntry))
        assertEquals("anime_sprites/doctor_man_calm.webp", StoryCgCatalog.resolveAnimeSpritePath("cet6", luoBeat, null))

        // 永久解锁资格隔离：跨章或他线绝不误解锁
        val ch3Clinic = baseCgs.first { it.id == "cg_cet6_07_clinic_cup" }
        val ch6Ending = baseCgs.first { it.id == "cg_cet6_06_salt_dawn_ending" }
        assertFalse(StoryCgCatalog.canUnlockCgOnBeat(ch3Clinic, emptyList()))
        assertTrue(StoryCgCatalog.canUnlockCgOnBeat(ch3Clinic, listOf(0, 3)))
        assertFalse(StoryCgCatalog.canUnlockCgOnBeat(ch6Ending, emptyList()))
        assertTrue(StoryCgCatalog.canUnlockCgOnBeat(ch6Ending, listOf(0, 0, 0, 0, 0)))

        // 剧透隔离：非结局章即使出现 dawn/sea wall 也不展示结局 CG
        val spoilerBeats = listOf(
            GalBeat(0, "旁白", null, "Dawn sunlight over the salt pond sea wall horizon.", "盐池海堤破晓霞光。", "salt-coast-dusk.webp", "海堤", "smile", paragraphIndex = 0),
        )
        val ch1SpoilerPlan = StoryCgCatalog.planAnimeArtForChapter("cet6", emptyList(), spoilerBeats, null)
        assertFalse(ch1SpoilerPlan.any { it?.id == "cg_cet6_06_salt_dawn_ending" })
    }
}
