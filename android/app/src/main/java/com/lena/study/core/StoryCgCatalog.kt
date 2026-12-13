package com.lena.study.core

data class StoryCgEntry(
    val id: String,
    val book: String,
    val chapterIdx: Int, // 0..5
    val missionIdx: Int = -1, // -1 表示任意路线均触发；0..3 绑定对应主线支线
    val beatHint: Int = 0, // 建议展示该 CG 的节拍下标
    val titleZh: String,
    val titleEn: String,
    val captionZh: String,
    val filePath: String, // 相对 art/story/ 或扩展图包根目录
    val isBundled: Boolean = true,
    val unlockHint: String,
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
        ),
        StoryCgEntry(
            id = "char_lena_winter_coat",
            book = "cet6",
            chapterIdx = 1,
            missionIdx = -1,
            beatHint = 0,
            titleZh = "角色特典 · 冬日大衣的 Lena",
            titleEn = "Character Portrait · Lena in Winter Coat",
            captionZh = "手握黄铜钥匙与皮面笔记的冬装 Lena，准备陪同你核对盐线以北的每一条线索。",
            filePath = "cg/char_lena_winter_coat.webp",
            unlockHint = "推进至六级第 2 章《黄铜钥匙只开一扇门》解锁",
        ),
        StoryCgEntry(
            id = "char_lena_umbrella_smile",
            book = "cet6",
            chapterIdx = 4,
            missionIdx = -1,
            beatHint = 0,
            titleZh = "角色特典 · 雨后晴朗的 Lena",
            titleEn = "Character Portrait · Lena After the Rain",
            captionZh = "收起透明雨伞露出温和微笑的 Lena，见证你在听证与表决前的最终抉择。",
            filePath = "cg/char_lena_umbrella_smile.webp",
            unlockHint = "推进至六级第 5 章解锁",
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
                titleZh = item.titleZh.ifBlank { item.id },
                titleEn = item.titleEn,
                captionZh = item.captionZh,
                filePath = item.filePath,
                isBundled = false,
                unlockHint = item.unlockHint.ifBlank { "推进第 ${item.chapterIdx + 1} 章剧情解锁" },
            )
        }
        val byId = LinkedHashMap<String, StoryCgEntry>()
        for (c in base) byId[c.id] = c
        for (c in extra) byId[c.id] = c
        return byId.values.toList()
    }

    const val ART_STYLE_ANIME = "anime"
    const val ART_STYLE_CLASSIC = "classic"

    /**
     * 精致二次元独立模式下的章节画面解析：
     * - 绝不回落到经典漫画式立绘；
     * - 关键节点优先精准命中对应章节 CG（如第 1 章 0..4 句车站冻雨、5..11 句潮纸）；
     * - 后续长章节在本章 CG 与二次元角色特典池内每 10 句平滑轮换，扩展 100+ 图包后自动全量生效；
     * - 若该词书暂未安装二次元图包则返回 null（仅展示清透场景底图，同样不混入漫画立绘）。
     */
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
            .sortedWith(compareBy<StoryCgEntry> { it.beatHint }.thenByDescending { it.missionIdx })

        val portraits = allBookCgs.filter { it.id.startsWith("char_") }
        if (chapterCgs.isEmpty()) {
            val pool = portraits.ifEmpty { allBookCgs }
            return pool[(beatIdx / 10) % pool.size]
        }

        val lastHint = chapterCgs.maxOf { it.beatHint }
        val landmarkEnd = lastHint + 6
        if (beatIdx <= landmarkEnd) {
            return chapterCgs.lastOrNull { it.beatHint <= beatIdx } ?: chapterCgs.first()
        }

        // 越过关键节点后，在本章 CG + 角色特典中每 10 句轮换（若本章已有 4+ 张扩展 CG 则直接轮播本章 CG）
        val rotation = if (chapterCgs.size >= 4) {
            chapterCgs
        } else {
            (chapterCgs + portraits).distinctBy { it.id }
        }
        val step = ((beatIdx - landmarkEnd - 1) / 10) + chapterCgs.size
        return rotation[step % rotation.size]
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
