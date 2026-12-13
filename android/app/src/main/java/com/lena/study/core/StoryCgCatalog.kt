package com.lena.study.core

data class StoryCgEntry(
    val id: String,
    val book: String,
    val chapterIdx: Int, // -1 通用；0..5 所属章节
    val missionIdx: Int = -1, // -1 表示任意路线均触发；0..3 绑定对应主线支线
    val beatHint: Int = -1, // >= 0 表示关键节拍强锚定；-1 表示纯语义驱动
    val kind: String = "cg", // "cg" | "scene" | "char"
    val titleZh: String,
    val titleEn: String,
    val captionZh: String,
    val filePath: String, // 相对 art/story/ 或扩展图包根目录
    val isBundled: Boolean = true,
    val unlockHint: String,
    val keywords: List<String> = emptyList(),
    val speakers: List<String> = emptyList(),
    val moods: List<String> = emptyList(),
)

data class StoryQuest(
    val id: String,
    val title: String,
    val subtitle: String,
    val current: Int,
    val target: Int,
    val category: String, // "主线" | "CG收集" | "语境任务" | "支线探索"
) {
    val done: Boolean get() = current >= target
    val progress: Float get() = if (target <= 0) 1f else (current.toFloat() / target.toFloat()).coerceIn(0f, 1f)
}

