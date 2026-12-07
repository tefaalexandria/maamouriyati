package com.maamouriyati.app.notify

import com.maamouriyati.app.data.I18n
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.maamouriyati.app.MainActivity
import com.maamouriyati.app.R
import com.maamouriyati.app.data.ReminderLogic
import com.maamouriyati.app.data.Repo

/**
 * تنبيهات المواعيد: مهمة ليها وقت، وخطوة جوه مهمة ليها وقت.
 * المنبهات بتتسجل على AlarmManager، وبتترجع تتسجل لوحدها بعد ريستارت الجهاز.
 */
object Reminders {
    const val CHANNEL = "steps"
    const val ACTION_FIRE = "com.maamouriyati.app.FIRE"
    const val ACTION_DONE = "com.maamouriyati.app.DONE"
    const val ACTION_SNOOZE = "com.maamouriyati.app.SNOOZE"
    const val EXTRA_KIND = "kind"
    const val EXTRA_ID = "item_id"
    const val EXTRA_TITLE = "title"
    const val EXTRA_BODY = "body"

    private const val STEP_REQUEST = 100000
    private const val TASK_REQUEST = 200000
    private const val STEP_NOTE = 1000
    private const val TASK_NOTE = 5000

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL, I18n.t("تنبيهات المواعيد"), NotificationManager.IMPORTANCE_HIGH)
            ch.description = I18n.t("تنبيه على ميعاد المهمة أو الخطوة")
            ctx.getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }

    /** هل التطبيق مسموح له يطلّع إشعارات؟ */
    fun canNotify(ctx: Context): Boolean =
        try {
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        } catch (e: Exception) {
            true
        }

    /** هل مسموح بالمنبه الدقيق؟ على أندرويد 12+ المستخدم لازم يسمح بيه. */
    fun canExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    fun openNotificationSettings(ctx: Context) {
        try {
            val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (e: Exception) {
            // الجهاز مش مدعّم — مفيش حاجة تتعمل
        }
    }

    fun openExactAlarmSettings(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            val i = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .setData(Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (e: Exception) {
            try {
                ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e2: Exception) {
                // مفيش شاشة إعدادات نفتحها
            }
        }
    }

    private fun requestCode(kind: String, id: Long): Int =
        if (kind == ReminderLogic.KIND_TASK) TASK_REQUEST + id.toInt() else STEP_REQUEST + id.toInt()

    private fun noteId(kind: String, id: Long): Int =
        if (kind == ReminderLogic.KIND_TASK) TASK_NOTE + id.toInt() else STEP_NOTE + id.toInt()

    private fun alarmIntent(ctx: Context, kind: String, id: Long, action: String, title: String, body: String): Intent =
        Intent(ctx, AlarmReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_KIND, kind)
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
        }

    private fun pending(ctx: Context, kind: String, id: Long, action: String, title: String, body: String): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, requestCode(kind, id),
            alarmIntent(ctx, kind, id, action, title, body),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** بيسجّل منبه على الوقت المطلوب. بيرجع false لو الوقت فات أو مش مسموح يسجّل. */
    fun schedule(ctx: Context, kind: String, id: Long, title: String, body: String, atMillis: Long): Boolean {
        if (!ReminderLogic.shouldSchedule(atMillis, System.currentTimeMillis())) return false
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return false
        val pi = pending(ctx, kind, id, ACTION_FIRE, title, body)
        return try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms() ->
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
                else -> am.setExact(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }
            true
        } catch (e: SecurityException) {
            try {
                am.set(AlarmManager.RTC_WAKEUP, atMillis, pi)
                true
            } catch (e2: Exception) {
                false
            }
        }
    }

    fun cancel(ctx: Context, kind: String, id: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pending(ctx, kind, id, ACTION_FIRE, "", ""))
    }

    fun show(ctx: Context, kind: String, id: Long, title: String, body: String) {
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, I18n.t("تم"), pending(ctx, kind, id, ACTION_DONE, title, body))
            .addAction(0, I18n.t("تأجيل ١٠ دقايق"), pending(ctx, kind, id, ACTION_SNOOZE, title, body))
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(noteId(kind, id), n)
        } catch (e: SecurityException) {
            // المستخدم رافض الإشعارات — الشاشة بتوريه تحذير.
        }
    }

    /** بيعيد تسجيل كل التنبيهات المستقبلية: بعد ريستارت الجهاز أو تحديث التطبيق. */
    fun rescheduleAll(ctx: Context) {
        val repo = Repo(ctx)
        val now = System.currentTimeMillis()
        repo.taskReminders().forEach { r ->
            if (ReminderLogic.shouldSchedule(r.at, now)) {
                schedule(
                    ctx, ReminderLogic.KIND_TASK, r.id,
                    ReminderLogic.taskTitleLine(),
                    ReminderLogic.taskBody(r.taskTitle, r.clientName),
                    r.at
                )
            }
        }
        repo.stepReminders().forEach { r ->
            if (ReminderLogic.shouldSchedule(r.at, now)) {
                schedule(
                    ctx, ReminderLogic.KIND_STEP, r.id,
                    ReminderLogic.stepTitleLine(),
                    ReminderLogic.stepBody(r.taskTitle, r.stepTitle),
                    r.at
                )
            }
        }
    }
}
