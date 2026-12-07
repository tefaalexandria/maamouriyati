package com.maamouriyati.app.data

/**
 * منطق المواعيد والتنبيهات في صورة دوال نقية (من غير أي اعتماد على أندرويد)،
 * عشان يتست من غير جهاز: حساب الوقت، «متأخر»، ونص الإشعار.
 */
object ReminderLogic {
    const val KIND_TASK = "task"
    const val KIND_STEP = "step"

    /** عنوان إشعار المهمة. */
    fun taskTitleLine(): String = "موعد مهمة"

    /** عنوان إشعار الخطوة. */
    fun stepTitleLine(): String = "موعد خطوة"

    /** نص إشعار المهمة: اسم المهمة — اسم العميل. */
    fun taskBody(taskTitle: String, clientName: String): String {
        val t = taskTitle.trim().ifBlank { "مهمة" }
        val c = clientName.trim()
        return if (c.isBlank()) t else "$t — $c"
    }

    /** نص إشعار الخطوة: اسم المهمة — اسم الخطوة. */
    fun stepBody(taskTitle: String, stepTitle: String): String {
        val s = stepTitle.trim().ifBlank { "خطوة" }
        val t = taskTitle.trim()
        return if (t.isBlank()) s else "$t — $s"
    }

    /** هل الموعد فات؟ من غير وقت بنعتبر آخر اليوم. */
    fun isOverdue(date: String, time: String, now: Long): Boolean {
        if (date.isBlank()) return false
        val at = Today.epoch(date, time.ifBlank { "23:59" })
        return at > 0 && at < now
    }

    /** بنسجّل المنبه لو وقته لسه جاي. */
    fun shouldSchedule(at: Long, now: Long): Boolean = at > now

    fun snoozeAt(now: Long): Long = now + 10 * 60 * 1000L
}
