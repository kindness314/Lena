package com.lena.study.ui.components

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lena.study.R
import com.lena.study.core.*
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.WordSheetRequest

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WordDetailSheet(
    request: WordSheetRequest,
    ui: LenaUiState,
    onSpeak: (text: String, forceOffline: Boolean) -> Unit,
    onAddChat: (Word) -> Boolean,
    onAddGame: (Word) -> Boolean,
    onAddInbox: (String) -> Boolean = { false },
    onDismiss: () -> Unit,
) {
    val resolvedLemma = WordDetailsHelper.resolveWord(request.word, ui.forms, ui.lookup) ?: request.word
    val lookupKey = WordDetailsHelper.resolveEntryKey(ui.lookup, resolvedLemma)
        ?: WordDetailsHelper.resolveEntryKey(ui.lookup, request.word)
        ?: resolvedLemma.lowercase()
    val entry = ui.lookup[lookupKey]
    val targetWord = ui.words.firstOrNull {
        it.w.equals(resolvedLemma, ignoreCase = true) || it.w.equals(request.word, ignoreCase = true)
    }
    val headword = targetWord?.w ?: lookupKey
    val ph = targetWord?.ph?.ifEmpty { entry?.ph.orEmpty() } ?: entry?.ph.orEmpty()
    val resolvedForQueue: Word? = targetWord ?: entry?.takeIf { it.zh.isNotBlank() }?.let {
        Word(id = headword, w = headword, ph = it.ph, pos = it.pos, zh = it.zh, freq = 99_999)
    }
    val info = WordDetailsHelper.getWordInfo(headword, ui.lookup, ui.details, targetWord?.zh ?: entry?.zh)
    val ws = ui.state.words[headword]

    val sentKey = WordDetailsHelper.resolveEntryKey(ui.sentences, headword)
    val sentPair = sentKey?.let { ui.sentences[it]?.firstOrNull() }
    val exEn = request.contextEn ?: sentPair?.getOrNull(0)
    val exZh = request.contextZh ?: if (request.contextEn == null) sentPair?.getOrNull(1) else null
    val exSrc = if (request.contextEn == null) {
        sentPair?.getOrNull(2)?.let { SENTENCE_SOURCE_LABELS[it] }
    } else "本文语境"

    val initiallyInChat = resolvedForQueue != null && ui.state.chat.msgs.any { it.w == resolvedForQueue.w }
    val initiallyInGame = resolvedForQueue != null && ui.state.gameQueue.contains(resolvedForQueue.w)
    val initiallyInInbox = ui.state.inbox.any { it.w == headword }
    var chatBtnDone by remember(headword, initiallyInChat) { mutableStateOf(initiallyInChat) }
    var chatBtnText by remember(headword, initiallyInChat, targetWord) {
        mutableStateOf(
            if (initiallyInChat) "今天列表里已有"
            else if (targetWord != null) "加进聊天"
            else "加入生词本并加进聊天",
        )
    }
    var gameBtnDone by remember(headword, initiallyInGame) { mutableStateOf(initiallyInGame) }
    var gameBtnText by remember(headword, initiallyInGame) {
        mutableStateOf(if (initiallyInGame) "小游戏队列里已有" else "加进小游戏")
    }
    var inboxBtnDone by remember(headword, initiallyInInbox) { mutableStateOf(initiallyInInbox) }
    var inboxBtnText by remember(headword, initiallyInInbox) {
        mutableStateOf(if (initiallyInInbox) "已在生词本里" else "加入生词本")
    }

    val context = LocalContext.current
    fun speakOrNotify(text: String) {
        if (!ui.state.settings.sound) {
            Toast.makeText(context, "已关闭朗读音效，可在设置开启", Toast.LENGTH_SHORT).show()
            return
        }
        onSpeak(text, request.isUserImported)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headword,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    if (ph.isNotBlank()) {
                        Text(
                            text = "/$ph/",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!request.surface.isNullOrBlank() && !request.surface.equals(headword, ignoreCase = true)) {
                        Text(
                            text = "文中形式：${request.surface}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                FilledTonalIconButton(onClick = { speakOrNotify(headword) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_volume),
                        contentDescription = "朗读 $headword",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Text(
                text = SrsEngine.describeProgress(ws),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (SrsEngine.isLeech(ws)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "这个词已经多见了几回，试着先记下面一条常用搭配，比单背中文释义更容易留住。",
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            if (info.senses.isNotEmpty()) {
                Text("词性与释义", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    info.senses.forEach { (pos, zh) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                            if (pos.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Text(
                                        text = pos,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            Text(text = zh, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                Text("暂未收录该词的中文释义。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (info.phrases.isNotEmpty()) {
                Text("常见搭配与短语（点击朗读）", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    info.phrases.take(6).forEach { (en, zh) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { speakOrNotify(en) },
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(en, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                Text(zh, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            if (info.forms.isNotEmpty()) {
                Text("词形变化", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    info.forms.forEach { form ->
                        SuggestionChip(onClick = { speakOrNotify(form) }, label = { Text(form) })
                    }
                }
            }

            if (!exEn.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { speakOrNotify(exEn) },
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(exEn, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif))
                        if (!exZh.isNullOrBlank()) {
                            Text(
                                text = if (exSrc != null) "$exZh（$exSrc）" else exZh,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (request.isUserImported) {
                            Text(
                                text = "隐私保护：自导入文档例句仅使用本机离线语音朗读，不上传外部服务。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            if (targetWord == null) {
                Text(
                    text = "该词不在当前词书中；加入生词本后会自动安排进每日新词与全局复习。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (resolvedForQueue != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        enabled = !chatBtnDone,
                        onClick = {
                            val ok = onAddChat(resolvedForQueue)
                            chatBtnDone = true
                            chatBtnText = if (ok) "已加进聊天与生词本" else "今天列表里已有"
                        },
                    ) { Text(chatBtnText) }
                    OutlinedButton(
                        enabled = !gameBtnDone,
                        onClick = {
                            val ok = onAddGame(resolvedForQueue)
                            gameBtnDone = true
                            gameBtnText = if (ok) "已加进小游戏" else "小游戏队列里已有"
                        },
                    ) { Text(gameBtnText) }
                }
            } else if (headword.isNotBlank()) {
                Button(
                    enabled = !inboxBtnDone,
                    onClick = {
                        val ok = onAddInbox(headword)
                        inboxBtnDone = true
                        inboxBtnText = if (ok) "已加入生词本" else "已在生词本里"
                    },
                ) { Text(inboxBtnText) }
            }
        }
    }
}
