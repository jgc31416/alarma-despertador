package com.despertador.domain.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.despertador.data.local.DespertadorDatabase
import com.despertador.data.repository.AlarmRepositoryImpl
import com.despertador.domain.repository.AlarmRepository
import com.despertador.service.AlarmPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val alarmId = intent.getLongExtra(AndroidAlarmScheduler.EXTRA_ALARM_ID, -1L)
        val alarmLabel = intent.getStringExtra(AndroidAlarmScheduler.EXTRA_ALARM_LABEL) ?: ""
        val audioPath = intent.getStringExtra(AndroidAlarmScheduler.EXTRA_AUDIO_PATH) ?: ""
        val vibrate = intent.getBooleanExtra(AndroidAlarmScheduler.EXTRA_VIBRATE, false)

        val serviceIntent = Intent(appContext, AlarmPlaybackService::class.java).apply {
            putExtra(AndroidAlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AndroidAlarmScheduler.EXTRA_ALARM_LABEL, alarmLabel)
            putExtra(AndroidAlarmScheduler.EXTRA_AUDIO_PATH, audioPath)
            putExtra(AndroidAlarmScheduler.EXTRA_VIBRATE, vibrate)
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Re-arm before ringing, so a crash while ringing cannot end the recurrence.
                // Ringing matters more: never let a slow or failing database hold it back.
                val rescheduling = launch { rescheduleFromDatabase(appContext, alarmId) }
                withTimeoutOrNull(MAX_RING_DELAY_MS) { rescheduling.join() }
                ContextCompat.startForegroundService(appContext, serviceIntent)
                rescheduling.join()
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun rescheduleFromDatabase(context: Context, alarmId: Long) {
        try {
            val database = DespertadorDatabase.open(context)
            try {
                rescheduleIfRecurring(
                    alarmId,
                    AlarmRepositoryImpl(database.alarmDao()),
                    AndroidAlarmScheduler(context)
                )
            } finally {
                database.close()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not schedule the next occurrence of alarm $alarmId", e)
        }
    }

    private companion object {
        const val TAG = "AlarmReceiver"
        const val MAX_RING_DELAY_MS = 1_000L
    }
}

/**
 * Schedules the next occurrence of a recurring alarm that has just fired, so the recurrence does
 * not depend on the user pressing Dismiss or Snooze.
 */
internal suspend fun rescheduleIfRecurring(
    alarmId: Long,
    repository: AlarmRepository,
    scheduler: AlarmScheduler
) {
    val alarm = repository.getAlarmById(alarmId) ?: return
    if (alarm.isEnabled && alarm.isRecurring) {
        scheduler.schedule(alarm)
    }
}
