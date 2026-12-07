package com.maamouriyati.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.*
import com.maamouriyati.app.notify.AlarmReceiver
import com.maamouriyati.app.notify.Reminders
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class ReminderLogicTest {

    private lateinit var ctx: Context
    private lateinit var repo: Repo

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.deleteDatabase("maamouriyati.db")
        repo = Repo(ctx)
        Reminders.ensureChannel(ctx)
    }

    // ---------- نص الإشعار ----------

    @Test
    fun taskBody_hasTaskNameAndClient() {
        assertEquals("تجديد سجل تجاري — شركة النور", ReminderLogic.taskBody("تجديد سجل تجاري", "شركة النور"))
        assertEquals("تجديد سجل تجاري", ReminderLogic.taskBody("تجديد سجل تجاري", "  "))
        assertEquals("مهمة — عميل", ReminderLogic.taskBody("", "عميل"))
    }

    @Test
    fun stepBody_hasTaskNameAndStep() {
        assertEquals("تجديد سجل — تقديم الطلب", ReminderLogic.stepBody("تجديد سجل", "تقديم الطلب"))
        assertEquals("تقديم الطلب", ReminderLogic.stepBody("", "تقديم الطلب"))
    }

    // ---------- المتأخر ----------

    @Test
    fun overdue_usesTimeWhenPresent_andEndOfDayWhenNot() {
        val date = "2026-12-07"
        val noon = Today.epoch(date, "12:00")
        // مهمة النهاردة الساعة ٩ الصبح: متأخرة بعد الظهر
        assertTrue(ReminderLogic.isOverdue(date, "09:00", noon))
        // مهمة النهاردة الساعة ٣ العصر: لسه مش متأخرة
        assertFalse(ReminderLogic.isOverdue(date, "15:00", noon))
        // من غير وقت: بتعتبر آخر اليوم، فمش متأخرة قبل ٢٣:٥٩
        assertFalse(ReminderLogic.isOverdue(date, "", noon))
        assertTrue(ReminderLogic.isOverdue(date, "", Today.epoch(date, "23:59") + 60_000))
        // من غير تاريخ: مش متأخرة
        assertFalse(ReminderLogic.isOverdue("", "", noon))
    }

    // ---------- تسجيل المنبه ----------

    @Test
    fun scheduleTask_registersAlarmAtTheExactMoment() {
        val at = System.currentTimeMillis() + 5 * 60_000
        val ok = Reminders.schedule(
            ctx, ReminderLogic.KIND_TASK, 11,
            ReminderLogic.taskTitleLine(),
            ReminderLogic.taskBody("تجديد سجل تجاري", "شركة النور"), at
        )
        assertTrue(ok)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val alarm = shadowOf(am).nextScheduledAlarm
        assertNotNull("لازم يكون فيه منبه مسجّل", alarm)
        assertEquals(at, alarm.triggerAtTime)
    }

    @Test
    fun scheduleTask_inThePast_isNotRegistered() {
        val ok = Reminders.schedule(
            ctx, ReminderLogic.KIND_TASK, 12,
            ReminderLogic.taskTitleLine(), "مهمة فاتت", System.currentTimeMillis() - 60_000
        )
        assertFalse(ok)
        assertNull(shadowOf(ctx.getSystemService(AlarmManager::class.java)).nextScheduledAlarm)
    }

    // ---------- الإشعار نفسه ----------

    @Test
    fun showTask_postsNotificationWithTitleAndText() {
        Reminders.show(
            ctx, ReminderLogic.KIND_TASK, 11,
            ReminderLogic.taskTitleLine(),
            ReminderLogic.taskBody("تجديد سجل تجاري", "شركة النور")
        )
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val all = shadowOf(nm).allNotifications
        assertEquals(1, all.size)
        assertEquals("موعد مهمة", all[0].extras.getString("android.title"))
        assertEquals("تجديد سجل تجاري — شركة النور", all[0].extras.getString("android.text"))
        // زرارين: تم + تأجيل
        assertEquals(2, all[0].actions.size)
    }

    @Test
    fun showStep_postsNotificationWithTaskAndStep() {
        Reminders.show(
            ctx, ReminderLogic.KIND_STEP, 5,
            ReminderLogic.stepTitleLine(),
            ReminderLogic.stepBody("تجديد سجل", "تقديم الطلب")
        )
        val all = shadowOf(ctx.getSystemService(NotificationManager::class.java)).allNotifications
        assertEquals("موعد خطوة", all[0].extras.getString("android.title"))
        assertEquals("تجديد سجل — تقديم الطلب", all[0].extras.getString("android.text"))
    }

    // ---------- الاستمرار بعد الريستارت ----------

    @Test
    fun boot_reschedulesTaskAndStepReminders() {
        val clientId = repo.saveClient(Client(name = "شركة النور"))
        val at = System.currentTimeMillis() + 60 * 60_000
        val taskId = repo.saveTask(
            Task(clientId = clientId, title = "تجديد سجل تجاري", dueDate = Today.value(), dueTime = "10:00", remindAt = at)
        )
        val stepId = repo.saveStep(Step(taskId = taskId, title = "تقديم الطلب", date = Today.value(), time = "11:00"))
        repo.setRemindAt(stepId, at + 60_000)

        AlarmReceiver().onReceive(ctx, Intent(Intent.ACTION_BOOT_COMPLETED))
        val alarms = shadowOf(ctx.getSystemService(AlarmManager::class.java)).scheduledAlarms
        assertEquals(2, alarms.size)
        assertTrue(alarms.any { it.triggerAtTime == at })
        assertTrue(alarms.any { it.triggerAtTime == at + 60_000 })
    }

    @Test
    fun packageReplaced_reschedulesAndPostsNoNotification() {
        val clientId = repo.saveClient(Client(name = "عميل"))
        val at = System.currentTimeMillis() + 30 * 60_000
        repo.saveTask(Task(clientId = clientId, title = "مهمة", remindAt = at))

        AlarmReceiver().onReceive(ctx, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        val all = shadowOf(ctx.getSystemService(NotificationManager::class.java)).allNotifications
        assertTrue("تحديث التطبيق ميعملش إشعار", all.isEmpty())
        assertNotNull(shadowOf(ctx.getSystemService(AlarmManager::class.java)).nextScheduledAlarm)
    }

    // ---------- التخزين ----------

    @Test
    fun taskDueTimeAndReminder_surviveSaveAndReload() {
        val clientId = repo.saveClient(Client(name = "عميل"))
        val at = System.currentTimeMillis() + 90 * 60_000
        val id = repo.saveTask(
            Task(clientId = clientId, title = "مهمة بوقت", dueDate = "2026-12-20", dueTime = "13:45", remindAt = at)
        )
        val back = repo.task(id)
        assertNotNull(back)
        assertEquals("13:45", back!!.dueTime)
        assertEquals(at, back.remindAt)
        assertEquals(1, repo.taskReminders().size)
        assertEquals("عميل", repo.taskReminders()[0].clientName)
    }

    @Test
    fun doneTask_isNotRescheduled() {
        val clientId = repo.saveClient(Client(name = "عميل"))
        val at = System.currentTimeMillis() + 60 * 60_000
        val id = repo.saveTask(Task(clientId = clientId, title = "خلصت", status = STATUS_DONE, remindAt = at))
        assertTrue(repo.taskReminders().isEmpty())
        AlarmReceiver().onReceive(ctx, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNull(shadowOf(ctx.getSystemService(AlarmManager::class.java)).nextScheduledAlarm)
        assertTrue(id > 0)
    }
}
