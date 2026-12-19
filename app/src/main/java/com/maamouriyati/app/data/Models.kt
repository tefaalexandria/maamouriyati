package com.maamouriyati.app.data

data class Client(
    val id: Long = 0,
    val name: String = "",
    val phone: String = "",
    val nationalId: String = "",
    val address: String = "",
    val email: String = "",
    val type: String = "",
    /** مأمورية الضرائب اللي ملف العميل تابع لها (نص حر). */
    val mandate: String = "",
    /** نوع الإقرار: سنوي فقط / شهري / شهري مبسط. */
    val declaration: String = "",
    /** رقم التسجيل الضريبي (RIN) — بيستخدم في الاستعلام من المصلحة. */
    val taxNo: String = "",
    /** النشاط — من استعلام بوابة الفاتورة الإلكترونية. */
    val activity: String = "",
    /** الموقف الضريبي (حالة الممول) — من الاستعلام. */
    val taxStatus: String = "",
    /** رقم الملف الضريبي — من الاستعلام. */
    val taxFileNo: String = "",
    /** القطاع — من الاستعلام. */
    val sector: String = "",
    /** المحافظة — من الاستعلام. */
    val governorate: String = "",
    val notes: String = "",
    val deletedAt: Long = 0
)

data class Company(
    val id: Long = 0,
    val clientId: Long = 0,
    val name: String = "",
    val legalForm: String = "",
    val activity: String = "",
    val crn: String = "",
    val taxNo: String = "",
    val address: String = "",
    val foundedAt: String = "",
    val contact: String = "",
    val notes: String = ""
)

data class Task(
    val id: Long = 0,
    val clientId: Long = 0,
    val companyId: Long? = null,
    val title: String = "",
    val type: String = "",
    val entity: String = "",
    val startDate: String = "",
    val dueDate: String = "",
    val dueTime: String = "",
    val assignee: String = "",
    val status: String = STATUS_NEW,
    val priority: String = PRIO_NORMAL,
    val description: String = "",
    val notes: String = "",
    val createdAt: Long = 0,
    /** وقت التنبيه المسجّل (مللي ثانية)، صفر = مفيش تنبيه. */
    val remindAt: Long = 0
)

data class Step(
    val id: Long = 0,
    val taskId: Long = 0,
    val title: String = "",
    val description: String = "",
    val date: String = "",
    val time: String = "",
    val status: String = STEP_PENDING,
    val placeName: String = "",
    val lat: String = "",
    val lng: String = "",
    val mapsUrl: String = "",
    val employeeName: String = "",
    val employeePhone: String = "",
    val requiredDocs: String = "",
    val submittedDocs: String = "",
    val notes: String = "",
    val sortOrder: Int = 0,
    val skipReason: String = "",
    /** وقت التنبيه المسجّل للخطوة (مللي ثانية)، صفر = مفيش تنبيه. */
    val remindAt: Long = 0
)

data class StepAction(
    val id: Long = 0,
    val stepId: Long = 0,
    val kind: String = ACTION_DONE,
    val title: String = "",
    val date: String = "",
    val notes: String = "",
    val done: Boolean = false
)

data class Expense(
    val id: Long = 0,
    val taskId: Long = 0,
    val stepId: Long? = null,
    val name: String = "",
    val category: String = CAT_OTHER,
    val amountPiastres: Long = 0,
    val date: String = "",
    val method: String = "",
    val payer: String = "",
    val paid: Boolean = true,
    val notes: String = ""
)

data class Money(
    val id: Long = 0,
    val taskId: Long = 0,
    val title: String = "",
    val amountPiastres: Long = 0,
    val date: String = "",
    val notes: String = ""
)

data class Attachment(
    val id: Long = 0,
    val stepId: Long = 0,
    val path: String = "",
    val name: String = "",
    val mime: String = "image/jpeg",
    val createdAt: Long = 0
)

/** شعبة أو إدارة في المصلحة (المستوى الأول للتصنيف). */
data class Department(
    val id: Long = 0,
    val name: String = "",
    val sortOrder: Int = 0
)