object StoryCgCatalog {
    /** 内置精选 CG（随 APK 离线可用）；下载扩展图包后会自动合并包内 100+ CG 清单。 */
    val bundledCgs: List<StoryCgEntry> = listOf(
        StoryCgEntry(
            id = "cg_cet6_01_station_rain",
            book = "cet6",
            chapterIdx = 0,
            missionIdx = -1,
            beatHint = 0,
            titleZh = "冻雨中的黄铜钥匙",
            titleEn = "A Brass Key in December Rain",
            captionZh = "十二月第一场冻雨落下，大衣衬里缝着的黄铜钥匙与明天的车票，重新打开了七年前的南埠站。",
            filePath = "cg/cg_cet6_01_station_rain.webp",
            unlockHint = "进入六级第 1 章《迟到七年的潮位》解锁",
            keywords = listOf("nanbu station", "station", "brass key", "ticket", "freezing rain", "coat", "lining", "platform", "train", "南埠站", "车站", "黄铜钥匙", "车票", "冻雨", "大衣"),
            moods = listOf("sad", "neutral"),
        ),
        StoryCgEntry(
            id = "cg_cet6_02_tide_paper",
            book = "cet6",
            chapterIdx = 0,
            missionIdx = -1,
            beatHint = 5,
            titleZh = "潮纸与一碗白粥",
            titleEn = "Tide Paper and Warm Porridge",
            captionZh = "调度台旁铅封拆开，00:43 的陆线记录紧挨着 00:40 的撤离单，墙上那道盐水潮位线再也藏不住了。",
            filePath = "cg/cg_cet6_02_tide_paper.webp",
            unlockHint = "读至六级第 1 章中段核对潮纸时解锁",
            keywords = listOf("porridge", "bowl", "tide paper", "lead seal", "dispatch", "00:43", "00:40", "clearance", "receipt", "cabinet", "白粥", "潮纸", "铅封", "调度台", "撤离", "回执"),
            speakers = listOf("Su"),
            moods = listOf("think", "neutral"),
        ),
        StoryCgEntry(
            id = "cg_cet6_03_ferry_crossing",
            book = "cet6",
            chapterIdx = 2,
            missionIdx = 0,
            beatHint = 0,
            titleZh = "船尾旧盐秤与红灯",
            titleEn = "Salt Scales at the Stern",
            captionZh = "薄雾与暗潮间，闻芦把旧盐秤挪到船尾，护桩上的红灯映出二十六级浸在海水里的石阶。",
            filePath = "cg/cg_cet6_03_ferry_crossing.webp",
            unlockHint = "第 2 章选择「随闻芦跑最后一趟渡船」进入第 3 章解锁",
            keywords = listOf("ferry", "stern", "scale", "salt scale", "piling", "red lamp", "gangplank", "crossing", "dock", "wharf", "boat", "渡船", "盐秤", "船尾", "护桩", "码头", "渡口"),
            speakers = listOf("Wen Lu", "Qin"),
            moods = listOf("sad", "neutral"),
        ),
        StoryCgEntry(
            id = "cg_cet6_04_gatehouse_lamp",
            book = "cet6",
            chapterIdx = 2,
            missionIdx = 1,
            beatHint = 0,
            titleZh = "发条灯下的三分钟",
            titleEn = "Three Minutes Slow",
            captionZh = "闸房窗台上的发条灯亮起，备用控制箱吐出的机器纸带与梁松的工作本拼出了开闸前的三分钟。",
            filePath = "cg/cg_cet6_04_gatehouse_lamp.webp",
            unlockHint = "第 2 章选择「陪阿岑取回控制箱记录」进入第 3 章解锁",
            keywords = listOf("gatehouse", "lamp", "cabinet", "machine print", "rivet", "notebook", "gauge", "trench", "gate", "sluice", "闸房", "发条灯", "备用柜", "控制箱", "工作本", "开闸"),
            speakers = listOf("Cen", "Liang Song"),
            moods = listOf("think", "sad"),
        ),
        StoryCgEntry(
            id = "cg_cet6_08_school_corridor",
            book = "cet6",
            chapterIdx = 2,
            missionIdx = 2,
            beatHint = 0,
            titleZh = "走廊里晾干的练习簿",
            titleEn = "Notebooks in the Rainy Corridor",
            captionZh = "教室腾给了避潮的街坊，走廊墙上留着童年比个头的铅笔记号与七年前的借读申请。",
            filePath = "cg/cg_cet6_08_school_corridor.webp",
            unlockHint = "第 2 章选择安晴支线进入第 3 章解锁",
            keywords = listOf("school", "corridor", "classroom", "register", "roll call", "children", "notebook", "blackboard", "desk", "学校", "走廊", "教室", "借读", "名册", "点名", "练习簿"),
            speakers = listOf("An Qing"),
            moods = listOf("neutral", "think"),
        ),
        StoryCgEntry(
            id = "cg_cet6_07_clinic_cup",
            book = "cet6",
            chapterIdx = 2,
            missionIdx = 3,
            beatHint = 0,
            titleZh = "第一只干净的杯子",
            titleEn = "The First Clean Cup",
            captionZh = "氧气瓶编号一一系好记号，那只七年前递给呛水街坊的干净茶杯，如今成了最早入诊的时间证词。",
            filePath = "cg/cg_cet6_07_clinic_cup.webp",
            unlockHint = "第 2 章选择「和罗医生转运留观病人」进入第 3 章解锁",
            keywords = listOf("clinic", "doctor", "patient", "oxygen", "cup", "ward", "medicine", "hospital", "observation", "admission", "诊所", "医务室", "罗医生", "病人", "氧气", "茶杯", "留观"),
            speakers = listOf("Luo"),
            moods = listOf("neutral", "sad"),
        ),
        StoryCgEntry(
            id = "cg_cet6_05_cadastral_hearing",
            book = "cet6",
            chapterIdx = 3,
            missionIdx = -1,
            beatHint = 0,
            titleZh = "面向会场的地籍图",
            titleEn = "Turning the Map to the Hall",
            captionZh = "听证会场长桌前，地籍图转向观众，被仓房正门遮住的窄巷与七十三户人家的门牌重见天日。",
            filePath = "cg/cg_cet6_05_cadastral_hearing.webp",
            unlockHint = "抵达六级第 4 章《谁来作证》听证会解锁",
            keywords = listOf("hearing", "council", "map", "cadastral", "clerk", "minutes", "vote", "representative", "microphone", "manifest", "testimony", "听证", "议事会", "地籍图", "表决", "记录员", "会议"),
            moods = listOf("angry", "think"),
        ),
        StoryCgEntry(
            id = "cg_cet6_06_salt_dawn_ending",
            book = "cet6",
            chapterIdx = 5,
            missionIdx = -1,
            beatHint = 0,
            titleZh = "盐线以北的破晓",
            titleEn = "Dawn North of the Salt Line",
            captionZh = "风暴潮退去后的清晨，海堤上的金色霞光照亮平静的海湾，每一条走过的证词都有了落脚处。",
            filePath = "cg/cg_cet6_06_salt_dawn_ending.webp",
            unlockHint = "通关六级任意一条完整结局路线解锁",
            keywords = listOf("dawn", "morning", "sea wall", "bay", "salt pond", "sunlight", "relocation", "new keys", "horizon", "破晓", "清晨", "海堤", "海湾", "盐池", "霞光", "结局"),
            moods = listOf("smile", "neutral"),
        ),
        StoryCgEntry(
            id = "char_lena_winter_coat",
            book = "cet6",
            chapterIdx = 1,
            missionIdx = -1,
            beatHint = 0,
            kind = "char",
            titleZh = "角色特典 · 冬日大衣的 Lena",
            titleEn = "Character Portrait · Lena in Winter Coat",
            captionZh = "手握黄铜钥匙与皮面笔记的冬装 Lena，准备陪同你核对盐线以北的每一条线索。",
            filePath = "cg/char_lena_winter_coat.webp",
            unlockHint = "推进至六级第 2 章《黄铜钥匙只开一扇门》解锁",
            keywords = listOf("notebook", "key", "check", "read", "evidence", "draft", "essay", "letter", "form", "sleeve", "笔记", "核对", "线索", "证据", "草稿", "信件"),
            speakers = listOf("Lena"),
            moods = listOf("think", "neutral"),
        ),
        StoryCgEntry(
            id = "char_lena_umbrella_smile",
            book = "cet6",
            chapterIdx = 4,
            missionIdx = -1,
            beatHint = 0,
            kind = "char",
            titleZh = "角色特典 · 雨后晴朗的 Lena",
            titleEn = "Character Portrait · Lena After the Rain",
            captionZh = "收起透明雨伞露出温和微笑的 Lena，见证你在听证与表决前的最终抉择。",
            filePath = "cg/char_lena_umbrella_smile.webp",
            unlockHint = "推进至六级第 5 章解锁",
            keywords = listOf("umbrella", "smile", "warm", "thank", "laugh", "glad", "relief", "hope", "clear", "rain", "雨伞", "微笑", "温暖", "感谢", "晴朗", "希望"),
            speakers = listOf("Lena"),
            moods = listOf("smile", "blush"),
        ),
    )

