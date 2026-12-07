package com.maamouriyati.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.maamouriyati.app.data.ReminderLogic
import com.maamouriyati.app.data.Repo
import com.maamouriyati.app.data.STATUS_DONE
import com.maamouriyati.app.data.STEP_DONE

/** مستقبل المنبهات: بيطلّع الإشعار، وبيتعامل مع «تم» و«تأجيل»، وبيعيد الجدولة بعد الريستارت. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra(Reminders.EXTRA_KIND) ?: ReminderLogic.KIND_STEP
        val id = intent.getLongExtra(Reminders.EXTRA_ID, 0)
        val title = intent.getStringExtra(Reminders.EXTRA_TITLE) ?: ReminderLogic.stepTitleLine()
        val body = intent.getStringExtra(Reminders.EXTRA_BODY) ?: ""
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> Reminders.rescheduleAll(context)

            Reminders.ACTION_DONE -> if (id > 0) {
                val repo = Repo(context)
                if (kind == ReminderLogic.KIND_TASK) {
                    repo.setTaskStatus(id, STATUS_DONE)
                    repo.setTaskRemindAt(id, 0)
                } else {
                    repo.setStepStatus(id, STEP_DONE)
                    repo.setRemindAt(id, 0)
                }
                Reminders.cancel(context, kind, id)
            }

            Reminders.ACTION_SNOOZE -> if (id > 0) {
                val at = ReminderLogic.snoozeAt(System.currentTimeMillis())
                val repo = Repo(context)
                if (kind == ReminderLogic.KIND_TASK) repo.setTaskRemindAt(id, at) else repo.setRemindAt(id, at)
                Reminders.schedule(context, kind, id, title, body, at)
            }

            else -> if (id > 0) Reminders.show(context, kind, id, title, body)
        }
    }
}
