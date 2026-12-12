package com.lena.study.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.lena.study.MainActivity
import com.lena.study.R
import com.lena.study.core.BOOK_LABELS
import com.lena.study.core.SrsEngine
import com.lena.study.core.StateRepository

class LenaWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAll(context, appWidgetManager, appWidgetIds)
    }

    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, LenaWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    updateAll(context, mgr, ids)
                }
            }
        }

        private fun updateAll(context: Context, mgr: AppWidgetManager, ids: IntArray) {
            val state = StateRepository(context).loadState()
            val now = System.currentTimeMillis()
            val today = SrsEngine.localDay(now)
            val currentAnswered = if (state.chat.day == today) state.chat.idx else 0
            val otherAnswered = state.bookChats.values.sumOf { snap ->
                if (snap.chat.day == today) snap.chat.idx else 0
            }
            val answered = currentAnswered + otherAnswered
            val total = if (state.chat.day == today && state.chat.msgs.isNotEmpty()) {
                state.chat.msgs.size
            } else {
                state.settings.quota
            }
            val due = state.words.values.count { ws ->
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
                    setTextViewText(R.id.widget_progress, "今日已聊 $answered / $total 条")
                    setTextViewText(
                        R.id.widget_due,
                        if (due > 0) "到期复习 $due 个词 · 点此继续" else "到期词已清空 · 点此续聊",
                    )
                    setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                }
                mgr.updateAppWidget(id, views)
            }
        }
    }
}