    fun cgsForBook(book: String, manifest: StoryPackManifest?): List<StoryCgEntry> {
        val normalizedBook = if (book == "cet6_full") "cet6" else book
        val base = bundledCgs.filter { it.book == normalizedBook }
        val extra = manifest?.cgs.orEmpty().map { item ->
            StoryCgEntry(
                id = item.id,
                book = normalizedBook,
                chapterIdx = item.chapterIdx,
                missionIdx = item.missionIdx,
                beatHint = item.beatHint,
                kind = item.kind.ifBlank { "cg" },
                titleZh = item.titleZh.ifBlank { item.id },
                titleEn = item.titleEn,
                captionZh = item.captionZh,
                filePath = item.filePath,
                isBundled = false,
                unlockHint = item.unlockHint.ifBlank {
                    if (item.chapterIdx >= 0) "推进第 ${item.chapterIdx + 1} 章剧情解锁"
                    else if (item.kind == "char") "阅读本册角色对话解锁"
                    else "阅读本册剧情场景解锁"
                },
                keywords = item.keywords,
                speakers = item.speakers,
                moods = item.moods,
            )
        }
        val byId = LinkedHashMap<String, StoryCgEntry>()
        for (c in base) byId[c.id] = c
        for (c in extra) byId[c.id] = c
        return byId.values.toList()
    }

    const val ART_STYLE_ANIME = "anime"
    const val ART_STYLE_CLASSIC = "classic"

    private data class CompiledEntry(
        val entry: StoryCgEntry,
        val asciiRegexes: List<Regex>,
        val rawKeywords: List<String>,
        val speakersLower: Set<String>,
        val moodsLower: Set<String>,
    )

