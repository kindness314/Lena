package com.lena.study.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.lena.study.LenaApp
import com.lena.study.MainActivity
import com.lena.study.R
import com.lena.study.core.AppState
import com.lena.study.core.BOOK_LABELS
import com.lena.study.core.SharedSpec
import com.lena.study.core.SrsEngine
import com.lena.study.core.StateRepository
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

class LenaWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        val appCtx = context.applicationContext
        val repo = (appCtx as? LenaApp)?.stateRepo ?: StateRepository(appCtx)
        repo.runOnIo {
            try {
                val state = repo.loadState()
                updateAll(appCtx, appWidgetManager, appWidgetIds, state)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** 进程内更新直接传入最新内存快照，派发到 IO 线程执行 Binder IPC，不阻塞主线程。 */
        fun requestUpdate(context: Context, snapshot: AppState? = null) {
            runCatching {
                val appCtx = context.applicationContext
                val repo = (appCtx as? LenaApp)?.stateRepo ?: StateRepository(appCtx)
                repo.runOnIo {
                    val mgr = AppWidgetManager.getInstance(appCtx)
                    val ids = mgr.getAppWidgetIds(ComponentName(appCtx, LenaWidgetProvider::class.java))
                    if (ids.isEmpty()) return@runOnIo
                    updateAll(appCtx, mgr, ids, snapshot ?: repo.loadState())
                }
            }
        }

        private fun updateAll(context: Context, mgr: AppWidgetManager, ids: IntArray, state: AppState) {
            val now = System.currentTimeMillis()
            val today = SrsEngine.localDay(now)
            val currentAnswered = if (state.chat.day == today) state.chat.idx else 0
            val otherAnswered = state.bookChats.values.sumOf { snap ->
                if (snap.chat.day == today) snap.chat.idx else 0
            }
            val chatAnswered = currentAnswered + otherAnswered
            var logToday = 0
            for (elem in state.log) {
                val row = elem as? JsonArray ?: continue
                val ts = (row.getOrNull(1) as? JsonPrimitive)?.longOrNull ?: continue
                if (SrsEngine.localDay(ts) == today) logToday++
            }
            val answered = maxOf(logToday, chatAnswered)
            val targetQuota = state.settings.quota.coerceIn(SharedSpec.QUOTA_MIN, SharedSpec.QUOTA_MAX)
            val dueAll = state.words.values.count { ws ->
                SrsEngine.isTouched(ws) && ws.due <= now
            }
            val bookLabel = BOOK_LABELS[state.settings.book] ?: "六级"

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.lena_widget).apply {
                    setTextViewText(R.id.widget_title, "Lena · $bookLabel")
                    setTextViewText(R.id.widget_progress, "今日已学 $answered 词 · 目标 $targetQuota 词")
                    setTextViewText(
                        R.id.widget_due,
                        if (dueAll > 0) "全词库到期 $dueAll 个词 · 点此继续" else "全词库到期词已清空 · 点此续聊",
                    )
                    setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                }
                mgr.updateAppWidget(id, views)
            }
        }
    }
}
