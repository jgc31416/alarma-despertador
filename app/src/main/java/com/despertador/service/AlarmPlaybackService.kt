package com.despertador.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.despertador.R
import com.despertador.domain.scheduling.AndroidAlarmScheduler
import com.despertador.ui.ringing.RingingActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class AlarmPlaybackService : Service() {

    private var exoPlayer: ExoPlayer? = null
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private var volumeRampJob: Job? = null
    private var autoSilenceJob: Job? = null

    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private val audioFocusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .build()
    }

    private val vibrator: Vibrator by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ALARM) {
            stopSelf()
            return START_NOT_STICKY
        }

        val alarmId = intent?.getLongExtra(AndroidAlarmScheduler.EXTRA_ALARM_ID, -1L) ?: -1L
        val alarmLabel = intent?.getStringExtra(AndroidAlarmScheduler.EXTRA_ALARM_LABEL) ?: ""
        val audioPath = intent?.getStringExtra(AndroidAlarmScheduler.EXTRA_AUDIO_PATH) ?: ""
        val vibrate = intent?.getBooleanExtra(AndroidAlarmScheduler.EXTRA_VIBRATE, false) ?: false

        val notification = buildForegroundNotification(alarmId, alarmLabel)
        startForeground(NOTIFICATION_ID, notification)

        startPlayback(audioPath)
        // A previous alarm may still be ringing with a different vibration setting.
        vibrator.cancel()
        if (vibrate) startVibration()
        startAutoSilenceTimer()

        return START_STICKY
    }

    private fun startPlayback(audioPath: String) {
        exoPlayer?.release()

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_ALARM)
            .build()

        // ExoPlayer throws if asked to handle audio focus for USAGE_ALARM, so request it ourselves.
        // Focus only pauses other media: the alarm must ring even if the request is denied.
        audioManager.requestAudioFocus(audioFocusRequest)

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.repeatMode = Player.REPEAT_MODE_ONE

        val file = File(audioPath)
        val mediaItem = if (file.exists() && file.isFile) {
            MediaItem.fromUri(file.toURI().toString())
        } else {
            MediaItem.fromUri(resolveDefaultAlarmUri())
        }

        player.setMediaItem(mediaItem)
        player.volume = 0.2f // Gentle wake initial volume (20%)
        player.prepare()
        player.play()
        exoPlayer = player

        startGentleWakeRamp(player)
    }

    /**
     * Resolves the system alarm sound to its underlying media URI. ExoPlayer cannot open the
     * symbolic `Settings.System.DEFAULT_ALARM_ALERT_URI` directly (FileNotFoundException).
     */
    private fun resolveDefaultAlarmUri(): Uri =
        RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE)
            ?: Settings.System.DEFAULT_ALARM_ALERT_URI

    private fun startGentleWakeRamp(player: ExoPlayer) {
        volumeRampJob?.cancel()
        volumeRampJob = serviceScope.launch {
            // 30 seconds linear ramp from 0.2f to 1.0f in 10 steps (3 seconds each)
            var currentVolume = 0.2f
            val targetVolume = 1.0f
            val totalSteps = 10
            val stepDelayMs = 3000L
            val stepIncrement = (targetVolume - currentVolume) / totalSteps

            for (i in 1..totalSteps) {
                delay(stepDelayMs)
                if (!isActive) break
                currentVolume = (currentVolume + stepIncrement).coerceAtMost(targetVolume)
                player.volume = currentVolume
            }
        }
    }

    /** Vibrates until cancelled. The alarm usage lets it run in the background and in silent mode. */
    private fun startVibration() {
        val effect = VibrationEffect.createWaveform(VIBRATION_PATTERN_MS, /* repeat = */ 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(
                effect,
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .build()
            )
        }
    }

    private fun startAutoSilenceTimer() {
        autoSilenceJob?.cancel()
        autoSilenceJob = serviceScope.launch {
            // 10 minutes safety timeout (600,000 ms)
            delay(10 * 60 * 1000L)
            if (isActive) {
                stopSelf()
            }
        }
    }

    private fun buildForegroundNotification(alarmId: Long, alarmLabel: String): Notification {
        // The full-screen intent is the only way to open the ringing screen: Android blocks
        // startActivity() from here, and racing the two left the display off or opened it twice.
        val fullScreenIntent = Intent(this, RingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(AndroidAlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AndroidAlarmScheduler.EXTRA_ALARM_LABEL, alarmLabel)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            0,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = alarmLabel.ifBlank { getString(R.string.app_name) }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(getString(R.string.app_name))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            // Android may otherwise hold this notification back for 10 seconds, leaving the alarm
            // ringing with the display off.
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Alarm Ringing Service",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Foreground playback channel for active alarms"
                setSound(null, null)
                // Vibration is a per-alarm choice, handled by startVibration().
                enableVibration(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
            manager?.deleteNotificationChannel(VIBRATING_CHANNEL_ID)
        }
    }

    override fun onDestroy() {
        volumeRampJob?.cancel()
        autoSilenceJob?.cancel()
        serviceScope.cancel()
        vibrator.cancel()
        exoPlayer?.stop()
        exoPlayer?.release()
        exoPlayer = null
        audioManager.abandonAudioFocusRequest(audioFocusRequest)
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "alarm_ringing_channel"

        // Used by early versions. It always vibrated, which cannot be changed on an existing channel.
        private const val VIBRATING_CHANNEL_ID = "alarm_playback_channel"
        private val VIBRATION_PATTERN_MS = longArrayOf(0, 800, 800)
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP_ALARM = "com.despertador.ACTION_STOP_ALARM"
    }
}