    private fun compileEntries(entries: List<StoryCgEntry>): List<CompiledEntry> = entries.map { e ->
        val ascii = mutableListOf<Regex>()
        val raw = mutableListOf<String>()
        for (kw in e.keywords) {
            val clean = kw.trim().lowercase()
            if (clean.isEmpty()) continue
            if (clean.all { it.code < 128 } && !clean.contains(' ') && clean.length >= 3) {
                ascii.add(Regex("\\b${Regex.escape(clean)}\\w*\\b"))
            } else {
                raw.add(clean)
            }
        }
        CompiledEntry(
            entry = e,
            asciiRegexes = ascii,
            rawKeywords = raw,
            speakersLower = e.speakers.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet(),
            moodsLower = e.moods.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet(),
        )
    }

    private val compiledCache = java.util.concurrent.ConcurrentHashMap<String, List<CompiledEntry>>()

    private fun compileEntriesCached(cacheKey: String, entries: List<StoryCgEntry>): List<CompiledEntry> {
        return compiledCache.getOrPut(cacheKey) { compileEntries(entries) }
    }

    /** 独立的永久收藏解锁资格判定：避免跨章语义借用提前剧透或误解锁其他支线/结局 CG。 */
    fun canUnlockCgOnBeat(cg: StoryCgEntry, path: List<Int>): Boolean {
        val chapterIdx = path.size
        val missionIdx = path.getOrNull(1) ?: -1
        if (cg.chapterIdx >= 0 && cg.chapterIdx != chapterIdx) return false
        if (cg.missionIdx != -1 && (chapterIdx < 2 || cg.missionIdx != missionIdx)) return false
        return true
    }

