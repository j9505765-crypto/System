package com.system.habits.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.system.habits.MainActivity
import com.system.habits.SystemApplication
import com.system.habits.data.HabitEntity
import com.system.habits.data.ScheduleType
import com.system.habits.ui.isScheduledOn
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

object ReminderScheduler {
    const val CHANNEL_ID = "habit_reminders"
    const val KEY_HABIT_ID = "habit_id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(com.system.habits.R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = context.getString(com.system.habits.R.string.reminder_channel_description) }
            manager.createNotificationChannel(channel)
        }
    }

    fun schedule(context: Context, habit: HabitEntity, notificationsEnabled: Boolean) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        val name = workName(habit.id)
        if (!notificationsEnabled || !habit.reminderEnabled) {
            workManager.cancelUniqueWork(name)
            return
        }
        ensureChannel(context)
        val next = nextReminderDateTime(habit, LocalDateTime.now()) ?: run {
            workManager.cancelUniqueWork(name)
            return
        }
        val delayMinutes = Duration.between(LocalDateTime.now(), next).toMinutes().coerceAtLeast(1)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setInputData(workDataOf(KEY_HABIT_ID to habit.id))
            .build()
        workManager.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context, habitId: Long) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(workName(habitId))
    }

    private fun workName(habitId: Long) = "reminder-$habitId"

    fun nextReminderDateTime(habit: HabitEntity, now: LocalDateTime): LocalDateTime? {
        val safeMinutes = habit.reminderMinutes.coerceIn(0, 1439)
        val time = LocalTime.of(
            (safeMinutes / 60) % 24,
            safeMinutes % 60
        )
        // Monthly occurrences can be up to 31 days away and custom intervals
        // can exceed a week; the old fixed 8-day horizon silently dropped
        // those reminders. Search far enough to always find the next one.
        val searchDays = when (habit.schedule()) {
            ScheduleType.MONTHLY -> 40
            ScheduleType.CUSTOM -> (habit.customIntervalDays.coerceAtLeast(1).toLong() + 2).coerceAtMost(100_000L).toInt()
            else -> 8
        }
        for (offset in 0..searchDays) {
            val date: LocalDate = now.toLocalDate().plusDays(offset.toLong())
            val candidate = date.atTime(time)
            if (candidate.isAfter(now) && isScheduledOn(habit, date)) return candidate
        }
        return null
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val habitId = inputData.getLong(ReminderScheduler.KEY_HABIT_ID, -1L)
        if (habitId < 0) return Result.success()
        val app = applicationContext as? SystemApplication ?: return Result.failure()
        val prefs = app.repository.prefs.current()
        if (!prefs.notificationsEnabled) return Result.success()
        val habit = app.database.habitDao().byId(habitId) ?: return Result.success()
        if (!habit.reminderEnabled) return Result.success()

        ReminderScheduler.ensureChannel(applicationContext)
        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            habitId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(habit.name)
            .setContentText("Time for your habit. Tap to open System.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        val canPost = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (canPost) {
            runCatching { NotificationManagerCompat.from(applicationContext).notify(habitId.toInt(), notification) }
        }
        ReminderScheduler.schedule(applicationContext, habit, prefs.notificationsEnabled)
        return Result.success()
    }
}