data class Template(
    val id: Long = 0,
    val category: String = "",
    val name: String = "",
    val entity: String = "",
    val notes: String = "",
    /** نوع تنفيذ القالب: أونلاين / ميداني / مختلط. */
    val mode: String = MODE_MIXED,
    /** الشعبة/الإدارة اللي المأمورية بتتعمل فيها (المستوى الأول للتصنيف). */
    val departmentId: Long = 0
)

data class TemplateStep(
    val id: Long = 0,
    val templateId: Long = 0,
    val title: String = "",
    val docs: String = "",
    val sortOrder: Int = 0
)

data class TaskListItem(
    val task: Task,
    val clientName: String,
    val companyName: String,
    val stepsTotal: Int,
    val stepsDone: Int,
    val totalPiastres: Long,
    val collectedPiastres: Long
)

const val STATUS_NEW = "جديد"
const val STATUS_ACTIVE = "قيد التنفيذ"
const val STATUS_PAUSED = "متوقف"
const val STATUS_WAITING = "بانتظار جهة حكومية"
const val STATUS_DONE = "مكتمل"
const val STATUS_CANCELED = "ملغي"

val TASK_STATUSES = listOf(STATUS_NEW, STATUS_ACTIVE, STATUS_PAUSED, STATUS_WAITING, STATUS_DONE, STATUS_CANCELED)
val PRIORITIES = listOf("عادية", "مهم", "مهم جدًا")
const val PRIO_NORMAL = "عادية"
const val PRIO_IMPORTANT = "مهم"
const val PRIO_URGENT = "مهم جدًا"

const val STEP_PENDING = "متبقية"
const val STEP_DONE = "منفذة"
const val STEP_SKIPPED = "متخطاة"

const val ACTION_DONE = "done"
const val ACTION_PENDING = "pending"

val EXPENSE_CATEGORIES = listOf(
    "انتقالات", "رسوم حكومية", "تصوير وطباعة", "أتعاب مندوب", "رسوم توثيق", "أخرى"
)
const val CAT_OTHER = "أخرى"

// نوع تنفيذ المأمورية: القالب لازم يعكس الواقع الحالي مش الإجراء الورقي القديم
const val MODE_ONLINE = "online"
const val MODE_FIELD = "field"
const val MODE_MIXED = "mixed"

fun modeLabel(mode: String): String = when (mode) {
    MODE_ONLINE -> "أونلاين"
    MODE_FIELD -> "ميداني"
    else -> "مختلط"
}
val PAY_METHODS = listOf("نقدي", "محفظة إلكترونية", "تحويل بنكي", "فيزا", "أخرى")
val CLIENT_TYPES = listOf("فرد", "شركة", "منشأة", "أخرى")
val COMPANY_FORMS = listOf("ذات مسؤولية محدودة", "شخص واحد", "مساهمة", "منشأة فردية", "تضامن", "أخرى")

/** المبالغ تتخزن بالقرش (Long) لتفادي أخطاء الفاصلة العائمة. */
fun money(piastres: Long): String =
    String.format(java.util.Locale.US, "%,.2f", piastres / 100.0) + " " + I18n.t("ج.م")

fun moneyPlain(piastres: Long): String =
    String.format(java.util.Locale.US, "%,.2f", piastres / 100.0)

/** يحوّل نص المستخدم إلى قروش. يقبل الفاصلة والأرقام العربية. */
fun parseMoney(text: String): Long {
    val map = mapOf('٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9', '٫' to '.', '،' to ',')
    var t = text.map { map[it] ?: it }.joinToString("").replace(",", "").trim()
    if (t.isEmpty()) return 0
    val d = t.toDoubleOrNull() ?: return 0
    return Math.round(d * 100)
}

/** تنبيه مجدول لمهمة — بيُقرأ عند إعادة الجدولة بعد ريستارت الجهاز. */
data class TaskReminder(val id: Long, val at: Long, val taskTitle: String, val clientName: String)

/** تنبيه مجدول لخطوة جوه مهمة. */
data class StepReminder(val id: Long, val at: Long, val stepTitle: String, val taskTitle: String)
