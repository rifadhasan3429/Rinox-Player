package com.rinox.videoplayer.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.media3.common.Player
import com.rinox.videoplayer.MainActivity
import com.rinox.videoplayer.R

class BackgroundAudioService : Service() {

    companion object {
        const val CHANNEL_ID = "rinox_bg_audio_channel"
        const val NOTIFICATION_ID = 4041
        const val ACTION_START = "com.rinox.videoplayer.ACTION_BG_START"
        const val ACTION_TOGGLE_PLAY = "com.rinox.videoplayer.ACTION_BG_TOGGLE"
        const val ACTION_STOP = "com.rinox.videoplayer.ACTION_BG_STOP"
        const val EXTRA_TITLE = "extra_video_title"

        var activeEngineRef: RinoxPlayerEngine? = null
        var onServiceStopPlayback: (() -> Unit)? = null
        @Volatile var isRunning: Boolean = false
            private set

        fun start(context: Context, title: String) {
            val intent = Intent(context, BackgroundAudioService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, BackgroundAudioService::class.java))
            } catch (_: Exception) {}
        }
    }

    private var currentTitle: String = "Rinox Background Audio"

    override fun onBind(intent: Intent?): IBinder? = null

    private var playerListener: Player.Listener? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createNotificationChannel()
        activeEngineRef?.exoPlayer?.let { player ->
            playerListener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    updateNotification(isPlaying)
                }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    updateNotification(activeEngineRef?.exoPlayer?.isPlaying == true)
                }
            }.also(player::addListener)
        }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY -> {
                val player = activeEngineRef?.exoPlayer
                if (player != null) {
                    if (player.isPlaying) player.pause() else player.play()
                    updateNotification(player.isPlaying)
                }
            }
            ACTION_STOP -> {
                activeEngineRef?.exoPlayer?.pause()
                onServiceStopPlayback?.invoke()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            else -> {
                val incomingTitle = intent?.getStringExtra(EXTRA_TITLE)
                if (!incomingTitle.isNullOrBlank()) {
                    currentTitle = incomingTitle
                }
                activeEngineRef?.exoPlayer?.let { player ->
                    if (playerListener == null) {
                        playerListener = object : Player.Listener {
                            override fun onIsPlayingChanged(isPlaying: Boolean) {
                                updateNotification(isPlaying)
                            }
                            override fun onPlaybackStateChanged(playbackState: Int) {
                                updateNotification(activeEngineRef?.exoPlayer?.isPlaying == true)
                            }
                        }.also(player::addListener)
                    }
                }
                val isPlaying = activeEngineRef?.exoPlayer?.isPlaying ?: false
                val notification = buildNotification(isPlaying)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun updateNotification(isPlaying: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(isPlaying))
    }

    private fun buildNotification(isPlaying: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, BackgroundAudioService::class.java).apply {
            action = ACTION_TOGGLE_PLAY
        }
        val togglePending = PendingIntent.getService(
            this, 1, toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, BackgroundAudioService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 2, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(currentTitle)
            .setContentText(if (isPlaying) "Playing audio in background" else "Paused")
            .setContentIntent(openPending)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pause" else "Play",
                togglePending
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                stopPending
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Background Audio Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps video audio playing in background"
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        activeEngineRef?.exoPlayer?.let { player ->
            playerListener?.let { listener ->
                try { player.removeListener(listener) } catch (_: Exception) {}
            }
        }
        playerListener = null
        isRunning = false
        super.onDestroy()
    }
}
