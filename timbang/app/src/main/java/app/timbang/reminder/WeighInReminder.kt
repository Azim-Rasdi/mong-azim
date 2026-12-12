package app.timbang.reminder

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
import app.timbang.Graph
import app.timbang.MainActivity
import app.timbang.R
import app.timbang.core.Reminder
import app.timbang.data.Repository
import app.timbang.data.SettingsStore
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Decides whether to nudge the phone's owner to weigh in: on, and no weigh-in of theirs today. */
class WeighInReminder(
    private val repo: Repository,
    private val settings: SettingsStore,
    private val notify: () -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    suspend fun check() {
        if (!settings.reminderOn.first()) return
        val people = repo.people().first()
        val owner = people.firstOrNull { it.sendsToHealthConnect } ?: people.firstOrNull() ?: return
        val today = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()
        if (Reminder.shouldRemind(repo.readings().first(), owner.id, today)) notify()
    }

    suspend fun delayToNextMillis(): Long {
        val now = Instant.ofEpochMilli(clock()).atZone(zone)
        return Reminder.next(now, settings.reminderTime.first()).toInstant().toEpochMilli() - clock()
    }
}

/** Runs at the chosen time each day, then books the next day. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        val repo = Graph.repo(app)
        if (!repo.settings.reminderOn.first()) return Result.success()
        runCatching { WeighInReminder(repo, repo.settings, notify = { show(app) }).check() }
        schedule(app)
        return Result.success()
    }

    companion object {
        private const val WORK = "timbang-weigh-in-reminder"
        private const val CHANNEL = "weigh_in_reminder"

        /** Books the next reminder, or cancels it when the reminder is off. */
        suspend fun schedule(context: Context) {
            val repo = Graph.repo(context)
            val wm = WorkManager.getInstance(context)
            if (!repo.settings.reminderOn.first()) { wm.cancelUniqueWork(WORK); return }
            val delay = WeighInReminder(repo, repo.settings, notify = {}).delayToNextMillis()
            val request = OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
            wm.enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
        }

        private fun show(context: Context) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Weigh-in reminder", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Time to weigh in")
                .setContentText("Open Timbang and step on the scale.")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(1, n)
        }
    }
}
