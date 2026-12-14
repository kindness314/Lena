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
        assertNull("Beat 0 must open on pure anime backdrop, NOT baked opening CG", ch1Plan[0])
        assertEquals("cg_cet6_02_tide_paper", ch1Plan[1]?.id)
        assertFalse(ch1Plan.any { it?.id == "cg_cet6_07_clinic_cup" }) // 第 1 章严禁串图第 3 章诊所 CG
        assertFalse(ch1Plan.any { it?.id == "cg_cet6_05_cadastral_hearing" }) // 第 1 章严禁串图第 4 章听证会 CG
        assertFalse(ch1Plan.any { it?.kind == "sprite" }) // 透明立绘绝不顶替场景底图

        // 25 张旧经典底图全部一对一映射至 anime_bgs/，原生二次元底图保持原路径
        assertEquals("anime_bgs/salt-station-rain.webp", GalgameEngine.animeBackdropFor("salt-station-rain.webp"))
        assertEquals("bg_cet6_dispatch_office.webp", GalgameEngine.animeBackdropFor("bg_cet6_dispatch_office.webp"))
        assertEquals(25, GalgameEngine.ANIME_BACKDROP_MAP.size)

        // 三档画风循环与 Live2D Pro 场景天气分类（与 Web 端 100% 同步）
        assertEquals(StoryCgCatalog.ART_STYLE_ANIME, StoryCgCatalog.nextArtStyle(StoryCgCatalog.ART_STYLE_CLASSIC))
        assertEquals(StoryCgCatalog.ART_STYLE_LIVE2D, StoryCgCatalog.nextArtStyle(StoryCgCatalog.ART_STYLE_ANIME))
        assertEquals(StoryCgCatalog.ART_STYLE_CLASSIC, StoryCgCatalog.nextArtStyle(StoryCgCatalog.ART_STYLE_LIVE2D))
        assertEquals("Live2D", StoryCgCatalog.artStyleShortLabel(StoryCgCatalog.ART_STYLE_LIVE2D))
        assertEquals(Live2dWeatherKind.RAIN, Live2dSceneClassifier.classifyWeather("anime_bgs/salt-station-rain.webp"))
        assertEquals(Live2dWeatherKind.MIST, Live2dSceneClassifier.classifyWeather("bg_cet6_harbor_mist.webp"))
        assertEquals(Live2dWeatherKind.DUST, Live2dSceneClassifier.classifyWeather("anime_bgs/school-classroom.webp"))
        assertEquals(Live2dWeatherKind.DUSK, Live2dSceneClassifier.classifyWeather("anime_bgs/salt-coast-dusk.webp"))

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

        // 5) 彻底屏蔽扩展包中的 kind="char"（带背景人物整图）与 kind="scene"（含人场景）进入舞台（放在 Beat>=2 且 >=2 单语言词以真实测试类型过滤），
        //    单语言独立计数防中英重复（单一 ticket+车票 不触发）、固定最小间隔 18 拍（17 拦截 / 18 放行）、每章严格上限 2 张、单张最长持续 3 拍。
        val packMixedManifest = StoryPackManifest(
            book = "ielts",
            version = 5,
            cgs = listOf(
                StoryCgManifestItem(
                    id = "ielts_global_estuary",
                    chapterIdx = 0,
                    kind = "scene",
                    titleZh = "清晨河口全景",
                    filePath = "cg/ielts_global_estuary.webp",
                    keywords = listOf("estuary", "mist", "pier", "河口", "薄雾", "码头"),
                ),
                StoryCgManifestItem(
                    id = "char_wenlu_global",
                    chapterIdx = 0,
                    kind = "char",
                    titleZh = "闻芦 · 提灯老渡工",
                    filePath = "cg/char_wenlu.webp",
                    keywords = listOf("lantern", "ferryman", "wharf", "提灯", "渡工", "渡口"),
                    speakers = listOf("Wen Lu"),
                    moods = listOf("sad"),
                ),
                StoryCgManifestItem(
                    id = "ielts_climax_1",
                    chapterIdx = 0,
                    kind = "cg",
                    titleZh = "高潮一",
                    filePath = "cg/climax1.webp",
                    keywords = listOf("harbor", "lighthouse", "灯塔", "港口"),
                ),
                StoryCgManifestItem(
                    id = "ielts_climax_2",
                    chapterIdx = 0,
                    kind = "cg",
                    titleZh = "高潮二",
                    filePath = "cg/climax2.webp",
                    keywords = listOf("bridge", "foghorn", "铁桥", "雾笛"),
                ),
                StoryCgManifestItem(
                    id = "ielts_climax_3",
                    chapterIdx = 0,
                    kind = "cg",
                    titleZh = "高潮三（超出上限不得触发）",
                    filePath = "cg/climax3.webp",
                    keywords = listOf("ledger", "blueprint", "账簿", "蓝图"),
                ),
            ),
        )
        val mixedBeats = MutableList(46) { idx ->
            GalBeat(idx, "旁白", null, "Quiet transition beat $idx.", "安静过场 $idx。", "bell-river.webp", "河道", "neutral", paragraphIndex = idx)
        }
        // Beat 2: 单一双语同义词（harbor + 港口）不得因双语相加触发高潮 CG
        mixedBeats[2] = GalBeat(2, "旁白", null, "She looked toward the harbor.", "她望向港口。", "bell-river.webp", "河道", "neutral", paragraphIndex = 2)
        // Beat 3 & 4 (已超过 minClimaxBeat=2 且满足 >=2 单语言词): scene 与 char 必须被类型过滤拦截
        mixedBeats[3] = GalBeat(3, "旁白", null, "Mist drifted across the wide estuary beside the pier.", "薄雾漫过码头旁开阔的河口。", "bell-river.webp", "河道", "neutral", paragraphIndex = 3)
        mixedBeats[4] = GalBeat(4, "Wen Lu", "Wen Lu", "The ferryman lifted his lantern along the wharf.", "老渡工在渡口提起提灯。", "bell-river.webp", "河道", "sad", paragraphIndex = 4)
        // Beat 5..8 同段高潮一：触发后最多持续 3 拍（5, 6, 7），Beat 8 自动回归纯底图 + 立绘
        mixedBeats[5] = GalBeat(5, "旁白", null, "The harbor lighthouse swept across the dark water.", "港口灯塔扫过幽暗水面。", "bell-river.webp", "河道", "neutral", paragraphIndex = 5)
        mixedBeats[6] = GalBeat(6, "旁白", null, "Waves tapped the concrete step.", "浪花轻拍石阶。", "bell-river.webp", "河道", "neutral", paragraphIndex = 5)
        mixedBeats[7] = GalBeat(7, "旁白", null, "The beam turned back toward the bay.", "光束转回海湾。", "bell-river.webp", "河道", "neutral", paragraphIndex = 5)
        mixedBeats[8] = GalBeat(8, "旁白", null, "Silence returned along the quay.", "码头重归寂静。", "bell-river.webp", "河道", "neutral", paragraphIndex = 5)
        // Beat 22 (22 - 5 = 17 < 18): 间隔不足 18 拍，拦截；Beat 23 (23 - 5 = 18 >= 18): 放行高潮二
        mixedBeats[22] = GalBeat(22, "旁白", null, "The foghorn echoed beneath the iron bridge.", "雾笛在铁桥下回荡。", "bridge.webp", "铁桥", "neutral", paragraphIndex = 22)
        mixedBeats[23] = GalBeat(23, "旁白", null, "The foghorn echoed beneath the iron bridge.", "雾笛在铁桥下回荡。", "bridge.webp", "铁桥", "neutral", paragraphIndex = 23)
        // Beat 44 (44 - 23 = 21 >= 18): 间隔充足，但已达 MAX_CLIMAX_CGS_PER_CHAPTER = 2 上限，第 3 张必须拦截
        mixedBeats[44] = GalBeat(44, "旁白", null, "She opened the ledger beside the blueprint.", "她在蓝图旁翻开账簿。", "archive-shelves.webp", "档案室", "think", paragraphIndex = 44)

        val mixedPlan = StoryCgCatalog.planAnimeArtForChapter("ielts", emptyList(), mixedBeats, packMixedManifest, packRev = 101)
        assertFalse("kind=scene must NOT enter live stage", mixedPlan.any { it?.kind == "scene" })
        assertFalse("kind=char must NOT enter live stage", mixedPlan.any { it?.kind == "char" })
        assertNull("Beat 0 must not trigger any CG", mixedPlan[0])
        assertNull("Single bilingual clue (harbor+港口) must not trigger climax CG", mixedPlan[2])
        assertNull("scene at Beat 3 must be filtered out", mixedPlan[3])
        assertNull("char at Beat 4 must be filtered out", mixedPlan[4])
        assertEquals("ielts_climax_1", mixedPlan[5]?.id)
        assertEquals("ielts_climax_1", mixedPlan[6]?.id)
        assertEquals("ielts_climax_1", mixedPlan[7]?.id)
        assertNull("Climax CG must cap hold duration at MAX_CLIMAX_CG_HOLD_BEATS=3", mixedPlan[8])
        assertNull("17-beat gap (<18) must be blocked", mixedPlan[22])
        assertEquals("ielts_climax_2", mixedPlan[23]?.id)
        assertNull("3rd climax CG must be capped at MAX_CLIMAX_CGS_PER_CHAPTER=2", mixedPlan[44])
        assertEquals(StoryCgCatalog.MAX_CLIMAX_CGS_PER_CHAPTER, mixedPlan.filterNotNull().map { it.id }.distinct().size)

        // 可组合两层舞台（Layer 2 透明二次元立绘）：
        // - 任意事件 CG 上强制隐藏立绘，绝不叠人；
        // - 主角视角旁白由 Lena 透明立绘随词书与情绪伴读；
        // - 明确登场角色自动切换对应角色透明立绘
        val eventCg = baseCgs.first { it.id == "cg_cet6_01_station_rain" }
        val narrationBeat = semanticBeats[0]
        val suBeat = semanticBeats[1]
        val luoBeat = semanticBeats[2]
        assertNull(StoryCgCatalog.resolveAnimeSpritePath("cet6", suBeat, eventCg))
        assertEquals("anime_sprites/lena_winter_sad.webp", StoryCgCatalog.resolveAnimeSpritePath("cet6", narrationBeat, null))
        assertEquals("anime_sprites/elder_woman_serious.webp", StoryCgCatalog.resolveAnimeSpritePath("cet6", suBeat, null))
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

    @Test
    fun vnStateMachineEnforcesQuoteStrippingTenseShieldHysteresisAndDenoising() {
        // 1) 引号剥离（支持引语内所有格/缩写撇号 Wen’s / Don't 不提前闭合，且不误删旁白撇号）+ 纯台词不切背景
        val stripped = GalgameEngine.stripEnQuotes("\"Tomorrow we'll visit the clinic,\" she said near Wen's boat, though he didn't answer.")
        assertTrue(stripped.contains("Wen's"))
        assertTrue(stripped.contains("didn't"))
        assertFalse(stripped.contains("clinic"))
        assertNull(GalgameEngine.inferContextualBackdrop("‘Don't go to Wen’s train station.’ he muttered.", "‘别去闻芦的火车站。’他嘀咕道。", "cet6"))
        assertNull(GalgameEngine.inferContextualBackdrop("‘The students’ train station is closed.’", "‘学生们的火车站关门了。’", "cet6"))
        assertNull(GalgameEngine.inferContextualBackdrop("'Don’t enter the clinic.' she warned.", "“别进诊所。”她警告道。", "cet6"))
        assertNull(GalgameEngine.inferContextualBackdrop("\"We should go to the clinic tomorrow,\" she said.", "“明天去诊所，”她说。", "cet6"))

        // 2) 回忆/计划时态盾：无条件禁止切背景，抵达动词不可击穿；被动 is used to 与中文姓氏曾不误伤
        assertNull(GalgameEngine.inferContextualBackdrop("Seven years ago, he entered the clinic.", "七年前，他走进了诊所。", "cet6"))
        assertNull(GalgameEngine.inferContextualBackdrop("Tomorrow he will enter the hospital.", "明天他将进入医院。", "cet6"))
        assertNull(GalgameEngine.inferContextualBackdrop("Tomorrow she planned to visit the archive library.", "明天她打算去档案馆。", "toefl"))
        assertEquals(
            "storage-room.webp",
            GalgameEngine.inferContextualBackdrop("The basement is used to store spare crates in the warehouse.", "地下室用来在仓库里堆放备用箱。", "gk")?.file,
        )
        assertEquals(
            "clinic.webp",
            GalgameEngine.inferContextualBackdrop("Old Zeng walked into the clinic.", "曾先生走进了诊所。", "cet6")?.file,
        )

        // 3) 抵达锚点优先选择紧跟在抵达动词后面的地点词
        assertEquals(
            "bg_home_kitchen_warm.webp",
            GalgameEngine.inferContextualBackdrop("He entered the kitchen after leaving the train station.", "他离开火车站后走进了厨房。", "cet6")?.file,
        )

        // 4) 歧义词去噪 + 规则优先级（美术教室 > 教室；council office -> MEETING；Hearing a noise -> null）+ 新增高频地点
        assertNull(GalgameEngine.inferContextualBackdrop("The radio station aired an evening bulletin.", "电台播报了晚间消息。", "cet4"))
        assertNull(GalgameEngine.inferContextualBackdrop("They carried the wooden display panel.", "他们搬着木制展板。", "gk"))
        assertNull(GalgameEngine.inferContextualBackdrop("A nurse spoke with the doctor outside.", "护士在外面与医生交谈。", "ielts"))
        assertNull(GalgameEngine.inferContextualBackdrop("She held a warm mug of tea by the port railing.", "她端着热茶杯站在栏杆旁。", "cet6"))
        assertNull(GalgameEngine.inferContextualBackdrop("Hearing a noise, she stopped.", "听到响动，她停了下来。", "cet6"))
        assertEquals(
            "meeting-room.webp",
            GalgameEngine.inferContextualBackdrop("She waited outside the council office.", "她在议会办公室外等候。", "cet6")?.file,
        )
        assertEquals(
            "school-atelier.webp",
            GalgameEngine.inferContextualBackdrop("Sunlight warmed the quiet room.", "阳光照进安静的美术教室。", "zk")?.file,
        )
        assertEquals(
            "bg_home_kitchen_warm.webp",
            GalgameEngine.inferContextualBackdrop("Soup simmered on the kitchen stove beside the dining table.", "汤在厨房灶台和餐桌旁炖着。", "cet6")?.file,
        )
        assertEquals(
            "storage-room.webp",
            GalgameEngine.inferContextualBackdrop("He checked the engine inside the repair shop garage.", "他在修车铺车库检查引擎。", "gk")?.file,
        )
        assertEquals(
            "microphone-room.webp",
            GalgameEngine.inferContextualBackdrop("She adjusted the dials inside the listening booth.", "她在试听间里调校旋钮。", "cet4")?.file,
        )

        // 4) 2-Hit 滞回防抖 + 跨段清空 + 防乒乓（每拍英文长度拉开以避免被极短合并器并作同一拍）
        val hystScene = ResolvedScene(
            titleEn = "Walk",
            titleZh = "行走",
            text = listOf(
                ("A quiet cafe glowed softly along the damp stones across the old corner while clouds drifted overhead in silence. " +
                    "The cafe awning swung slowly above the shuttered wooden glass as evening wind rolled down the empty lane.") to
                    "一家安静的咖啡馆在潮湿石板路的拐角温柔地亮着灯，头顶的云层在沉默中缓缓飘移。咖啡馆的遮阳棚在紧闭的木框玻璃上方轻轻摇晃，晚风沿着空巷吹过。",
                "The bridge was visible far away." to "远处可以望见那座大桥。",
                "Lights blinked along the bridge." to "大桥上方灯光闪烁。",
                "She stepped onto the bridge in silence." to "她沉默地踏上桥面。",
                ("A cafe sign flickered far behind across the dim wet pavement while footsteps faded along the iron rail. " +
                    "Another cafe window lit up beside the far bend as mist curled upward from the dark water below.") to
                    "身后遥远潮湿的路面尽头有一块咖啡馆招牌在闪烁，脚步声顺着铁栏渐渐远去。远端拐角旁另一扇咖啡馆窗户亮了起来，薄雾从幽暗的水面缓缓升起。",
                "She walked into the cafe to warm her hands." to "她走进咖啡馆暖手。",
            ),
            choices = emptyList(),
            chapterIdx = 1,
        )
        val hystBeats = GalgameEngine.buildBeats(
            hystScene,
            listOf(BackdropInfo("salt-upper-road.webp", "长街")),
            book = "cet6",
        )
        // 第 0 拍单拍弱词不切，第 1 拍同段达成 2-Hit 切 cafe -> 跨段单拍 bridge 不切 -> 强切换切 bridge -> 6 拍内防乒乓阻断弱词 cafe -> 强切换切回 cafe
        assertEquals("salt-upper-road.webp", hystBeats[0].backdropFile)
        assertEquals("cafe-terrace.webp", hystBeats[1].backdropFile)
        val bridgeIdx = hystBeats.indexOfFirst { it.en.contains("stepped onto the bridge") }
        assertTrue(bridgeIdx >= 0)
        assertEquals("bridge.webp", hystBeats[bridgeIdx].backdropFile)
        val afterBridgeWeak1 = hystBeats.first { it.en.contains("cafe sign flickered") }
        val afterBridgeWeak2 = hystBeats.first { it.en.contains("Another cafe window") }
        assertEquals("bridge.webp", afterBridgeWeak1.backdropFile)
        assertEquals("bridge.webp", afterBridgeWeak2.backdropFile)
        val returnStrong = hystBeats.first { it.en.contains("walked into the cafe") }
        assertEquals("cafe-terrace.webp", returnStrong.backdropFile)
    }

    @Test
    fun isolatesIsCommonAndZhIsParagraphAndDownweightsQuoteOnlyCgTriggers() {
        // 1) buildBeats 自动计算 zhIsParagraph：1 对 1 句级切分为 false；中英文分句数不等时为 true 且 semanticZh 为空
        val splitScene = ResolvedScene(
            titleEn = "Split",
            titleZh = "分句",
            text = listOf(
                "Rain fell softly." to "雨轻轻落下。",
                "Mr. Chen stood near the gate. Rain poured down steadily. Nobody spoke a word." to "陈先生站在门边，雨下个不停，没人说话。",
            ),
            choices = emptyList(),
            chapterIdx = 0,
        )
        val splitBeats = GalgameEngine.buildBeats(splitScene, GalgameEngine.chapterBackdrops("cet6", emptyList()), "cet6")
        assertFalse(splitBeats.first { it.paragraphIndex == 0 }.zhIsParagraph)
        val unequalBeat = splitBeats.first { it.paragraphIndex == 1 }
        assertTrue(unequalBeat.zhIsParagraph)
        assertEquals("", unequalBeat.semanticZh)

        // zhIsParagraph 语义净化：整段中文包含诊所/氧气/茶杯，semanticZh 必须为空，不触发事件 CG
        val paraBeat = GalBeat(
            index = 0,
            speaker = "Su",
            speakerName = "Su",
            en = "She waited quietly outside.",
            zh = "罗医生在诊所留观室的氧气瓶旁递来干净茶杯。",
            backdropFile = "salt-upper-road.webp",
            backdropLabel = "长街",
            mood = "neutral",
            paragraphIndex = 0,
            zhIsParagraph = true,
        )
        assertEquals("", paraBeat.semanticZh)
        val paraPlan = StoryCgCatalog.planAnimeArtForChapter("cet6", listOf(0, 3), listOf(paraBeat), null)
        assertNull(paraPlan[0])

        // 2) isCommon 共通段独立起手图 + 支线硬隔离 + 跃迁重置（弱词不得覆盖支线首图）+ canUnlockCgOnBeat 隔离
        assertEquals("salt-upper-road.webp", GalgameEngine.commonOpeningBackdrop("cet6", 2)?.file)
        assertEquals("bg_cet6_harbor_mist.webp", GalgameEngine.commonOpeningBackdrop("ielts", 4)?.file)

        val ch3Scene = ResolvedScene(
            titleEn = "Clinic Branch",
            titleZh = "诊所支线",
            text = listOf(
                "Rain drifted along the upper wall." to "雨飘过围墙长街。",
                "A small cafe glowed down the lane." to "巷尾一家小咖啡馆亮着灯。",
                "Dr. Luo handed her a clean cup beside the oxygen cylinder in the clinic ward." to "罗医生在诊所留观室的氧气瓶旁递来一只干净茶杯。",
            ),
            choices = emptyList(),
            commonParaStart = 0,
            commonParaEnd = 1,
            chapterIdx = 2,
        )
        val ch3Beats = GalgameEngine.buildBeats(ch3Scene, GalgameEngine.chapterBackdrops("cet6", listOf(0, 3)), "cet6")
        assertTrue(ch3Beats[0].isCommon)
        assertEquals("salt-upper-road.webp", ch3Beats[0].backdropFile) // 共通段独立起手图
        assertFalse(ch3Beats[1].isCommon)
        assertEquals("clinic.webp", ch3Beats[1].backdropFile) // 跃迁至支线首拍含弱词 cafe 不得覆盖支线首图

        // 共通段硬隔离 + 引语降权 + 计划时态禁止首次触发事件 CG
        val commonClinicBeat = GalBeat(
            index = 0,
            speaker = "Luo",
            speakerName = "Luo",
            en = "Dr. Luo checked the oxygen cylinder and clean teacup in the clinic.",
            zh = "罗医生核对诊所的氧气瓶和茶杯。",
            backdropFile = "salt-upper-road.webp",
            backdropLabel = "长街",
            mood = "neutral",
            paragraphIndex = 0,
            isCommon = true,
        )
        val quoteOnlyBranchBeat = GalBeat(
            index = 1,
            speaker = "Luo",
            speakerName = "Luo",
            en = "\"Check the clinic later,\" he murmured.",
            zh = "“待会儿看看诊所，”他低声道。",
            backdropFile = "clinic.webp",
            backdropLabel = "医务室",
            mood = "neutral",
            paragraphIndex = 1,
            isCommon = false,
        )
        val futurePlanBeat = GalBeat(
            index = 2,
            speaker = "旁白",
            speakerName = null,
            en = "Tomorrow we will visit the clinic ward to check Dr. Luo's oxygen cylinder and clean cup.",
            zh = "明天我们将去诊所留观室核对罗医生的氧气瓶和干净茶杯。",
            backdropFile = "clinic.webp",
            backdropLabel = "医务室",
            mood = "neutral",
            paragraphIndex = 2,
            isCommon = false,
        )
        val realBranchBeat = GalBeat(
            index = 3,
            speaker = "Luo",
            speakerName = "Luo",
            en = "Dr. Luo handed her a clean cup beside the oxygen cylinder in the clinic ward.",
            zh = "罗医生在诊所留观室的氧气瓶旁递来一只干净茶杯。",
            backdropFile = "clinic.webp",
            backdropLabel = "医务室",
            mood = "neutral",
            paragraphIndex = 3,
            isCommon = false,
        )
        val cgPlan = StoryCgCatalog.planAnimeArtForChapter(
            "cet6",
            listOf(0, 3),
            listOf(commonClinicBeat, quoteOnlyBranchBeat, futurePlanBeat, realBranchBeat),
            null,
        )
        assertNull("Common section must NOT trigger branch CG", cgPlan[0])
        assertNull("Single quote-only hit must NOT trigger CG", cgPlan[1])
        assertNull("Future plan tense must NOT trigger first-time CG", cgPlan[2])
        assertEquals("cg_cet6_07_clinic_cup", cgPlan[3]?.id)

        val clinicCg = StoryCgCatalog.bundledCgs.first { it.id == "cg_cet6_07_clinic_cup" }
        assertFalse(StoryCgCatalog.canUnlockCgOnBeat(clinicCg, listOf(0, 3), isCommon = true))
        assertTrue(StoryCgCatalog.canUnlockCgOnBeat(clinicCg, listOf(0, 3), isCommon = false))

        // 无关键词段落绝不盲轮换到无关同章场景（如雨夜面摊/律所）
        val ch5SceneManifest = StoryPackManifest(
            book = "cet6",
            version = 4,
            cgs = listOf(
                StoryCgManifestItem(
                    id = "cet6_p059_night_noodle_stall",
                    chapterIdx = 4,
                    kind = "scene",
                    titleZh = "雨夜面摊",
                    filePath = "cg/cet6_p059_night_noodle_stall.webp",
                    keywords = listOf("noodle stall", "面摊"),
                ),
            ),
        )
        val neutralCh5Beat = GalBeat(
            index = 0,
            speaker = "旁白",
            speakerName = null,
            en = "They lifted the iron jack carefully against the damp hinge.",
            zh = "他们小心翼翼地把千斤顶抵在潮湿的合页下。",
            backdropFile = "salt-station-rain.webp",
            backdropLabel = "南埠站",
            mood = "neutral",
            paragraphIndex = 0,
            isCommon = true,
        )
        val ch5Plan = StoryCgCatalog.planAnimeArtForChapter("cet6", listOf(0, 0, 0, 0), listOf(neutralCh5Beat), ch5SceneManifest, packRev = 109)
        assertNull("Unmatched Ch5 paragraph must NOT blindly rotate onto noodle stall", ch5Plan[0])
    }

    @Test
    fun live2dProArtStylesWeatherAndZipSecurityInvariantsHold() {
        // 1) 三档画风切换与标签
        assertEquals(StoryCgCatalog.ART_STYLE_ANIME, StoryCgCatalog.nextArtStyle(StoryCgCatalog.ART_STYLE_CLASSIC))
        assertEquals(StoryCgCatalog.ART_STYLE_LIVE2D, StoryCgCatalog.nextArtStyle(StoryCgCatalog.ART_STYLE_ANIME))
        assertEquals(StoryCgCatalog.ART_STYLE_CLASSIC, StoryCgCatalog.nextArtStyle(StoryCgCatalog.ART_STYLE_LIVE2D))
        assertEquals("Live2D", StoryCgCatalog.artStyleShortLabel(StoryCgCatalog.ART_STYLE_LIVE2D))

        // 2) 天气粒子分类
        assertEquals(Live2dWeatherKind.RAIN, Live2dSceneClassifier.classifyWeather("salt-station-rain.webp"))
        assertEquals(Live2dWeatherKind.MIST, Live2dSceneClassifier.classifyWeather("bg_cet6_harbor_mist.webp"))
        assertEquals(Live2dWeatherKind.DUSK, Live2dSceneClassifier.classifyWeather("salt-coast-dusk.webp"))
        assertEquals(Live2dWeatherKind.DUST, Live2dSceneClassifier.classifyWeather("school-classroom.webp"))
        assertEquals(Live2dWeatherKind.NONE, Live2dSceneClassifier.classifyWeather(""))

        // 3) Live2dModelManager 安全边界：模型 ZIP 禁止提取 .js，拦截 Zip-Slip，校验 Core JS 标识
        val tmpRoot = java.nio.file.Files.createTempDirectory("lena_live2d_test").toFile()
        try {
            val mgr = Live2dModelManager(tmpRoot)

            // 构造含恶意 live2dcubismcore.min.js + 合法 .moc3/.model3.json 的模型包
            val baos = java.io.ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("model/live2dcubismcore.min.js"))
                zos.write("/* fake core Live2DCubismCore csmGetVersion */".repeat(400).toByteArray())
                zos.closeEntry()
                zos.putNextEntry(java.util.zip.ZipEntry("model/demo.model3.json"))
                zos.write("""{"FileReferences":{"Moc":"demo.moc3","Textures":["tex.png"]}}""".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(java.util.zip.ZipEntry("model/demo.moc3"))
                zos.write(ByteArray(32) { 1 })
                zos.closeEntry()
                zos.putNextEntry(java.util.zip.ZipEntry("model/tex.png"))
                zos.write(ByteArray(32) { 2 })
                zos.closeEntry()
            }
            val importRes = mgr.importModelZip(
                input = java.io.ByteArrayInputStream(baos.toByteArray()),
                displayName = "demo.zip",
            )
            assertTrue("Valid model assets should import cleanly", importRes.isSuccess)
            assertFalse("Model ZIP must NEVER auto-extract live2dcubismcore.min.js", mgr.hasCubismCore.value)
            val entry = importRes.getOrThrow()
            assertFalse("No .js file may exist inside extracted model dir", java.io.File(mgr.modelDir(entry.id), "model/live2dcubismcore.min.js").exists())

            // Zip-Slip 拦截（同时包含合法模型文件，确保确实因非法路径被拒绝而非缺模型文件）
            val slipBaos = java.io.ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(slipBaos).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("model/demo.model3.json"))
                zos.write("""{"FileReferences":{"Moc":"demo.moc3","Textures":["tex.png"]}}""".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(java.util.zip.ZipEntry("model/demo.moc3"))
                zos.write(ByteArray(32) { 1 })
                zos.closeEntry()
                zos.putNextEntry(java.util.zip.ZipEntry("../../escape.moc3"))
                zos.write(ByteArray(16))
                zos.closeEntry()
            }
            val slipRes = mgr.importModelZip(
                input = java.io.ByteArrayInputStream(slipBaos.toByteArray()),
                displayName = "slip.zip",
            )
            assertTrue("Zip-Slip archive must be rejected", slipRes.isFailure)
            assertTrue(
                "Zip-Slip error should mention illegal path",
                slipRes.exceptionOrNull()?.message?.contains("非法压缩包路径") == true,
            )

            // 过小或无核心标识的 Core JS 必须被拒绝
            assertTrue(mgr.importCubismCoreJs(java.io.ByteArrayInputStream("alert(1)".toByteArray())).isFailure)
            // 合法体积且包含核心标识的 Core JS 导入成功并递增 coreRevision，且不破坏原目录状态
            val validCore = ("var Live2DCubismCore={csmGetVersion:function(){return 1;}};\n" + " ".repeat(12_000)).toByteArray()
            assertTrue(mgr.importCubismCoreJs(java.io.ByteArrayInputStream(validCore)).isSuccess)
            assertTrue(mgr.hasCubismCore.value)
            assertEquals(1, mgr.coreRevision.value)

            // 角色切换、激活与删除返回 Result<Unit> 并持久化
            assertTrue(mgr.updateTargetRole(entry.id, "all").isSuccess)
            assertEquals("all", mgr.models.value.first { it.id == entry.id }.targetRole)

            // 模拟 catalog.json 损坏或变成无 models 数组的空对象 `{}` 但 .bak 有效时，重启 refreshFromDisk 自动恢复
            val catalogFile = java.io.File(tmpRoot, "catalog.json")
            val bakFile = java.io.File(tmpRoot, "catalog.json.bak")
            catalogFile.copyTo(bakFile, overwrite = true)
            catalogFile.writeText("{corrupted-json", Charsets.UTF_8)
            mgr.refreshFromDisk()
            assertEquals(1, mgr.models.value.size)
            assertEquals(entry.id, mgr.activeModelId.value)
            assertFalse("Valid recovery should consume backup", bakFile.exists())

            catalogFile.copyTo(bakFile, overwrite = true)
            catalogFile.writeText("{}", Charsets.UTF_8)
            mgr.refreshFromDisk()
            assertEquals("Empty JSON object without models array must recover from .bak", 1, mgr.models.value.size)
            assertEquals(entry.id, mgr.activeModelId.value)
            assertFalse(bakFile.exists())

            // 模拟冷启动时主索引不可解析（瞬时损坏）导致内存为空且写保护开启；恢复磁盘后首次导入新模型必须保留原有模型
            val validCatalogJson = catalogFile.readText(Charsets.UTF_8)
            catalogFile.writeText("{transient-corrupt", Charsets.UTF_8)
            val coldMgr = Live2dModelManager(tmpRoot)
            assertTrue("Cold start with unreadable catalog keeps empty memory", coldMgr.models.value.isEmpty())
            assertTrue("Mutation while catalog is still unreadable must be blocked", coldMgr.setActiveModel(null).isFailure)
            // 磁盘恢复可读后，首次导入新模型必须先将原模型重加载进内存再追加，绝不丢失原模型
            catalogFile.writeText(validCatalogJson, Charsets.UTF_8)
            val secondRes = coldMgr.importModelZip(
                input = java.io.ByteArrayInputStream(baos.toByteArray()),
                displayName = "demo2.zip",
            )
            assertTrue("Import after recovery should succeed", secondRes.isSuccess)
            assertEquals("Both original and newly imported model must exist", 2, coldMgr.models.value.size)
            val reloaded = Live2dModelManager(tmpRoot)
            assertEquals(2, reloaded.models.value.size)

            // 清理全部模型后持久化为合法空数组 {"models":[]} 且不再处于写保护态
            reloaded.models.value.map { it.id }.forEach { id ->
                assertTrue(reloaded.deleteModel(id).isSuccess)
            }
            assertTrue(reloaded.models.value.isEmpty())
            val emptyJson = catalogFile.readText(Charsets.UTF_8)
            assertTrue("Empty catalog must explicitly persist models array", emptyJson.contains("\"models\":[]"))
            val emptyReloaded = Live2dModelManager(tmpRoot)
            assertTrue(emptyReloaded.models.value.isEmpty())
            assertTrue("Valid empty catalog must allow subsequent mutations", emptyReloaded.setActiveModel(null).isSuccess)
            assertFalse(mgr.modelDir(entry.id).exists())

            // 验证 Core 文件确认损坏且无有效备份时，重新导入合法 Core 可正常自愈
            val coreJsFile = java.io.File(tmpRoot, "core/live2dcubismcore.min.js")
            coreJsFile.writeText("corrupted-core", Charsets.UTF_8)
            val brokenCoreMgr = Live2dModelManager(tmpRoot)
            assertFalse(brokenCoreMgr.hasCubismCore.value)
            assertTrue(
                "Re-importing valid Core must heal confirmed-corrupt core file",
                brokenCoreMgr.importCubismCoreJs(java.io.ByteArrayInputStream(validCore)).isSuccess,
            )
            assertTrue(brokenCoreMgr.hasCubismCore.value)

            // 验证备份文件发生 IoError（如异常目录占位）时，禁止删除备份并拒绝覆盖写
            val bakDir = java.io.File(tmpRoot, "catalog.json.bak")
            assertTrue(bakDir.mkdir())
            val ioErrMgr = Live2dModelManager(tmpRoot)
            assertTrue("Backup experiencing IoError must NOT be deleted", bakDir.exists())
            assertTrue("Mutations must be blocked while backup has IoError", ioErrMgr.setActiveModel(null).isFailure)
            bakDir.delete()
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun bundledLive2dRigLookupAndSpringPhysicsConvergeSafely() {
        assertEquals(16, Live2dSceneClassifier.BUNDLED_RIG_IDS.size)
        assertEquals("lena_winter_neutral", Live2dSceneClassifier.bundledRigIdForSprite("anime_sprites/lena_winter_neutral.webp"))
        assertEquals("lena_winter_think", Live2dSceneClassifier.bundledRigIdForSprite("anime_sprites/lena_winter_think.webp?r=1"))
        assertEquals("lena_winter_smile", Live2dSceneClassifier.bundledRigIdForSprite("lena_winter_smile.webp"))
        assertEquals("lena_winter_sad", Live2dSceneClassifier.bundledRigIdForSprite("anime_sprites/lena_winter_sad.webp"))
        assertEquals("elder_woman_warm", Live2dSceneClassifier.bundledRigIdForSprite("anime_sprites/elder_woman_warm.webp"))
        assertEquals("doctor_man_calm", Live2dSceneClassifier.bundledRigIdForSprite("anime_sprites/doctor_man_calm.webp"))
        assertNull(Live2dSceneClassifier.bundledRigIdForSprite("anime_sprites/unknown_npc.webp"))
        assertNull(Live2dSceneClassifier.bundledRigIdForSprite(null))

        // 2.5D 动作编排引擎：椭圆眼球限幅、beatKey 去重、情绪/点触防刷屏、摸头抢占腮红、眼先于头
        val (gx, gy) = com.lena.study.core.clampEllipticalGaze(1.0f, 1.0f, 4.0f, 2.0f)
        assertTrue((gx / 4.0f) * (gx / 4.0f) + (gy / 2.0f) * (gy / 2.0f) <= 1.0001f)
        assertTrue(gx > 2.5f && gy > 1.2f)

        val motion = com.lena.study.core.Live2dMotionEngine(seed = 2026)
        assertTrue(motion.onBeat("ch1:0", "smile", "Hello!"))
        assertFalse(motion.onBeat("ch1:0", "smile", "Hello!")) // beatKey 去重
        assertFalse(motion.onBeat("ch1:1", "angry", "Stop!")) // 680ms 冷却拦截
        assertTrue(motion.triggerTouch(isHeadZone = true, sideHint = 0.5f)) // Touch (80) 抢占 Emotion (60)
        assertFalse(motion.triggerTouch(isHeadZone = false, sideHint = -0.5f)) // 520ms 冷却拦截
        var peakBlush = 0f
        var peakBlink = 0f
        repeat(45) {
            val pose = motion.step(1f / 60f, "neutral", 0f, 0f, 0f, false)
            peakBlush = maxOf(peakBlush, pose.blush)
            peakBlink = maxOf(peakBlink, pose.blink)
        }
        assertTrue("Headpat should bloom soft blush, got $peakBlush", peakBlush > 0.5f)
        assertTrue("Headpat should softly close eyes, got $peakBlink", peakBlink > 0.5f)

        val leadEng = com.lena.study.core.Live2dMotionEngine(seed = 42)
        repeat(7) { leadEng.step(1f / 60f, "neutral", 1f, 0f, 0f, false) }
        val leadPose = leadEng.step(1f / 60f, "neutral", 1f, 0f, 0f, false)
        assertTrue("Eyes must lead head turn (gazeX=${leadPose.gazeX}, headYaw=${leadPose.headYaw})", leadPose.gazeX > leadPose.headYaw)

        // 眼球追踪与 3 阶眨眼严格互斥：任意 blink ∈ [0, 1] 不允许同时开启 gaze 与眼睑差分
        for (i in 0..100) {
            val w = com.lena.study.core.computeEyeRenderWeights(i / 100f)
            if (w.drawGaze) {
                assertEquals(0f, w.eyesHalfAlpha, 0.0001f)
                assertEquals(0f, w.eyesClosedAlpha, 0.0001f)
            } else {
                assertEquals(0f, w.gazeRecenterScale, 0.0001f)
            }
        }

        // 切换角色彻底复位弹簧/冷却并允许新角色首拍动作立即派发
        val swEng = com.lena.study.core.Live2dMotionEngine(seed = 99)
        assertTrue(swEng.onBeat("ch1:0", "angry", "Wait!"))
        repeat(15) { swEng.step(1f / 60f, "angry", 0.9f, 0.5f, 0.8f, true) }
        swEng.resetForCharacter(com.lena.study.core.Live2dMotionProfile())
        val afterReset = swEng.step(0f, "neutral", 0f, 0f, 0f, false)
        assertEquals(0f, afterReset.headYaw, 0.0001f)
        assertEquals(0f, afterReset.headRollDeg, 0.0001f)
        assertEquals(0f, afterReset.gazeX, 0.0001f)
        assertEquals(0f, afterReset.blush, 0.0001f)
        assertTrue(swEng.onBeat("ch1:1", "smile", "Hello!"))
        assertFalse(swEng.onBeat("ch1:1", "smile", "Hello!"))

        val spring = Live2dSpring1D(stiffness = 72f, damping = 9.5f)
        spring.impulse(20f)
        repeat(180) {
            spring.step(target = 4.0f, dt = 1f / 60f)
        }
        assertTrue("Spring should converge near target, got ${spring.value}", kotlin.math.abs(spring.value - 4.0f) < 0.05f)
        val afterSpike = spring.step(target = 4.0f, dt = 10f)
        assertTrue("Spring must stay finite on huge dt spike", afterSpike.isFinite())

        // 真实语音口型同步时间线与 PCM RMS 校验（标点闭口、语速缩放、静音门控）
        assertTrue(Live2dSpeechLipSync.estimateWordOpenness("harbor") > Live2dSpeechLipSync.estimateWordOpenness("sleep"))
        assertEquals(0f, Live2dSpeechLipSync.estimateWordOpenness("..."), 0.001f)
        val slow = Live2dSpeechLipSync.buildTimeline("Hello, harbor.", rate = 1.0f)
        val fast = Live2dSpeechLipSync.buildTimeline("Hello, harbor.", rate = 1.5f)
        assertEquals(2, slow.size)
        assertTrue(fast[1].endSec < slow[1].endSec * 0.72f)
        val pauseMid = (slow[0].endSec + slow[1].startSec) * 0.5f
        assertEquals(0f, Live2dSpeechLipSync.sampleTimeline(slow, pauseMid), 0.001f)
        assertEquals(0f, Live2dSpeechLipSync.rmsMouthLevel(FloatArray(64) { 0.003f }, 0, 64), 0.001f)
        assertTrue(Live2dSpeechLipSync.rmsMouthLevel(FloatArray(64) { 0.14f }, 0, 64) > 0.5f)

        // 跨分块边界连续 RMS 累计器：不同分块划分（1000 vs 960）对同一 PCM 必须产出完全一致的 11 帧包络，重复 flush 不增帧
        val pcm = FloatArray(10_000) { idx -> if ((idx / 960) % 2 == 0) 0.12f else 0.002f }
        val framesBy960 = ArrayList<Float>()
        val acc960 = Live2dSpeechLipSync.StreamingRmsAccumulator(960)
        var off = 0
        while (off < pcm.size) {
            val end = minOf(pcm.size, off + 960)
            acc960.append(pcm.copyOfRange(off, end), framesBy960)
            off = end
        }
        acc960.flush(framesBy960)
        acc960.flush(framesBy960) // 重复 flush 幂等

        val framesBy1000 = ArrayList<Float>()
        val acc1000 = Live2dSpeechLipSync.StreamingRmsAccumulator(960)
        off = 0
        while (off < pcm.size) {
            val end = minOf(pcm.size, off + 1000)
            acc1000.append(pcm.copyOfRange(off, end), framesBy1000)
            off = end
        }
        acc1000.flush(framesBy1000)
        assertEquals(11, framesBy960.size)
        assertEquals(framesBy960.size, framesBy1000.size)
        for (i in framesBy960.indices) {
            assertEquals("Frame $i must match across chunking", framesBy960[i], framesBy1000[i], 0.0001f)
        }
        // 末帧（索引 10，对应第 9600..9999 样本，值为 0.12f）能量必须显著为正
        assertTrue(framesBy960.last() > 0.5f)

        // HybridSpeechDriver：50 天长时运行大纳秒基准下精度无失真 + 高语速两词短句仅首词边界不吞第二词
        val uptimeBaseNs = 50L * 86_400L * 1_000_000_000L
        val hybrid = Live2dSpeechLipSync.HybridSpeechDriver("Go now.", 2.0f)
        hybrid.markStarted(uptimeBaseNs)
        assertFalse(hybrid.onWordBoundary(6, 7, uptimeBaseNs + 10_000_000L))
        assertTrue(hybrid.onWordBoundary(0, 2, uptimeBaseNs))
        assertTrue("First word peak must survive 50-day uptime", hybrid.sample(uptimeBaseNs + 55_000_000L) > 0.4f)
        var secondWordPeak = 0f
        for (ms in 125L..225L step 10L) {
            secondWordPeak = maxOf(secondWordPeak, hybrid.sample(uptimeBaseNs + ms * 1_000_000L))
        }
        assertTrue("Fast-rate 2-word sparse boundary must NOT swallow second word, got $secondWordPeak", secondWordPeak > 0.35f)

        // GenerationLipSyncGate：共享单锁无死锁 + 已完成代际封闭拒绝迟到写入 + 同代际任务令牌隔离 + 并发单调分配
        val sharedLock = Any()
        val speakingFlow = kotlinx.coroutines.flow.MutableStateFlow(false)
        val mouthFlow = kotlinx.coroutines.flow.MutableStateFlow(0f)
        val gate = Live2dSpeechLipSync.GenerationLipSyncGate(speakingFlow, mouthFlow, lock = sharedLock)
        val g1 = gate.beginNewGeneration(speaking = true)
        assertEquals(1L, g1)
        assertTrue(speakingFlow.value)
        val job1 = kotlinx.coroutines.Job()
        val tok1 = gate.installJobIfCurrent(g1) { job1 }
        assertTrue(tok1 > 0L)

        // 同代际内替换任务后，旧令牌无法再覆写口型
        val job1b = kotlinx.coroutines.Job()
        val tok1b = gate.installJobIfCurrent(g1) { job1b }
        assertTrue(tok1b > tok1)
        assertTrue(job1.isCancelled)
        assertTrue(gate.publishMouthIfCurrent(g1, 0.60f, tok1b))
        assertFalse(gate.publishMouthIfCurrent(g1, 0.95f, tok1))
        assertEquals(0.60f, mouthFlow.value, 0.001f)

        // 新代际单调递增并取消旧代际任务
        val g2 = gate.beginNewGeneration(speaking = true)
        assertEquals(2L, g2)
        assertTrue(job1b.isCancelled)
        val job2 = kotlinx.coroutines.Job()
        val tok2 = gate.installJobIfCurrent(g2) { job2 }
        assertTrue(tok2 > 0L)
        assertEquals(0L, gate.installJobIfCurrent(g1) { kotlinx.coroutines.Job() })
        assertTrue(gate.publishMouthIfCurrent(g2, 0.75f, tok2))
        assertFalse(gate.publishMouthIfCurrent(g1, 0.0f, tok1b))
        assertEquals(0.75f, mouthFlow.value, 0.001f)
        assertFalse(gate.completeIfCurrent(g1))
        assertTrue(speakingFlow.value)

        // 完成代际后严格封闭：迟到采样写入、驱动注册、新任务安装均必须返回失败且可观测值保持归零
        assertTrue(gate.completeIfCurrent(g2))
        assertFalse(speakingFlow.value)
        assertEquals(0f, mouthFlow.value, 0.001f)
        assertTrue(job2.isCancelled)
        assertFalse(gate.publishMouthIfCurrent(g2, 0.75f, tok2))
        assertFalse(gate.publishMouthIfCurrent(g2, 0.75f))
        assertEquals(0f, mouthFlow.value, 0.001f)
        assertFalse(speakingFlow.value)
        assertEquals(0L, gate.installJobIfCurrent(g2) { kotlinx.coroutines.Job() })
        assertFalse(gate.setSystemDriverIfCurrent(g2, Live2dSpeechLipSync.HybridSpeechDriver("Hi", 1f)))

        // 同代际 MediaPlayer 失败回退至系统 TTS 后，迟到的 MediaPlayer 采样任务因 guard 失败无法取消系统 TTS 任务
        var currentMediaPlayerId: String? = "mp_1"
        val gFallback = gate.beginNewGeneration(speaking = true)
        // MediaPlayer 出错清空引用并切换到同代际系统 TTS
        currentMediaPlayerId = null
        val sysDriver = Live2dSpeechLipSync.HybridSpeechDriver("Hello harbor.", 1f)
        assertTrue(gate.setSystemDriverIfCurrent(gFallback, sysDriver))
        val sysJob = kotlinx.coroutines.Job()
        val sysTok = gate.installJobIfCurrent(gFallback, guard = { gate.systemDriverIfCurrent(gFallback) === sysDriver }) { sysJob }
        assertTrue(sysTok > 0L)
        // 迟到的旧 MediaPlayer WAV 采样尝试安装必须被 guard 原子拦截，系统 TTS 任务存活
        val staleMpTok = gate.installJobIfCurrent(gFallback, guard = { currentMediaPlayerId == "mp_1" }) { kotlinx.coroutines.Job() }
        assertEquals(0L, staleMpTok)
        assertFalse(sysJob.isCancelled)

        // 旧代际清理不得释放新代际音频焦点，且被打断代际即使传入 success=true 也只能完成为 false
        val pendingCompletions = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.CompletableDeferred<Boolean>>()
        val dOld = kotlinx.coroutines.CompletableDeferred<Boolean>()
        pendingCompletions[gFallback] = dOld
        val gNext = gate.beginNewGeneration(speaking = true)
        var staleFocusAbandoned = false
        assertFalse(gate.runIfSessionActive(gFallback) { staleFocusAbandoned = true })
        assertFalse(staleFocusAbandoned)
        val staleOutcome = synchronized(sharedLock) {
            val closedCurrent = gate.completeIfCurrent(gFallback) { staleFocusAbandoned = true }
            pendingCompletions.remove(gFallback) to (true && closedCurrent)
        }
        staleOutcome.first?.complete(staleOutcome.second)
        assertFalse("Interrupted generation must NEVER resolve to true", dOld.getCompleted())
        assertFalse(staleFocusAbandoned)
        var currentFocusAbandoned = false
        assertTrue(gate.runIfSessionActive(gNext) { currentFocusAbandoned = true })
        assertTrue(currentFocusAbandoned)

        // 并发高频 beginNewGeneration 共享同一 lock 无死锁且返回严格唯一递增代际
        val gens = java.util.Collections.synchronizedSet(HashSet<Long>())
        val threads = (1..4).map {
            Thread {
                repeat(25) {
                    val g = gate.beginNewGeneration(speaking = true) {
                        synchronized(sharedLock) { /* 重入同一锁，验证无死锁 */ }
                    }
                    gens.add(g)
                }
            }.apply { start() }
        }
        threads.forEach { it.join(5_000L) }
        assertEquals(100, gens.size)
    }
}
