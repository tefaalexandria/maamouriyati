package com.maamouriyati.app.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.maamouriyati.app.MainActivity
import com.maamouriyati.app.R
import com.maamouriyati.app.data.Repo

object Reminders {
    const val CHANNEL = "steps"
    const val ACTION_FIRE = "com.maamouriyati.app.FIRE"
    const val ACTION_DONE = "com.maamouriyati.app.DONE"
    const val ACTION_SNOOZE = "com.maamouriyati.app.SNOOZE"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL, "تنبيهات الخطوات", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "منبهات مواعيد خطوات المأموريات"
            ctx.getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }

    private fun pending(ctx: Context, stepId: Long, action: String, title: String, requestCode: Int): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java).apply {
            this.action = action
            putExtra("step_id", stepId)
            putExtra("title", title)
        }
        return PendingIntent.getBroadcast(
            ctx, requestCode, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedule(ctx: Context, stepId: Long, title: String, atMillis: Long) {
        if (atMillis <= System.currentTimeMillis()) return
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx, stepId, ACTION_FIRE, title, stepId.toInt())
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }
        } catch (e: SecurityException) {
            am.set(AlarmManager.RTC_WAKEUP, atMillis, pi)
        }
    }

    fun cancel(ctx: Context, stepId: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pending(ctx, stepId, ACTION_FIRE, "", stepId.toInt()))
    }

    fun show(ctx: Context, stepId: Long, title: String) {
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("موعد خطوة")
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(title))
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "تم", pending(ctx, stepId, ACTION_DONE, title, stepId.toInt() + 100000))
            .addAction(0, "تأجيل ١٠ دقايق", pending(ctx, stepId, ACTION_SNOOZE, title, stepId.toInt() + 200000))
            .build()
        try {
            ctx.getSystemService(NotificationManager::class.java)?.notify(stepId.toInt(), n)
        } catch (e: SecurityException) {
            // صلاحية الإشعارات غير ممنوحة
        }
    }

    fun rescheduleAll(ctx: Context) {
        val repo = Repo(ctx)
        val now = System.currentTimeMillis()
        repo.reminderRows().forEach { (id, at) ->
            if (at > now) {
                val s = repo.step(id)
                schedule(ctx, id, s?.title ?: "خطوة", at)
            }
        }
    }
}