    /**
     * 整章语义驱动配图规划器（精致二次元模式核心）：
     * 1. 严格剧透隔离：非结局章绝不展示结局 CG，未选支线/不同支线绝不串台他线专属 CG；
     * 2. 结合当前句子的真实关键词、说话人、情绪、章节支线归属与灵动防停滞衰减，
     *    确定性地为整章每一句匹配最贴合内容的二次元 CG/场景/角色图；
     * 3. 前后翻页（上一句/下一句）结果完全一致，下载 100+ 扩展图包后自动全量参与匹配。
     */
    fun planAnimeArtForChapter(
        book: String,
        path: List<Int>,
        beats: List<GalBeat>,
        manifest: StoryPackManifest?,
        packRev: Int = 0,
    ): List<StoryCgEntry?> {
        if (beats.isEmpty()) return emptyList()
        val allBookCgs = cgsForBook(book, manifest)
        if (allBookCgs.isEmpty()) return List(beats.size) { null }

        val chapterIdx = path.size
        val missionIdx = path.getOrNull(1) ?: -1
        val normalizedBook = if (book == "cet6_full") "cet6" else book
        val cacheKey = "$normalizedBook:r$packRev:${manifest?.version ?: 0}:${allBookCgs.size}:${allBookCgs.lastOrNull()?.id.orEmpty()}"
        val compiledAll = compileEntriesCached(cacheKey, allBookCgs)
        // 剧透与支线资格过滤：非结局章隐藏结局专属 CG；未选支线或已选其他支线时排除他线专属 CG
        val compiled = compiledAll.filter { c ->
            val e = c.entry
            val isEndingSpoiler = e.chapterIdx == 5 && e.kind == "cg" && chapterIdx < 5
            val isWrongMission = e.missionIdx != -1 && (missionIdx == -1 || e.missionIdx != missionIdx)
            !isEndingSpoiler && !isWrongMission
        }
        if (compiled.isEmpty()) return List(beats.size) { null }

        val result = ArrayList<StoryCgEntry?>(beats.size)
        val lastUsedBeat = HashMap<String, Int>()
        var current: CompiledEntry? = null
        var dwell = 0

        for (i in beats.indices) {
            val beat = beats[i]
            val textLower = "${beat.en} ${beat.zh}".lowercase()
            val speakerLower = beat.speakerName?.trim()?.lowercase().orEmpty()
            val moodLower = beat.mood.trim().lowercase()

            var best: CompiledEntry = compiled.first()
            var bestScore = Int.MIN_VALUE
            var currentScore = Int.MIN_VALUE

            for (c in compiled) {
                val e = c.entry
                var score = 0

                // 1. 章节与支线归属（当前章与通用图优先，他章非关键图仅作弱兜底）
                if (e.missionIdx != -1 && e.missionIdx == missionIdx && e.chapterIdx == chapterIdx) {
                    score += 24
                } else if (e.chapterIdx == chapterIdx) {
                    score += 16
                } else if (e.chapterIdx == -1) {
                    score += 8
                } else if (e.missionIdx != -1 && chapterIdx < 2) {
                    score -= 10
                }

                // 2. 强锚定关键节拍（章节开场或核心桥段首句强锚定，次句轻微延续，不压过正文语义切换）
                if (e.chapterIdx == chapterIdx &&
                    (e.missionIdx == -1 || e.missionIdx == missionIdx) &&
                    e.beatHint >= 0
                ) {
                    if (i == e.beatHint) score += 44
                    else if (i == e.beatHint + 1) score += 16
                }

                // 3. 语义关键词匹配（正文提到真实地点/物件/事件立刻贴合）
                var kwHits = 0
                for (rx in c.asciiRegexes) {
                    if (rx.containsMatchIn(textLower)) kwHits++
                }
                for (sub in c.rawKeywords) {
                    if (textLower.contains(sub)) kwHits++
                }
                if (kwHits > 0) {
                    score += (18 + (kwHits - 1) * 11).coerceAtMost(54)
                }

                // 4. 说话人与情绪贴合（对话句切对应角色二次元特写/神态）
                if (speakerLower.isNotEmpty() && speakerLower in c.speakersLower) {
                    score += 20
                }
                if (moodLower.isNotEmpty() && moodLower in c.moodsLower) {
                    score += 7
                }

                // 5. 灵动防停滞与新鲜度：驻留超过 4 句即逐步衰减（即便持续命中弱词也不僵死在一张图上）
                val prevUse = lastUsedBeat[e.id]
                if (c.entry.id == current?.entry?.id) {
                    if (dwell < 2) score += 6
                    else if (dwell >= 5) score -= ((dwell - 4) * 5).coerceAtMost(28)
                } else if (prevUse != null && i - prevUse <= 10) {
                    score -= 14
                }

                if (c.entry.id == current?.entry?.id) {
                    currentScore = score
                }
                if (score > bestScore) {
                    bestScore = score
                    best = c
                }
            }

            val chosen = if (current == null) {
                dwell = 1
                best
            } else if (best.entry.id == current.entry.id) {
                dwell++
                current
            } else {
                val strongSemanticJump = bestScore >= currentScore + 14
                val steadySwitch = dwell >= 2 && bestScore >= currentScore + 5
                val refreshSwitch = dwell >= 6 && bestScore >= currentScore - 2
                if (strongSemanticJump || steadySwitch || refreshSwitch) {
                    dwell = 1
                    best
                } else {
                    dwell++
                    current
                }
            }

            current = chosen
            lastUsedBeat[chosen.entry.id] = i
            result.add(chosen.entry)
        }
        return result
    }

    /** 轻量单拍查询（兼容旧调用与单元测试）。 */
    fun matchCgForBeat(
        book: String,
        path: List<Int>,
        beatIdx: Int,
        manifest: StoryPackManifest?,
    ): StoryCgEntry? {
        val allBookCgs = cgsForBook(book, manifest)
        if (allBookCgs.isEmpty()) return null
        val chapterIdx = path.size
        val missionIdx = path.getOrNull(1) ?: -1
        val chapterCgs = allBookCgs
            .filter { cg -> cg.chapterIdx == chapterIdx && (cg.missionIdx == -1 || cg.missionIdx == missionIdx) }
            .sortedWith(compareBy<StoryCgEntry> { if (it.beatHint < 0) Int.MAX_VALUE else it.beatHint }.thenByDescending { it.missionIdx })

        val portraits = allBookCgs.filter { it.kind == "char" || it.id.startsWith("char_") }
        if (chapterCgs.isEmpty()) {
            val pool = portraits.ifEmpty { allBookCgs }
            return pool[(beatIdx / 10) % pool.size]
        }

        val anchored = chapterCgs.filter { it.beatHint >= 0 }
        if (anchored.isNotEmpty()) {
            val lastHint = anchored.maxOf { it.beatHint }
            val landmarkEnd = lastHint + 6
            if (beatIdx <= landmarkEnd) {
                return anchored.lastOrNull { it.beatHint <= beatIdx } ?: anchored.first()
            }
            val rotation = if (chapterCgs.size >= 4) chapterCgs else (chapterCgs + portraits).distinctBy { it.id }
            val step = ((beatIdx - landmarkEnd - 1) / 10) + chapterCgs.size
            return rotation[step % rotation.size]
        }
        return chapterCgs[(beatIdx / 8) % chapterCgs.size]
    }

