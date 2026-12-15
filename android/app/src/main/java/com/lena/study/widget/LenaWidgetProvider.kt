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
import com.lena.study.core.SrsEngine
import com.lena.study.core.StateRepository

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
        /** 进程内更新直接传入最新内存快照，避免与异步落盘队列发生旧档竞态；无快照时在 IO 线程复用单例仓库。 */
        fun requestUpdate(context: Context, snapshot: AppState? = null) {
            runCatching {
                val appCtx = context.applicationContext
                val mgr = AppWidgetManager.getInstance(appCtx)
                val ids = mgr.getAppWidgetIds(ComponentName(appCtx, LenaWidgetProvider::class.java))
                if (ids.isEmpty()) return
                if (snapshot != null) {
                    updateAll(appCtx, mgr, ids, snapshot)
                } else {
                    val repo = (appCtx as? LenaApp)?.stateRepo ?: StateRepository(appCtx)
                    repo.runOnIo {
                        updateAll(appCtx, mgr, ids, repo.loadState())
                    }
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
            val answered = currentAnswered + otherAnswered
            val targetQuota = state.settings.quota.coerceIn(5, 30)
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
                    setTextViewText(R.id.widget_progress, "今日已聊 $answered 条 · 目标 $targetQuota 条")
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
