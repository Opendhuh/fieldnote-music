package com.fieldnote.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.MainActivity
import com.fieldnote.music.R
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.player.PlaybackUiState

class FieldnoteWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val state = (context.applicationContext as? FieldnoteApp)?.playerController?.state?.value
            ?: PlaybackUiState()
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, buildRemoteViews(context, state))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val controller = (context.applicationContext as? FieldnoteApp)?.playerController ?: return
        when (intent.action) {
            ACTION_PREV -> {
                FieldnoteLogger.i("WIDGET", "桌面点击: 上一首")
                controller.playPrevious()
            }
            ACTION_PLAY_PAUSE -> {
                FieldnoteLogger.i("WIDGET", "桌面点击: 播放/暂停")
                controller.togglePlayPause()
            }
            ACTION_NEXT -> {
                FieldnoteLogger.i("WIDGET", "桌面点击: 下一首")
                controller.playNext()
            }
            ACTION_FF15 -> {
                FieldnoteLogger.i("WIDGET", "桌面点击: +15s")
                controller.fastForward15s()
            }
            ACTION_LOOP -> {
                FieldnoteLogger.i("WIDGET", "桌面点击: 切换循环模式")
                controller.cycleLoopMode()
            }
        }
    }

    companion object {
        const val ACTION_PREV = "com.fieldnote.music.WIDGET_PREV"
        const val ACTION_PLAY_PAUSE = "com.fieldnote.music.WIDGET_PLAY_PAUSE"
        const val ACTION_NEXT = "com.fieldnote.music.WIDGET_NEXT"
        const val ACTION_FF15 = "com.fieldnote.music.WIDGET_FF15"
        const val ACTION_LOOP = "com.fieldnote.music.WIDGET_LOOP"
        const val EXTRA_OPEN_QUEUE = "open_queue"

        fun updateAllWidgets(context: Context, state: PlaybackUiState) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, FieldnoteWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildRemoteViews(context, state)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun buildRemoteViews(context: Context, state: PlaybackUiState): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_fieldnote_player)
            val track = state.currentTrack

            views.setTextViewText(R.id.widget_title, track?.title ?: "Fieldnote Music")
            views.setTextViewText(
                R.id.widget_subtitle,
                if (track != null) "${track.artist} · ${track.source.tag} · ${track.qualityTag}"
                else "点击打开 App 播放音乐"
            )
            views.setTextViewText(R.id.widget_btn_loop, state.loopMode.label)
            views.setImageViewResource(R.id.widget_btn_play_pause, if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            views.setTextViewText(
                R.id.widget_source_badge,
                track?.qualityTag ?: "LOCAL READY"
            )

            // 绘制五轨山脊波形 Bitmap
            val waveBitmap = RidgelineRenderer.render(
                seedKey = track?.id ?: "fieldnote-idle",
                positionMs = state.positionMs,
                durationMs = state.durationMs.takeIf { it > 0 } ?: 240_000L
            )
            views.setImageViewBitmap(R.id.widget_ridgeline_img, waveBitmap)

            // 绑定按钮广播
            views.setOnClickPendingIntent(R.id.widget_btn_prev, broadcastPendingIntent(context, ACTION_PREV, 101))
            views.setOnClickPendingIntent(R.id.widget_btn_play_pause, broadcastPendingIntent(context, ACTION_PLAY_PAUSE, 102))
            views.setOnClickPendingIntent(R.id.widget_btn_next, broadcastPendingIntent(context, ACTION_NEXT, 103))
            views.setOnClickPendingIntent(R.id.widget_btn_ff15, broadcastPendingIntent(context, ACTION_FF15, 104))
            views.setOnClickPendingIntent(R.id.widget_btn_loop, broadcastPendingIntent(context, ACTION_LOOP, 105))

            // 点击标题区打开 App
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            views.setOnClickPendingIntent(
                R.id.widget_title_area,
                PendingIntent.getActivity(context, 201, openAppIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )

            // 点击「目录 →」打开 App 并直达播放队列弹窗
            val openQueueIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_QUEUE, true)
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_queue,
                PendingIntent.getActivity(context, 202, openQueueIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )

            return views
        }

        private fun broadcastPendingIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, FieldnoteWidgetProvider::class.java).apply { this.action = action }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
