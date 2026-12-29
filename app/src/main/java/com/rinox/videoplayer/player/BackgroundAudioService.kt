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
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import com.rinox.videoplayer.MainActivity
import com.rinox.videoplayer.R

@OptIn(UnstableApi::class)
class BackgroundAudioService : Service() {

    companion object {
        const val CHANNEL_ID = "rinox_bg_audio_channel"
        const val NOTIFICATION_ID = 4041
        const val ACTION_START = "com.rinox.videoplayer.ACTION_BG_START"
        const val ACTION_TOGGLE_PLAY = "com.rinox.videoplayer.ACTION_BG_TOGGLE"
        const val ACTION_STOP = "com.rinox.videoplayer.ACTION_BG_STOP"
        const val EXTRA_TITLE = "extra_video_title"

        @Volatile
        var activeEngineRef: RinoxPlayerEngine? = null

        @Volatile
        var onServiceStopPlayback: (() -> Unit)? = null

        @Volatile
        var onServiceStartFailed: (() -> Unit)? = null

        @Volatile
        var isServiceRunning: Boolean = false

        fun start(context: Context, title: String): Boolean {
            return try {
                val intent = Intent(context, BackgroundAudioService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_TITLE, title)
                }
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (_: Exception) {
                false
            }
        }

        fun stop(context: Context) {
            try {
                isServiceRunning = false
                context.stopService(Intent(context, BackgroundAudioService::class.java))
            } catch (_: Exception) {}
        }
    }

    private var currentTitle: String = "Rinox Background Audio"
    private var mediaSession: MediaSession? = null
    private var boundPlayer: Player? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isServiceRunning) {
                updateNotification(isPlaying || (boundPlayer?.playWhenReady == true))
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && isServiceRunning) {
                updateNotification(false)
            }
        }
    }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        attachPlayerAndSession()
    }

    private fun attachPlayerAndSession() {
        val player = activeEngineRef?.exoPlayer ?: return
        if (boundPlayer === player && mediaSession != null) return
        detachPlayerAndSession()
        boundPlayer = player
        player.addListener(playerListener)
        try {
            mediaSession = MediaSession.Builder(this, player)
                .setId("RinoxBgAudioSession")
                .build()
        } catch (_: Exception) {
            mediaSession = null
        }
    }

    private fun detachPlayerAndSession() {
        try {
            boundPlayer?.removeListener(playerListener)
        } catch (_: Exception) {}
        boundPlayer = null
        try {
            mediaSession?.release()
        } catch (_: Exception) {}
        mediaSession = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        attachPlayerAndSession()
        when (intent?.action) {
            ACTION_TOGGLE_PLAY -> {
                val player = activeEngineRef?.exoPlayer
                if (player == null) {
                    isServiceRunning = false
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                val shouldPlay = !(player.playWhenReady || player.isPlaying)
                player.playWhenReady = shouldPlay
                if (shouldPlay) player.play() else player.pause()
                updateNotification(shouldPlay && player.playbackState != Player.STATE_ENDED)
            }

            ACTION_STOP -> {
                activeEngineRef?.exoPlayer?.let { player ->
                    player.playWhenReady = false
                    player.pause()
                }
                val stopCallback = onServiceStopPlayback
                stopCallback?.invoke()
                isServiceRunning = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                // If the screen was already disposed, the service is the last
                // owner of the engine and must release it after an explicit Stop.
                if (stopCallback == null) {
                    activeEngineRef?.release()
                    activeEngineRef = null
                }
                stopSelf(startId)
            }

            ACTION_START -> {
                val player = activeEngineRef?.exoPlayer
                if (player == null) {
                    isServiceRunning = false
                    val failureCallback = onServiceStartFailed
                    failureCallback?.invoke()
                    if (failureCallback == null) {
                        activeEngineRef?.release()
                        activeEngineRef = null
                    }
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf(startId)
                    return START_NOT_STICKY
                }

                intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }?.let {
                    currentTitle = it
                }

                try {
                    val wantsPlayback = player.playWhenReady || player.isPlaying
                    val notification = buildNotification(wantsPlayback)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                    isServiceRunning = true
                    if (wantsPlayback) {
                        player.playWhenReady = true
                        player.play()
                    }
                    updateNotification(player.isPlaying || player.playWhenReady)
                } catch (_: Exception) {
                    isServiceRunning = false
                    val failureCallback = onServiceStartFailed
                    failureCallback?.invoke()
                    if (failureCallback == null) {
                        activeEngineRef?.release()
                        activeEngineRef = null
                    }
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
            }

            else -> {
                isServiceRunning = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun updateNotification(isPlaying: Boolean) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, buildNotification(isPlaying))
        } catch (_: Exception) {}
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

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(currentTitle)
            .setContentText(if (isPlaying) "Playing audio in background" else "Paused")
            .setContentIntent(openPending)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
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

        mediaSession?.let { session ->
            builder.setStyle(
                MediaStyleNotificationHelper.MediaStyle(session)
                    .setShowActionsInCompactView(0, 1)
            )
        }

        return builder.build()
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
        isServiceRunning = false
        detachPlayerAndSession()
        super.onDestroy()
    }
}
