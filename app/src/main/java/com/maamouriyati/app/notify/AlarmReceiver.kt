package com.maamouriyati.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.maamouriyati.app.data.Repo
import com.maamouriyati.app.data.STEP_DONE

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val stepId = intent.getLongExtra("step_id", 0)
        val title = intent.getStringExtra("title") ?: "خطوة"
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> Reminders.rescheduleAll(context)
            Reminders.ACTION_DONE -> {
                if (stepId > 0) Repo(context).setStepStatus(stepId, STEP_DONE)
            }
            Reminders.ACTION_SNOOZE -> {
                if (stepId > 0) {
                    val at = System.currentTimeMillis() + 10 * 60 * 1000
                    Repo(context).setRemindAt(stepId, at)
                    Reminders.schedule(context, stepId, title, at)
                }
            }
            else -> Reminders.show(context, stepId, title)
        }
    }
}