    /** 生成当前词书的扩充多维剧情任务清单（主线推进 / 支线探索 / CG 收集 / 语境拼写）。 */
    fun evaluateBookQuests(
        book: String,
        routeSave: BookRouteSave,
        journalEntries: List<List<kotlinx.serialization.json.JsonPrimitive>>,
        unlockedCgs: Set<String>,
        allBookCgs: List<StoryCgEntry>,
    ): List<StoryQuest> {
        val chapterReached = (routeSave.path.size + 1).coerceAtMost(6)
        val completedRoutes = routeSave.completed.size
        val distinctMissions = buildSet {
            routeSave.path.getOrNull(1)?.let { add(it) }
            routeSave.completed.forEach { p -> p.getOrNull(1)?.let { add(it) } }
        }.size
        val cgCount = allBookCgs.size.coerceAtLeast(1)
        val unlockedInBook = allBookCgs.count { it.id in unlockedCgs }
        val journalCorrectWords = journalEntries.count { row ->
            val ok = row.getOrNull(2)?.content?.toLongOrNull() ?: 0L
            ok > 0L
        }
        val bookLabel = BOOK_LABELS[book] ?: book

        return listOf(
            StoryQuest(
                id = "$book:q_ch3",
                title = "深入调查（抵达第 3 章）",
                subtitle = "在《$bookLabel》主线中完成前两章抉择并展开现场调查",
                current = chapterReached.coerceAtMost(3),
                target = 3,
                category = "主线",
            ),
            StoryQuest(
                id = "$book:q_route1",
                title = "首次通关一条完整结局",
                subtitle = "走完第 1~6 章完整路线并见证结局",
                current = completedRoutes.coerceAtMost(1),
                target = 1,
                category = "主线",
            ),
            StoryQuest(
                id = "$book:q_missions4",
                title = "走遍 4 条不同支线视角",
                subtitle = "在第 2 章分别跟随 4 位关键人物收集完整证词",
                current = distinctMissions,
                target = 4,
                category = "支线探索",
            ),
            StoryQuest(
                id = "$book:q_routes12",
                title = "半数命运分叉达成（12/24 结局）",
                subtitle = "通过章节回溯体验不同立场带来的后果差异",
                current = completedRoutes.coerceAtMost(12),
                target = 12,
                category = "支线探索",
            ),
            StoryQuest(
                id = "$book:q_cg_first",
                title = "收录首张剧情 CG",
                subtitle = "推进剧情触发精美全幅 CG 演出并收入画廊",
                current = unlockedInBook.coerceAtMost(1),
                target = 1,
                category = "CG收集",
            ),
            StoryQuest(
                id = "$book:q_cg_all",
                title = "集齐当前已安装的全部 CG（$unlockedInBook/$cgCount）",
                subtitle = "下载扩展图包后会自动追加至 100+ 收集目标",
                current = unlockedInBook,
                target = cgCount,
                category = "CG收集",
            ),
            StoryQuest(
                id = "$book:q_journal15",
                title = "语境任务簿拼写达人（15 词）",
                subtitle = "在剧情语境任务簿中正确拼出 15 个章节重点词",
                current = journalCorrectWords.coerceAtMost(15),
                target = 15,
                category = "语境任务",
            ),
        )
    }
}
