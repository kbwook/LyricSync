package com.lyricsync.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.lyricsync.player.MainActivity
import com.lyricsync.player.R
import com.lyricsync.player.audio.LyricSyncPlaybackService

/**
 * LyricSync 홈 화면 위젯 (4x1 / 4x2 리사이즈 지원).
 * 재생 중인 곡명/아티스트 표시 및 이전/재생·일시정지/다음 곡 제어를 제공합니다.
 */
class LyricSyncWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, widgetId, lastTitle, lastArtist, lastIsPlaying)
        }
    }

    companion object {
        @Volatile private var lastTitle: String = "LyricSync"
        @Volatile private var lastArtist: String = "음악을 선택하려면 탭하세요"
        @Volatile private var lastIsPlaying: Boolean = false

        fun updateAllWidgets(
            context: Context,
            title: String,
            artist: String,
            isPlaying: Boolean
        ) {
            lastTitle = title.ifBlank { "LyricSync" }
            lastArtist = artist.ifBlank { "알 수 없는 아티스트" }
            lastIsPlaying = isPlaying

            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, LyricSyncWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            for (id in ids) {
                updateSingleWidget(context, manager, id, lastTitle, lastArtist, lastIsPlaying)
            }
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
            title: String,
            artist: String,
            isPlaying: Boolean
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_lyricsync)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_artist, artist)
            views.setImageViewResource(
                R.id.widget_play_pause,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )

            // 앱 열기
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openPending = PendingIntent.getActivity(
                context, 100, openAppIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)

            // 재생 제어 PendingIntents -> LyricSyncPlaybackService
            views.setOnClickPendingIntent(R.id.widget_prev, serviceActionPendingIntent(context, LyricSyncPlaybackService.ACTION_PREV, 101))
            views.setOnClickPendingIntent(R.id.widget_play_pause, serviceActionPendingIntent(context, LyricSyncPlaybackService.ACTION_PLAY_PAUSE, 102))
            views.setOnClickPendingIntent(R.id.widget_next, serviceActionPendingIntent(context, LyricSyncPlaybackService.ACTION_NEXT, 103))

            manager.updateAppWidget(widgetId, views)
        }

        private fun serviceActionPendingIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, LyricSyncPlaybackService::class.java).apply {
                this.action = action
            }
            return PendingIntent.getService(
                context, reqCode, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
    }
}
