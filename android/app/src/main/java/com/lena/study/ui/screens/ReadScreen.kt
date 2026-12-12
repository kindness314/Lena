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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import kotlinx.coroutines.launch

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
    var subTab by remember { mutableStateOf(ReadSubTab.BOOKS) }
    var openedArticle by remember { mutableStateOf<Article?>(null) }
    var loadingArticle by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    BackHandler(enabled = openedArticle != null) {
        openedArticle = null
    }

    if (openedArticle != null) {
        ArticleReaderView(
            article = openedArticle!!,
            vm = vm,
            ui = ui,
            onBack = { openedArticle = null },
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            title = {
                Text(
                    text = when (subTab) {
                        ReadSubTab.BOOKS -> "书架 · ${ui.articlesIndex.size} 篇"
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
                    onClick = { subTab = tab },
                    text = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                )
            }
        }

        if (loadingArticle) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        when (subTab) {
            ReadSubTab.BOOKS -> BookshelfPane(
                ui = ui,
                onOpenId = { id ->
                    scope.launch {
                        loadingArticle = true
                        val art = vm.loadArticle(id)
                        loadingArticle = false
                        if (art != null) {
                            vm.markArticleRead(art.id, pos = ui.state.reads[art.id] ?: 1, title = art.title)
                            openedArticle = art
                        }
                    }
                },
            )
            ReadSubTab.FEED -> FeedListPane(
                ui = ui,
                onOpen = { entry ->
                    vm.markArticleRead(entry.id, pos = ui.state.reads[entry.id] ?: 1, title = entry.title)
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
                },
            )
            ReadSubTab.IMPORTED -> ImportedArticlesPane(
                vm = vm,
                ui = ui,
                onImportTextFile = onImportTextFile,
                onOpen = { imp ->
                    val art = imp.toArticle()
                    vm.markArticleRead(art.id, pos = ui.state.reads[art.id] ?: 1, title = art.title)
                    openedArticle = art
                },
            )
        }
    }
}

@Composable
private fun BookshelfPane(
    ui: LenaUiState,
    onOpenId: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf("全部") }
    var sortByFit by remember { mutableStateOf(false) }

    val categories = remember(ui.articlesIndex) {
        listOf("全部") + ui.articlesIndex.map { it.category }.filter { it.isNotBlank() }.distinct()
    }

    val filtered = remember(ui.articlesIndex, query, selectedCat, sortByFit, ui.targets, ui.state.words) {
        val q = query.trim().lowercase()
        val list = ui.articlesIndex.filter { item ->
            (selectedCat == "全部" || item.category == selectedCat) &&
                (q.isEmpty() || item.title.lowercase().contains(q) || item.author.lowercase().contains(q) || item.category.lowercase().contains(q))
        }
        if (sortByFit) {
            list.sortedByDescending { art ->
                art.keyWords.count { w -> ui.targets.contains(w) && SrsEngine.stageOf(ui.state.words[w]) != WordStage.MASTERED }
            }
        } else list
    }

    val lastReadId = ui.nativePrefs.readerLastId
    val lastReadTitle = ui.nativePrefs.readerLastTitle

    Column(modifier = Modifier.fillMaxSize()) {
        if (lastReadId.isNotBlank() && lastReadTitle.isNotBlank()) {
            val savedPara = ui.state.reads[lastReadId] ?: 1
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clickable { onOpenId(lastReadId) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("继续阅读", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = lastReadTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(
                        text = "第 $savedPara 段",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            placeholder = { Text("搜全库 ${ui.articlesIndex.size} 篇书名 / 作者 / 分类") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                FilterChip(
                    selected = sortByFit,
                    onClick = { sortByFit = !sortByFit },
                    label = { Text("最适合我") },
                )
            }
            items(categories) { cat ->
                FilterChip(
                    selected = selectedCat == cat,
                    onClick = { selectedCat = cat },
                    label = { Text(cat) },
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(filtered, key = { it.id }) { item ->
                val gid = Regex("ebooks/(\\d+)").find(item.url)?.groupValues?.getOrNull(1)
                val hasCover = gid != null && gid in ui.coverGids
                Column(
                    modifier = Modifier.clickable { onOpenId(item.id) },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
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
                                contentDescription = item.title,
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
                                Text(item.title, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text(
                        text = "${item.wordCount} 词${if (ui.state.reads.containsKey(item.id)) " · 已读" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
    var filter by remember { mutableStateOf("all") }
    var selectedSource by remember { mutableStateOf("全部来源") }
    var query by remember { mutableStateOf("") }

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
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(entry) },
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(entry.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(entry.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (ui.state.reads.containsKey(entry.id)) {
                                Text("已读", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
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
                    text = "支持导入本地 TXT / Markdown 文档、粘贴真题段落，或直接在手机浏览器/其他 App 选中文本点击「分享到 Lena 阅读器」，自动标注当前词书生词。",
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
    vm: LenaViewModel,
    ui: LenaUiState,
    onBack: () -> Unit,
) {
    var showZh by remember(article.id) { mutableStateOf(false) }
    var onlyUnknown by remember(article.id) { mutableStateOf(true) }
    var collected by remember(article.id) { mutableStateOf(false) }

    val fontSizeSp = ui.nativePrefs.readerFontSize.coerceIn(15, 24)
    val lineScale = ui.nativePrefs.readerLineScale.coerceIn(1.4f, 2.0f)

    // 精准恢复上次读到的段落索引
    val initialParaIdx = remember(article.id) {
        ((ui.state.reads[article.id] ?: 1) - 1).coerceIn(0, (article.paragraphs.size - 1).coerceAtLeast(0))
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialParaIdx)

    LaunchedEffect(listState.firstVisibleItemIndex, article.id) {
        val currentPara = (listState.firstVisibleItemIndex + 1).coerceAtLeast(1)
        if (currentPara != ui.state.reads[article.id]) {
            vm.markArticleRead(article.id, pos = currentPara, title = article.title)
        }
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
                    val wordsByLow = ui.words.associateBy { it.w.lowercase() }
                    val batch = candidates
                        .filter { w -> SrsEngine.stageOf(ui.state.words[w]) != WordStage.MASTERED }
                        .mapNotNull { w -> wordsByLow[w.lowercase()] }
                        .take(6)
                    val added = vm.enqueueWordsToChat(batch)
                    collected = true
                    vm.showToast(if (added > 0) "已将 $added 个本篇生词加入今日聊天" else "本篇生词都已在今天队列中")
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
            if (article.author.isNotBlank() || article.source.isNotBlank()) {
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
                val annotated = remember(tokens, onlyUnknown, ui.state.words, accent, fg, para, paraZh) {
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
                                            val ctxSentence = WordDetailsHelper.extractContextSentence(para, tok.text) ?: para
                                            vm.openWordModal(tok.lemma, surface = tok.text, contextEn = ctxSentence, contextZh = paraZh)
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
