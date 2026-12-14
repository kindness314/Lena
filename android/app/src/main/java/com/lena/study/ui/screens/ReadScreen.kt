package com.lena.study.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lena.study.core.*
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val GID_REGEX = Regex("ebooks/(\\d+)")

private data class ShelfFilterState(
    val key: Any? = null,
    val items: List<ArticleSummary> = emptyList(),
    val books: List<BookShelfGroup> = emptyList(),
)

private enum class ReadSubTab(val label: String) {
    BOOKS("小说书架"),
    FEED("英文资讯"),
    IMPORTED("自导入"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadScreen(
    vm: LenaViewModel,
    ui: LenaUiState,
    onImportTextFile: () -> Unit,
) {
    var subTabName by rememberSaveable { mutableStateOf(ReadSubTab.BOOKS.name) }
    val subTab = ReadSubTab.entries.firstOrNull { it.name == subTabName } ?: ReadSubTab.BOOKS
    var openedArticleId by rememberSaveable { mutableStateOf<String?>(null) }
    var openedArticleSource by rememberSaveable { mutableStateOf("book") }
    var openedBookKey by rememberSaveable { mutableStateOf<String?>(null) }
    var openedArticle by remember { mutableStateOf<Article?>(null) }
    var loadingArticle by remember { mutableStateOf(false) }

    // 提升书架筛选与排序状态至 ReadScreen，打开书目/文章返回或切换子标签均不丢失筛选条件
    var shelfQuery by rememberSaveable { mutableStateOf("") }
    var shelfEraName by rememberSaveable { mutableStateOf(ShelfEraFilter.ALL.name) }
    var shelfCat by rememberSaveable { mutableStateOf("全部") }
    var shelfLevel by rememberSaveable { mutableStateOf("全部") }
    var shelfLengthName by rememberSaveable { mutableStateOf(ShelfLengthFilter.ALL.name) }
    var shelfStatusName by rememberSaveable { mutableStateOf(ShelfReadStatusFilter.ALL.name) }
    var shelfOnlyTranslated by rememberSaveable { mutableStateOf(false) }
    var shelfSortName by rememberSaveable { mutableStateOf(ShelfSortMode.MODERN_FIRST.name) }
    var shelfGroupByBook by rememberSaveable { mutableStateOf(true) }
    var shelfShowFilters by rememberSaveable { mutableStateOf(false) }
    var openArticleJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    val totalBookCount = remember(ui.articlesIndex) {
        ui.articlesIndex.map { ArticleShelfFilter.bookKeyOf(it) }.distinct().size
    }

    // 切 Tab 或旋转屏幕后按 ID 自动恢复正在阅读的文章（不把整篇文章放进 Bundle）
    LaunchedEffect(openedArticleId) {
        val id = openedArticleId
        if (id == null) {
            openedArticle = null
            return@LaunchedEffect
        }
        if (openedArticle?.id == id) return@LaunchedEffect
        loadingArticle = true
        val loaded = runCatching { vm.loadArticle(id) }.getOrNull()
        loadingArticle = false
        if (loaded != null) {
            openedArticle = loaded
        } else {
            openedArticleId = null
            vm.showToast("未找到该文章，可能已被删除或读取失败")
        }
    }

    fun cancelPendingOpen() {
        openArticleJob?.cancel()
        openArticleJob = null
        loadingArticle = false
    }

    fun openArticleById(id: String, sourceHint: String) {
        openArticleJob?.cancel()
        openArticleJob = scope.launch {
            loadingArticle = true
            try {
                val art = runCatching { vm.loadArticle(id) }.getOrNull()
                if (art != null) {
                    openedArticleSource = sourceHint
                    openedArticle = art
                    openedArticleId = art.id
                } else {
                    vm.showToast("无法打开该文章，可能已被移除或读取失败")
                }
            } finally {
                loadingArticle = false
            }
        }
    }

    BackHandler(enabled = openedArticleId != null || openedBookKey != null || loadingArticle) {
        cancelPendingOpen()
        if (openedArticleId != null) {
            openedArticleId = null
            openedArticle = null
        } else if (openedBookKey != null) {
            openedBookKey = null
        }
    }

    if (openedArticle != null) {
        ArticleReaderView(
            article = openedArticle!!,
            sourceType = openedArticleSource,
            vm = vm,
            ui = ui,
            onBack = {
                cancelPendingOpen()
                openedArticleId = null
                openedArticle = null
            },
        )
        return
    }

    // 书内选分段目录页（进程重建恢复时若索引尚未就绪则等待加载，绝不误清 openedBookKey）
    if (openedBookKey != null) {
        if (ui.articlesIndex.isEmpty() && ui.readerError == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }
        val bookChapters = remember(ui.articlesIndex, openedBookKey) {
            ui.articlesIndex.filter { ArticleShelfFilter.bookKeyOf(it) == openedBookKey }
        }
        if (bookChapters.isNotEmpty()) {
            BookChaptersView(
                chapters = bookChapters,
                ui = ui,
                loadingArticle = loadingArticle,
                onOpenChapter = { id -> openArticleById(id, "book") },
                onBack = {
                    cancelPendingOpen()
                    openedBookKey = null
                },
            )
            return
        } else {
            openedBookKey = null
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            title = {
                Text(
                    text = when (subTab) {
                        ReadSubTab.BOOKS -> if (totalBookCount > 0) "书架 · $totalBookCount 本（${ui.articlesIndex.size} 节）" else "书架"
                        ReadSubTab.FEED -> "英文资讯 · ${ui.feed.size} 篇"
                        ReadSubTab.IMPORTED -> "自导入文档 · ${ui.importedArticles.size} 篇"
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            },
        )

        SecondaryTabRow(
            selectedTabIndex = ReadSubTab.entries.indexOf(subTab),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            ReadSubTab.entries.forEach { tab ->
                Tab(
                    selected = subTab == tab,
                    onClick = { subTabName = tab.name },
                    text = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                )
            }
        }

        if (loadingArticle) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (ui.readerError != null && subTab != ReadSubTab.IMPORTED) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("加载失败：${ui.readerError}", color = MaterialTheme.colorScheme.error)
                    Button(onClick = { vm.ensureReaderLoaded(forceRetry = true) }) { Text("重新加载") }
                }
            }
            return
        }

        when (subTab) {
            ReadSubTab.BOOKS -> BookshelfPane(
                ui = ui,
                totalBookCount = totalBookCount,
                query = shelfQuery,
                onQueryChange = { shelfQuery = it },
                eraName = shelfEraName,
                onEraChange = { shelfEraName = it },
                selectedCat = shelfCat,
                onCatChange = { shelfCat = it },
                selectedLevel = shelfLevel,
                onLevelChange = { shelfLevel = it },
                lengthName = shelfLengthName,
                onLengthChange = { shelfLengthName = it },
                statusName = shelfStatusName,
                onStatusChange = { shelfStatusName = it },
                onlyTranslated = shelfOnlyTranslated,
                onOnlyTranslatedChange = { shelfOnlyTranslated = it },
                sortName = shelfSortName,
                onSortChange = { shelfSortName = it },
                groupByBook = shelfGroupByBook,
                onGroupByBookChange = { shelfGroupByBook = it },
                showFilterPanel = shelfShowFilters,
                onShowFilterPanelChange = { shelfShowFilters = it },
                onResetFilters = {
                    shelfQuery = ""
                    shelfEraName = ShelfEraFilter.ALL.name
                    shelfCat = "全部"
                    shelfLevel = "全部"
                    shelfLengthName = ShelfLengthFilter.ALL.name
                    shelfStatusName = ShelfReadStatusFilter.ALL.name
                    shelfOnlyTranslated = false
                    shelfSortName = ShelfSortMode.MODERN_FIRST.name
                },
                onOpenBook = { key -> openedBookKey = key },
                onOpenId = { id, src -> openArticleById(id, src) },
            )
            ReadSubTab.FEED -> FeedListPane(
                ui = ui,
                onOpen = { entry ->
                    openedArticleSource = "feed"
                    openedArticle = Article(
                        id = entry.id,
                        title = entry.title,
                        author = entry.author,
                        source = entry.source,
                        url = entry.url,
                        license = entry.license,
                        category = entry.topic,
                        paragraphs = entry.paragraphs,
                    )
                    openedArticleId = entry.id
                },
            )
            ReadSubTab.IMPORTED -> ImportedArticlesPane(
                vm = vm,
                ui = ui,
                onImportTextFile = onImportTextFile,
                onOpen = { imp ->
                    openedArticleSource = "imported"
                    openedArticle = imp.toArticle()
                    openedArticleId = imp.id
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookshelfPane(
    ui: LenaUiState,
    totalBookCount: Int,
    query: String,
    onQueryChange: (String) -> Unit,
    eraName: String,
    onEraChange: (String) -> Unit,
    selectedCat: String,
    onCatChange: (String) -> Unit,
    selectedLevel: String,
    onLevelChange: (String) -> Unit,
    lengthName: String,
    onLengthChange: (String) -> Unit,
    statusName: String,
    onStatusChange: (String) -> Unit,
    onlyTranslated: Boolean,
    onOnlyTranslatedChange: (Boolean) -> Unit,
    sortName: String,
    onSortChange: (String) -> Unit,
    groupByBook: Boolean,
    onGroupByBookChange: (Boolean) -> Unit,
    showFilterPanel: Boolean,
    onShowFilterPanelChange: (Boolean) -> Unit,
    onResetFilters: () -> Unit,
    onOpenBook: (String) -> Unit,
    onOpenId: (String, String) -> Unit,
) {
    var debouncedQuery by remember { mutableStateOf(query) }

    LaunchedEffect(query) {
        if (query.isEmpty()) {
            debouncedQuery = ""
        } else {
            delay(140L)
            debouncedQuery = query
        }
    }

    val eraFilter = ShelfEraFilter.entries.firstOrNull { it.name == eraName } ?: ShelfEraFilter.ALL
    val lengthFilter = ShelfLengthFilter.entries.firstOrNull { it.name == lengthName } ?: ShelfLengthFilter.ALL
    val statusFilter = ShelfReadStatusFilter.entries.firstOrNull { it.name == statusName } ?: ShelfReadStatusFilter.ALL
    val sortMode = ShelfSortMode.entries.firstOrNull { it.name == sortName } ?: ShelfSortMode.MODERN_FIRST

    val criteria = remember(debouncedQuery, eraFilter, selectedCat, selectedLevel, lengthFilter, statusFilter, onlyTranslated, sortMode) {
        ShelfFilterCriteria(
            query = debouncedQuery,
            era = eraFilter,
            category = selectedCat,
            level = selectedLevel,
            length = lengthFilter,
            status = statusFilter,
            onlyTranslated = onlyTranslated,
            sortMode = sortMode,
        )
    }

    val eraCounts = remember(ui.articlesIndex, groupByBook) {
        if (groupByBook) {
            val modernBooks = ui.articlesIndex.filter { it.era == "现代" }.map { ArticleShelfFilter.bookKeyOf(it) }.distinct().size
            modernBooks to (totalBookCount - modernBooks).coerceAtLeast(0)
        } else {
            val modern = ui.articlesIndex.count { it.era == "现代" }
            modern to (ui.articlesIndex.size - modern)
        }
    }

    val categoriesWithCount = remember(ui.articlesIndex, eraFilter, groupByBook) {
        val base = when (eraFilter) {
            ShelfEraFilter.ALL -> ui.articlesIndex
            ShelfEraFilter.MODERN -> ui.articlesIndex.filter { it.era == "现代" }
            ShelfEraFilter.CLASSIC -> ui.articlesIndex.filter { it.era != "现代" }
        }
        if (groupByBook) {
            val seenPerCat = LinkedHashMap<String, MutableSet<String>>()
            val allKeys = HashSet<String>()
            for (a in base) {
                val bk = ArticleShelfFilter.bookKeyOf(a)
                allKeys.add(bk)
                if (a.category.isNotBlank()) seenPerCat.getOrPut(a.category) { HashSet() }.add(bk)
            }
            listOf("全部" to allKeys.size) + seenPerCat.entries.sortedByDescending { it.value.size }.map { it.key to it.value.size }
        } else {
            val counts = LinkedHashMap<String, Int>()
            for (a in base) {
                if (a.category.isNotBlank()) counts[a.category] = (counts[a.category] ?: 0) + 1
            }
            listOf("全部" to base.size) + counts.entries.sortedByDescending { it.value }.map { it.key to it.value }
        }
    }

    val filterKey = remember(ui.articlesIndex, criteria, ui.nativePrefs.readerPositions, ui.state.reads, ui.targets, ui.state.words) {
        listOf(ui.articlesIndex.size, criteria, ui.nativePrefs.readerPositions, ui.state.reads, ui.targets.size, ui.state.words.size)
    }
    val filterState by produceState(
        initialValue = ShelfFilterState(),
        filterKey,
    ) {
        val (items, books) = withContext(Dispatchers.Default) {
            val filteredItems = ArticleShelfFilter.filterAndSort(
                articles = ui.articlesIndex,
                criteria = criteria,
                positions = ui.nativePrefs.readerPositions,
                reads = ui.state.reads,
                targets = ui.targets,
                wordsState = ui.state.words,
            )
            val groupedBooks = ArticleShelfFilter.groupIntoBooks(
                articles = ui.articlesIndex,
                criteria = criteria,
                positions = ui.nativePrefs.readerPositions,
                reads = ui.state.reads,
                targets = ui.targets,
                wordsState = ui.state.words,
            )
            filteredItems to groupedBooks
        }
        value = ShelfFilterState(key = filterKey, items = items, books = books)
    }
    val filterReady = filterState.key == filterKey
    val filtered = filterState.items
    val filteredBooks = filterState.books
    val gridState = rememberLazyGridState()
    LaunchedEffect(criteria, groupByBook) {
        if (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0) {
            gridState.scrollToItem(0)
        }
    }

    val lastReadId = ui.nativePrefs.readerLastId
    val lastReadTitle = ui.nativePrefs.readerLastTitle
    val lastReadSource = ui.nativePrefs.readerLastSource.ifBlank { "book" }
    val lastPos = ui.nativePrefs.readerPositions[lastReadId]

    Column(modifier = Modifier.fillMaxSize()) {
        if (lastReadId.isNotBlank() && lastReadTitle.isNotBlank()) {
            val paraLabel = if (lastPos != null) {
                if (lastPos.completed) "已读完" else "第 ${lastPos.paraIndex + 1} 段"
            } else "继续"
            val srcBadge = when (lastReadSource) {
                "feed" -> "英文资讯"
                "imported" -> "自导入"
                else -> "小说"
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clickable { onOpenId(lastReadId, lastReadSource) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("继续阅读 · $srcBadge", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = lastReadTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(
                        text = paraLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "清空搜索")
                    }
                }
            },
            placeholder = { Text("搜中文/英文书名、作者、题材（共 $totalBookCount 本）") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )

        // 第一排：按书/按节切换 + 时代风格切换 + 多维筛选面板开关 + 生词适配快捷排序
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                FilterChip(
                    selected = groupByBook,
                    onClick = { onGroupByBookChange(!groupByBook) },
                    label = { Text(if (groupByBook) "按书聚合" else "按节平铺") },
                )
            }
            item {
                val allCount = if (groupByBook) totalBookCount else ui.articlesIndex.size
                FilterChip(
                    selected = eraFilter == ShelfEraFilter.ALL,
                    onClick = { onEraChange(ShelfEraFilter.ALL.name) },
                    label = { Text("全部 ($allCount)") },
                )
            }
            item {
                FilterChip(
                    selected = eraFilter == ShelfEraFilter.MODERN,
                    onClick = { onEraChange(ShelfEraFilter.MODERN.name) },
                    label = { Text("现代故事 (${eraCounts.first})") },
                )
            }
            item {
                FilterChip(
                    selected = eraFilter == ShelfEraFilter.CLASSIC,
                    onClick = { onEraChange(ShelfEraFilter.CLASSIC.name) },
                    label = { Text("经典名著 (${eraCounts.second})") },
                )
            }
            item {
                val activeN = criteria.activeFilterCount
                FilterChip(
                    selected = showFilterPanel,
                    onClick = { onShowFilterPanelChange(!showFilterPanel) },
                    label = {
                        val prefix = if (showFilterPanel) "收起筛选" else "筛选与排序"
                        Text(if (activeN > 0) "$prefix · $activeN" else prefix)
                    },
                )
            }
            item {
                FilterChip(
                    selected = sortMode == ShelfSortMode.FIT,
                    onClick = {
                        onSortChange(if (sortMode == ShelfSortMode.FIT) ShelfSortMode.MODERN_FIRST.name else ShelfSortMode.FIT.name)
                    },
                    label = { Text("最适合我") },
                )
            }
        }

        // 第二排：题材分类（带实时匹配篇数）
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(categoriesWithCount, key = { it.first }) { (cat, cnt) ->
                FilterChip(
                    selected = selectedCat == cat,
                    onClick = { onCatChange(cat) },
                    label = { Text(if (cat == "全部") "全部题材" else "$cat $cnt") },
                )
            }
        }

        // 可折叠多维筛选与排序面板（限高可滚，确保小屏/横屏/大字体不挤压结果网格）
        if (showFilterPanel) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("难度", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("全部", "轻松", "适中", "挑战").forEach { lvl ->
                            FilterChip(
                                selected = selectedLevel == lvl,
                                onClick = { onLevelChange(lvl) },
                                label = { Text(lvl, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                        FilterChip(
                            selected = onlyTranslated,
                            onClick = { onOnlyTranslatedChange(!onlyTranslated) },
                            label = { Text("仅有中译", style = MaterialTheme.typography.labelSmall) },
                        )
                    }

                    Text("篇幅与阅读状态", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ShelfLengthFilter.entries.forEach { lf ->
                            FilterChip(
                                selected = lengthFilter == lf,
                                onClick = { onLengthChange(lf.name) },
                                label = { Text(lf.label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ShelfReadStatusFilter.entries.forEach { sf ->
                            FilterChip(
                                selected = statusFilter == sf,
                                onClick = { onStatusChange(sf.name) },
                                label = { Text(sf.label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    Text("排序方式", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ShelfSortMode.entries.forEach { sm ->
                            FilterChip(
                                selected = sortMode == sm,
                                onClick = { onSortChange(sm.name) },
                                label = { Text(sm.label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }
            }
        }

        // 结果统计与一键重置行
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when {
                    !filterReady -> "正在筛选 $totalBookCount 本书库…"
                    groupByBook -> "匹配 ${filteredBooks.size} / $totalBookCount 本（${filtered.size} 节）· ${sortMode.label}"
                    else -> "匹配 ${filtered.size} / ${ui.articlesIndex.size} 节 · ${sortMode.label}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (criteria.hasAnyFilter) {
                Text(
                    text = "重置筛选",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onResetFilters() },
                )
            }
        }

        val currentEmpty = if (groupByBook) filteredBooks.isEmpty() else filtered.isEmpty()
        if (!filterReady && ui.articlesIndex.isNotEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(strokeWidth = 2.dp)
            }
        } else if (currentEmpty && ui.articlesIndex.isNotEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("没有符合当前筛选条件的作品", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("可放宽难度、篇幅或译文筛选条件再试。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilledTonalButton(onClick = onResetFilters) { Text("一键重置筛选") }
                }
            }
        } else if (groupByBook) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 104.dp),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(filteredBooks, key = { it.bookKey }) { book ->
                    val hasCover = book.gid != null && book.gid in ui.coverGids
                    val progressTag = when {
                        book.completedCount >= book.chapters.size -> "已读完"
                        book.readingCount > 0 || book.completedCount > 0 -> "已读 ${book.completedCount}/${book.chapters.size} 节"
                        else -> "${book.chapters.size} 节 · ${book.level}"
                    }
                    Column(
                        modifier = Modifier.clickable { onOpenBook(book.bookKey) },
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.72f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (hasCover) {
                                AsyncImage(
                                    model = "file:///android_asset/art/covers/${book.gid}.webp",
                                    contentDescription = book.displayTitleZh,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(book.category.ifBlank { "经典" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(book.displayTitleZh, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (book.era == "现代") {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xCC7B2C42),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(5.dp),
                                ) {
                                    Text(
                                        text = "现代",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xB8181622),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(5.dp),
                            ) {
                                Text(
                                    text = "${book.chapters.size}节",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                            if (book.translatedCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xB8181622),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(5.dp),
                                ) {
                                    Text(
                                        text = "译",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = book.displayTitleZh,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (book.bookTitleZh.isNotBlank() && book.bookTitle.isNotBlank()) {
                            Text(
                                text = book.bookTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = progressTag,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 104.dp),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(filtered, key = { it.id }) { item ->
                    val gid = remember(item.url) { GID_REGEX.find(item.url)?.groupValues?.getOrNull(1) }
                    val hasCover = gid != null && gid in ui.coverGids
                    val rp = ui.nativePrefs.readerPositions[item.id]
                    val statusTag = when {
                        rp?.completed == true -> " · 已读完"
                        rp != null || ui.state.reads.containsKey(item.id) -> " · 阅读中"
                        else -> ""
                    }
                    val zhTitle = item.bookTitleZh.ifBlank { item.title }
                    val segLabel = remember(item.id, item.title, item.bookTitle) {
                        ArticleShelfFilter.chapterShortLabel(item, 0)
                    }
                    Column(
                        modifier = Modifier.clickable { onOpenId(item.id, "book") },
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.72f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (hasCover) {
                                AsyncImage(
                                    model = "file:///android_asset/art/covers/$gid.webp",
                                    contentDescription = zhTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(item.category.ifBlank { "经典" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(zhTitle, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            if (item.era == "现代") {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xCC7B2C42),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(5.dp),
                                ) {
                                    Text(
                                        text = "现代",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            if (item.hasTranslation) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xB8181622),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(5.dp),
                                ) {
                                    Text(
                                        text = "译",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                        Text(zhTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text(segLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${item.wordCount}词 · ${item.level}$statusTag",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** 书内选分段目录页：展示封面、中英双语书名、阅读进度及全部分段列表。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookChaptersView(
    chapters: List<ArticleSummary>,
    ui: LenaUiState,
    loadingArticle: Boolean,
    onOpenChapter: (String) -> Unit,
    onBack: () -> Unit,
) {
    val first = chapters.first()
    val gid = remember(first.url) { GID_REGEX.find(first.url)?.groupValues?.getOrNull(1) }
    val hasCover = gid != null && gid in ui.coverGids
    val bookTitle = remember(first) { ArticleShelfFilter.bookTitleOf(first) }
    val titleZh = first.bookTitleZh.ifBlank { bookTitle }
    val totalWords = remember(chapters) { chapters.sumOf { it.wordCount } }
    val readingCount = chapters.count {
        ArticleShelfFilter.readStatusOf(it.id, ui.nativePrefs.readerPositions, ui.state.reads) == ShelfReadStatusFilter.READING
    }
    val completedCount = chapters.count {
        ArticleShelfFilter.readStatusOf(it.id, ui.nativePrefs.readerPositions, ui.state.reads) == ShelfReadStatusFilter.COMPLETED
    }
    val nextIdx = remember(chapters, ui.nativePrefs.readerPositions, ui.state.reads) {
        val readingIdx = chapters.indexOfFirst {
            ArticleShelfFilter.readStatusOf(it.id, ui.nativePrefs.readerPositions, ui.state.reads) == ShelfReadStatusFilter.READING
        }
        if (readingIdx >= 0) readingIdx
        else {
            val unreadIdx = chapters.indexOfFirst {
                ArticleShelfFilter.readStatusOf(it.id, ui.nativePrefs.readerPositions, ui.state.reads) == ShelfReadStatusFilter.UNREAD
            }
            if (unreadIdx >= 0) unreadIdx else 0
        }
    }
    val nextChapter = chapters[nextIdx]

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回书架")
                }
            },
            title = {
                Text(
                    text = titleZh,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold,
                )
            },
        )
        if (loadingArticle) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "book_hero") {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                            Box(
                                modifier = Modifier
                                    .width(86.dp)
                                    .aspectRatio(0.72f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (hasCover) {
                                    AsyncImage(
                                        model = "file:///android_asset/art/covers/$gid.webp",
                                        contentDescription = titleZh,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(first.category, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(titleZh, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (first.bookTitleZh.isNotBlank() && bookTitle.isNotBlank()) {
                                    Text(
                                        text = bookTitle,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Serif),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (first.author.isNotBlank()) {
                                    Text("作者：${first.author}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = "${first.era} · ${first.category} · 共 ${chapters.size} 节 · 约 $totalWords 词",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (chapters.isNotEmpty()) {
                                    LinearProgressIndicator(
                                        progress = { (completedCount.toFloat() / chapters.size.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    )
                                    Text(
                                        text = "已完成 $completedCount / ${chapters.size} 节",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = { onOpenChapter(nextChapter.id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val ctaLabel = when {
                                completedCount >= chapters.size -> "从第 1 节重读"
                                readingCount > 0 || completedCount > 0 -> "继续阅读 · 第 ${nextIdx + 1} 节"
                                else -> "从第 1 节开始阅读"
                            }
                            Text(ctaLabel)
                        }
                    }
                }
            }

            item(key = "section_header") {
                Text(
                    text = "选择分段 / 章节（共 ${chapters.size} 节）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            itemsIndexed(chapters, key = { _, ch -> ch.id }) { idx, ch ->
                val rp = ui.nativePrefs.readerPositions[ch.id]
                val status = ArticleShelfFilter.readStatusOf(ch.id, ui.nativePrefs.readerPositions, ui.state.reads)
                val statusText = when (status) {
                    ShelfReadStatusFilter.COMPLETED -> "已读完"
                    ShelfReadStatusFilter.READING -> if (rp != null) "读到第 ${rp.paraIndex + 1} 段" else "阅读中"
                    else -> "未读"
                }
                val segLabel = remember(ch.id, ch.title, ch.bookTitle) {
                    ArticleShelfFilter.chapterShortLabel(ch, idx)
                }
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenChapter(ch.id) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "第 ${idx + 1} 节 · $segLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append("${ch.wordCount} 词 · ${ch.level}")
                                    if (ch.keyWords.isNotEmpty()) append(" · ${ch.keyWords.size} 重点词")
                                    if (ch.hasTranslation) append(" · 含中译")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = when (status) {
                                ShelfReadStatusFilter.COMPLETED -> MaterialTheme.colorScheme.secondaryContainer
                                ShelfReadStatusFilter.READING -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = when (status) {
                                    ShelfReadStatusFilter.COMPLETED -> MaterialTheme.colorScheme.onSecondaryContainer
                                    ShelfReadStatusFilter.READING -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedListPane(
    ui: LenaUiState,
    onOpen: (FeedEntry) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf("all") }
    var selectedSource by rememberSaveable { mutableStateOf("全部来源") }
    var query by rememberSaveable { mutableStateOf("") }

    val sources = remember(ui.feed) {
        listOf("全部来源") + ui.feed.map { it.source }.filter { it.isNotBlank() }.distinct().take(16)
    }

    val filtered = remember(ui.feed, filter, selectedSource, query) {
        val q = query.trim().lowercase()
        ui.feed.filter { e ->
            (filter == "all" || e.kind == filter) &&
                (selectedSource == "全部来源" || e.source == selectedSource) &&
                (
                    q.isEmpty() ||
                        e.title.lowercase().contains(q) ||
                        e.source.lowercase().contains(q) ||
                        e.topic.lowercase().contains(q) ||
                        e.paragraphs.any { it.lowercase().contains(q) }
                    )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            placeholder = { Text("搜标题 / 来源 / 主题 / 正文关键词") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(listOf("all" to "全部", "news" to "新闻", "forum" to "论坛")) { (k, label) ->
                FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text(label) })
            }
            items(sources.drop(1)) { src ->
                FilterChip(
                    selected = selectedSource == src,
                    onClick = { selectedSource = if (selectedSource == src) "全部来源" else src },
                    label = { Text(src) },
                )
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(filtered, key = { it.id }) { entry ->
                val rp = ui.nativePrefs.readerPositions[entry.id]
                val readBadge = when {
                    rp?.completed == true -> "已读完"
                    rp != null || ui.state.reads.containsKey(entry.id) -> "阅读中"
                    else -> null
                }
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(entry) },
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(entry.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(entry.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (readBadge != null) {
                                Text(readBadge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                        Text(entry.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = entry.paragraphs.firstOrNull().orEmpty(),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportedArticlesPane(
    vm: LenaViewModel,
    ui: LenaUiState,
    onImportTextFile: () -> Unit,
    onOpen: (ImportedArticle) -> Unit,
) {
    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteTitle by remember { mutableStateOf("") }
    var pasteBody by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("导入自己的英文材料", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "支持本地 TXT / Markdown（上限 512 KB）、粘贴真题，或从其他 App 分享到 Lena。自导入文档仅保存在本机且不上传云端备份，例句朗读默认强制离线。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onImportTextFile) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("导入 TXT / MD")
                    }
                    OutlinedButton(onClick = { showPasteDialog = true }) { Text("粘贴英文文本") }
                }
            }
        }

        if (ui.importedArticles.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("还没有自导入文档", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(ui.importedArticles, key = { it.id }) { imp ->
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(imp) },
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(imp.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${imp.paragraphs.size} 段 · ${imp.paragraphs.firstOrNull().orEmpty()}",
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { vm.deleteImportedArticle(imp.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "删除")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("粘贴英文文章") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pasteTitle,
                        onValueChange = { pasteTitle = it },
                        singleLine = true,
                        label = { Text("标题（可选）") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = pasteBody,
                        onValueChange = { pasteBody = it },
                        minLines = 5,
                        maxLines = 10,
                        label = { Text("英文正文（空行分段）") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = pasteBody.isNotBlank(),
                    onClick = {
                        val added = vm.importUserArticle(pasteTitle, pasteBody)
                        pasteTitle = ""
                        pasteBody = ""
                        showPasteDialog = false
                        if (added != null) onOpen(added)
                    },
                ) { Text("导入并阅读") }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) { Text("取消") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArticleReaderView(
    article: Article,
    sourceType: String,
    vm: LenaViewModel,
    ui: LenaUiState,
    onBack: () -> Unit,
) {
    var showZh by rememberSaveable(article.id) { mutableStateOf(false) }
    var onlyUnknown by rememberSaveable(article.id) { mutableStateOf(true) }
    var collected by remember(article.id) { mutableStateOf(false) }

    val fontSizeSp = ui.nativePrefs.readerFontSize.coerceIn(15, 24)
    val lineScale = ui.nativePrefs.readerLineScale.coerceIn(1.4f, 2.0f)
    val hasMetaHeader = article.author.isNotBlank() || article.source.isNotBlank()
    val headerOffset = if (hasMetaHeader) 1 else 0
    val isUserImported = sourceType == "imported" || article.id.startsWith("user_")

    // 仅从本机结构化 readerPositions 恢复位置，绝不猜测 Web scrollY 像素单位
    val savedNativePos = remember(article.id) { ui.nativePrefs.readerPositions[article.id] }
    val initialListIdx = remember(article.id, savedNativePos, headerOffset) {
        val maxPara = (article.paragraphs.size - 1).coerceAtLeast(0)
        val para = savedNativePos?.paraIndex?.coerceIn(0, maxPara) ?: 0
        if (para == 0 && (savedNativePos?.scrollOffset ?: 0) == 0) 0 else para + headerOffset
    }
    val initialScrollOffset = remember(article.id, savedNativePos) {
        savedNativePos?.scrollOffset?.coerceAtLeast(0) ?: 0
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialListIdx,
        initialFirstVisibleItemScrollOffset = initialScrollOffset,
    )

    fun persistCurrentPosition() {
        val rawIdx = listState.firstVisibleItemIndex
        val onHeader = hasMetaHeader && rawIdx == 0
        val paraIdx = if (onHeader) 0 else (rawIdx - headerOffset).coerceAtLeast(0)
        val safeOffset = if (onHeader) 0 else listState.firstVisibleItemScrollOffset.coerceAtLeast(0)
        vm.saveReaderPosition(
            id = article.id,
            source = sourceType,
            title = article.title,
            paraIndex = paraIdx,
            scrollOffset = safeOffset,
            totalParas = article.paragraphs.size,
        )
    }

    // 滚动防抖落盘 + 退出文章时立刻补存，杜绝 550ms 内退出丢最后位置
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, article.id) {
        delay(550L)
        persistCurrentPosition()
    }
    DisposableEffect(article.id) {
        onDispose { persistCurrentPosition() }
    }

    val usePrecomputed = ui.state.settings.book == "cet6" && article.keyWords.isNotEmpty()
    val highlightPool = remember(article, ui.targets, usePrecomputed) {
        if (usePrecomputed) article.keyWords.toSet() else ui.targets
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回书架")
                }
            },
            title = { Text(article.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            actions = {
                TextButton(onClick = {
                    val nextSize = when (fontSizeSp) {
                        in 0..16 -> 18
                        in 17..19 -> 21
                        else -> 16
                    }
                    vm.updateNativePrefs { it.copy(readerFontSize = nextSize) }
                }) {
                    Text("Aa $fontSizeSp")
                }
                TextButton(onClick = {
                    val nextScale = if (lineScale < 1.7f) 1.85f else 1.55f
                    vm.updateNativePrefs { it.copy(readerLineScale = nextScale) }
                }) {
                    Text("行距")
                }
            },
        )
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (article.paragraphsZh.isNotEmpty()) {
                FilterChip(selected = showZh, onClick = { showZh = !showZh }, label = { Text(if (showZh) "隐藏译文" else "显示译文") })
            }
            FilterChip(selected = onlyUnknown, onClick = { onlyUnknown = !onlyUnknown }, label = { Text(if (onlyUnknown) "只标生词" else "全部重点") })
            OutlinedButton(
                enabled = !collected,
                onClick = {
                    val candidates = if (usePrecomputed) {
                        article.keyWords
                    } else {
                        article.paragraphs.flatMap { p ->
                            WordDetailsHelper.annotateText(p, ui.forms, ui.lookup, ui.targets)
                                .filter { it.isTarget && it.lemma != null }
                                .map { it.lemma!! }
                        }.distinct()
                    }
                    val alreadyInChat = ui.state.chat.msgs.map { it.w.lowercase() }.toSet()
                    val wordsByLow = ui.words.associateBy { it.w.lowercase() }
                    // 先排除已掌握与今日聊天已有词，再取 6 个，避免前 6 个重复把后续生词挤掉
                    val batch = candidates
                        .filter { w ->
                            !alreadyInChat.contains(w.lowercase()) &&
                                SrsEngine.stageOf(ui.state.words[w]) != WordStage.MASTERED
                        }
                        .mapNotNull { w -> wordsByLow[w.lowercase()] }
                        .take(6)
                    val added = vm.enqueueWordsToChat(batch)
                    collected = true
                    vm.showToast(if (added > 0) "已将 $added 个本篇生词加入今日聊天" else "本篇待学生词都已在今日聊天队列中")
                },
            ) { Text(if (collected) "已收生词" else "收生词") }
        }

        val accent = MaterialTheme.colorScheme.primary
        val fg = MaterialTheme.colorScheme.onBackground

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (hasMetaHeader) {
                item(key = "meta_header") {
                    Text(
                        text = listOf(article.author, article.source).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            itemsIndexed(article.paragraphs, key = { idx, _ -> "p_$idx" }) { idx, para ->
                val tokens = remember(para, highlightPool, ui.forms, ui.lookup) {
                    WordDetailsHelper.annotateText(para, ui.forms, ui.lookup, highlightPool)
                }
                val paraZh = article.paragraphsZh.getOrNull(idx)
                val annotated = remember(tokens, onlyUnknown, ui.state.words, accent, fg, para, paraZh, isUserImported) {
                    buildAnnotatedString {
                        tokens.forEach { tok ->
                            val isMastered = tok.lemma != null && SrsEngine.stageOf(ui.state.words[tok.lemma]) == WordStage.MASTERED
                            val hi = tok.isTarget && (!onlyUnknown || !isMastered)
                            if (tok.lemma != null) {
                                val style = SpanStyle(
                                    color = if (hi) accent else fg,
                                    textDecoration = if (hi) TextDecoration.Underline else TextDecoration.None,
                                    fontWeight = if (hi) FontWeight.Medium else FontWeight.Normal,
                                )
                                withLink(
                                    LinkAnnotation.Clickable(
                                        tag = "WORD",
                                        styles = TextLinkStyles(style = style),
                                        linkInteractionListener = {
                                            val ctxSentence = WordDetailsHelper.extractContextSentence(
                                                paragraph = para,
                                                surface = tok.text,
                                                charOffset = tok.startOffset,
                                            ) ?: para
                                            vm.openWordModal(
                                                word = tok.lemma,
                                                surface = tok.text,
                                                contextEn = ctxSentence,
                                                contextZh = paraZh,
                                                isUserImported = isUserImported,
                                            )
                                        },
                                    ),
                                ) { append(tok.text) }
                            } else {
                                withStyle(SpanStyle(color = fg)) { append(tok.text) }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = annotated,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = FontFamily.Serif,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * lineScale).sp,
                            color = fg,
                        ),
                    )
                    if (showZh && !paraZh.isNullOrBlank()) {
                        Text(
                            text = paraZh,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
