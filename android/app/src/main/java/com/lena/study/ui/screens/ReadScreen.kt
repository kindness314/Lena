package com.lena.study.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadScreen(
    vm: LenaViewModel,
    ui: LenaUiState,
) {
    var subTab by remember { mutableStateOf(ReadSubTab.BOOKS) }
    var openedArticle by remember { mutableStateOf<Article?>(null) }
    var loadingArticle by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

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
            title = { Text(if (subTab == ReadSubTab.BOOKS) "书架 · ${ui.articlesIndex.size} 篇" else "英文资讯 · ${ui.feed.size} 篇", fontWeight = FontWeight.SemiBold) },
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
                onOpen = { summary ->
                    scope.launch {
                        loadingArticle = true
                        val art = vm.loadArticle(summary.id)
                        loadingArticle = false
                        if (art != null) {
                            vm.markArticleRead(art.id)
                            openedArticle = art
                        }
                    }
                },
            )
            ReadSubTab.FEED -> FeedListPane(
                ui = ui,
                onOpen = { entry ->
                    vm.markArticleRead(entry.id)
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
        }
    }
}

@Composable
private fun BookshelfPane(
    ui: LenaUiState,
    onOpen: (ArticleSummary) -> Unit,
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

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            placeholder = { Text("搜书名 / 作者 / 分类") },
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
            items(filtered.take(120), key = { it.id }) { item ->
                val gid = Regex("ebooks/(\\d+)").find(item.url)?.groupValues?.getOrNull(1)
                val hasCover = gid != null && gid in ui.coverGids
                Column(
                    modifier = Modifier.clickable { onOpen(item) },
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
    var query by remember { mutableStateOf("") }

    val filtered = remember(ui.feed, filter, query) {
        val q = query.trim().lowercase()
        ui.feed.filter { e ->
            (filter == "all" || e.kind == filter) &&
                (q.isEmpty() || e.title.lowercase().contains(q) || e.source.lowercase().contains(q) || e.topic.lowercase().contains(q))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            placeholder = { Text("搜英文资讯标题 / 来源 / 主题") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("all" to "全部", "news" to "新闻", "forum" to "论坛").forEach { (k, label) ->
                FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text(label) })
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(filtered.take(120), key = { it.id }) { entry ->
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
    var fontSizeSp by remember { mutableIntStateOf(18) }
    var collected by remember(article.id) { mutableStateOf(false) }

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
                TextButton(onClick = { fontSizeSp = when (fontSizeSp) { 16 -> 18; 18 -> 21; else -> 16 } }) {
                    Text("Aa")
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
                    var added = 0
                    for (w in candidates) {
                        if (SrsEngine.stageOf(ui.state.words[w]) == WordStage.MASTERED) continue
                        val wordObj = ui.words.firstOrNull { it.w.equals(w, ignoreCase = true) } ?: continue
                        if (vm.enqueueWordToChat(wordObj)) {
                            added++
                            if (added >= 6) break
                        }
                    }
                    collected = true
                    vm.showToast(if (added > 0) "已将 $added 个本篇生词加入今日聊天" else "本篇生词都已在今天队列中")
                },
            ) { Text(if (collected) "已收生词" else "收生词") }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (article.author.isNotBlank() || article.source.isNotBlank()) {
                Text(
                    text = listOf(article.author, article.source).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            article.paragraphs.forEachIndexed { idx, para ->
                val tokens = remember(para, highlightPool, ui.forms, ui.lookup) {
                    WordDetailsHelper.annotateText(para, ui.forms, ui.lookup, highlightPool)
                }
                val accent = MaterialTheme.colorScheme.primary
                val fg = MaterialTheme.colorScheme.onBackground
                val annotated = remember(tokens, onlyUnknown, ui.state.words, accent, fg) {
                    buildAnnotatedString {
                        tokens.forEach { tok ->
                            val isMastered = tok.lemma != null && SrsEngine.stageOf(ui.state.words[tok.lemma]) == WordStage.MASTERED
                            val hi = tok.isTarget && (!onlyUnknown || !isMastered)
                            if (tok.lemma != null) {
                                pushStringAnnotation("WORD", tok.lemma)
                                withStyle(
                                    SpanStyle(
                                        color = if (hi) accent else fg,
                                        textDecoration = if (hi) TextDecoration.Underline else TextDecoration.None,
                                        fontWeight = if (hi) FontWeight.Medium else FontWeight.Normal,
                                    ),
                                ) { append(tok.text) }
                                pop()
                            } else {
                                withStyle(SpanStyle(color = fg)) { append(tok.text) }
                            }
                        }
                    }
                }
                @Suppress("DEPRECATION")
                ClickableText(
                    text = annotated,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = FontFamily.Serif,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp * 1.65f).sp,
                    ),
                    onClick = { offset ->
                        val hit = annotated.getStringAnnotations("WORD", offset, offset).firstOrNull()
                        if (hit != null) {
                            vm.openWordModal(hit.item, contextEn = para, contextZh = article.paragraphsZh.getOrNull(idx))
                        }
                    },
                )
                val zh = article.paragraphsZh.getOrNull(idx)
                if (showZh && !zh.isNullOrBlank()) {
                    Text(
                        text = zh,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
