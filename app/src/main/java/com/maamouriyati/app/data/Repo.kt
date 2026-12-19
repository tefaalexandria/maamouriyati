package com.maamouriyati.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import org.json.JSONArray
import org.json.JSONObject

data class DashStats(
    val totalTasks: Int,
    val activeTasks: Int,
    val doneTasks: Int,
    val overdueTasks: Int,
    val pendingSteps: Int,
    val todaySteps: Int,
    val totalExpensesPiastres: Long,
    val unpaidExpensesPiastres: Long,
    val totalCollectedPiastres: Long,
    val clients: Int,
    val companies: Int
)

data class SearchHit(val kind: String, val id: Long, val title: String, val sub: String)

class Repo(context: Context) {

    private val ctx: Context = context.applicationContext
    private val helper = Db(context)
    val db get() = helper.writableDatabase

    // ---------- cursor helpers ----------
    private fun Cursor.s(c: String): String {
        val i = getColumnIndex(c)
        return if (i < 0 || isNull(i)) "" else getString(i) ?: ""
    }

    private fun Cursor.l(c: String): Long {
        val i = getColumnIndex(c)
        return if (i < 0 || isNull(i)) 0L else getLong(i)
    }

    private fun Cursor.i(c: String): Int = l(c).toInt()
    private fun Cursor.b(c: String): Boolean = l(c) == 1L

    private fun Cursor.nl(c: String): Long? {
        val i = getColumnIndex(c)
        return if (i < 0 || isNull(i)) null else getLong(i)
    }

    private fun <T> q(sql: String, args: Array<String>?, map: (Cursor) -> T): List<T> {
        val out = ArrayList<T>()
        db.rawQuery(sql, args).use { c -> while (c.moveToNext()) out.add(map(c)) }
        return out
    }

    private fun scalarL(sql: String, args: Array<String>?): Long {
        db.rawQuery(sql, args).use { c ->
            return if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
        }
    }

    private fun scalarI(sql: String, args: Array<String>?): Int = scalarL(sql, args).toInt()

    // ---------- clients ----------
    private fun mapClient(c: Cursor) = Client(
        id = c.l("id"), name = c.s("name"), phone = c.s("phone"), nationalId = Secure.decrypt(c.s("national_id")),
        address = c.s("address"), email = c.s("email"), type = c.s("type"), mandate = c.s("mandate"), declaration = c.s("declaration"), taxNo = Secure.decrypt(c.s("tax_no")),
        activity = c.s("activity"), taxStatus = c.s("tax_status"), taxFileNo = c.s("tax_file_no"),
        sector = c.s("sector"), governorate = c.s("governorate"),
        notes = c.s("notes"), deletedAt = c.l("deleted_at")
    )

    fun clients(): List<Client> =
        q("SELECT * FROM clients WHERE deleted_at=0 ORDER BY name COLLATE NOCASE", null) { mapClient(it) }

    fun client(id: Long): Client? =
        q("SELECT * FROM clients WHERE id=?", arrayOf(id.toString())) { mapClient(it) }.firstOrNull()

    fun saveClient(c: Client): Long {
        val cv = ContentValues()
        cv.put("name", c.name)
        cv.put("phone", c.phone)
        cv.put("national_id", Secure.encrypt(c.nationalId))
        cv.put("address", c.address)
        cv.put("email", c.email)
        cv.put("type", c.type)
        cv.put("mandate", c.mandate)
        cv.put("declaration", c.declaration)
        cv.put("tax_no", Secure.encrypt(c.taxNo))
        cv.put("activity", c.activity)
        cv.put("tax_status", c.taxStatus)
        cv.put("tax_file_no", c.taxFileNo)
        cv.put("sector", c.sector)
        cv.put("governorate", c.governorate)
        cv.put("notes", c.notes)
        cv.put("created_at", System.currentTimeMillis())
        cv.put("deleted_at", c.deletedAt)
        return if (c.id == 0L) db.insert("clients", null, cv) else {
            db.update("clients", cv, "id=?", arrayOf(c.id.toString())); c.id
        }
    }

    /** حذف ناعم للعميل — المهام والبيانات المرتبطة تبقى في القاعدة. */
    fun softDeleteClient(id: Long) {
        db.update("clients", ContentValues().apply { put("deleted_at", System.currentTimeMillis()) }, "id=?", arrayOf(id.toString()))
    }

    fun clientTotal(clientId: Long): Long = scalarL(
        "SELECT IFNULL(SUM(e.amount_piastres),0) FROM expenses e JOIN tasks t ON t.id=e.task_id WHERE t.client_id=?",
        arrayOf(clientId.toString())
    )

    fun clientCollected(clientId: Long): Long = scalarL(
        "SELECT IFNULL(SUM(m.amount_piastres),0) FROM collections m JOIN tasks t ON t.id=m.task_id WHERE t.client_id=?",
        arrayOf(clientId.toString())
    )

    // ---------- companies ----------
    private fun mapCompany(c: Cursor) = Company(
        id = c.l("id"), clientId = c.l("client_id"), name = c.s("name"), legalForm = c.s("legal_form"),
        activity = c.s("activity"), crn = c.s("crn"), taxNo = Secure.decrypt(c.s("tax_no")), address = c.s("address"),
        foundedAt = c.s("founded_at"), contact = c.s("contact"), notes = c.s("notes")
    )

    fun companies(clientId: Long): List<Company> =
        q("SELECT * FROM companies WHERE client_id=? ORDER BY name", arrayOf(clientId.toString())) { mapCompany(it) }

    fun company(id: Long): Company? =
        q("SELECT * FROM companies WHERE id=?", arrayOf(id.toString())) { mapCompany(it) }.firstOrNull()

    fun allCompanies(): List<Company> = q("SELECT * FROM companies ORDER BY name", null) { mapCompany(it) }

    fun saveCompany(c: Company): Long {
        val cv = ContentValues()
        cv.put("client_id", c.clientId)
        cv.put("name", c.name)
        cv.put("legal_form", c.legalForm)
        cv.put("activity", c.activity)
        cv.put("crn", c.crn)
        cv.put("tax_no", Secure.encrypt(c.taxNo))
        cv.put("address", c.address)
        cv.put("founded_at", c.foundedAt)
        cv.put("contact", c.contact)
        cv.put("notes", c.notes)
        return if (c.id == 0L) db.insert("companies", null, cv) else {
            db.update("companies", cv, "id=?", arrayOf(c.id.toString())); c.id
        }
    }

    fun deleteCompany(id: Long) {
        db.delete("companies", "id=?", arrayOf(id.toString()))
    }

    fun companyTotal(companyId: Long): Long = scalarL(
        "SELECT IFNULL(SUM(e.amount_piastres),0) FROM expenses e JOIN tasks t ON t.id=e.task_id WHERE t.company_id=?",
        arrayOf(companyId.toString())
    )

    // ---------- tasks ----------
    private fun mapTask(c: Cursor) = Task(
        id = c.l("id"), clientId = c.l("client_id"), companyId = c.nl("company_id"), title = c.s("title"),
        type = c.s("type"), entity = c.s("entity"), startDate = c.s("start_date"), dueDate = c.s("due_date"),
        dueTime = c.s("due_time"),
        assignee = c.s("assignee"), status = c.s("status"), priority = c.s("priority"),
        description = c.s("description"), notes = c.s("notes"), createdAt = c.l("created_at"),
        remindAt = c.l("remind_at")
    )

    private val TASK_SELECT = """
        SELECT t.*, IFNULL(c.name,'') AS client_name, IFNULL(co.name,'') AS company_name,
          (SELECT COUNT(*) FROM steps s WHERE s.task_id=t.id) AS steps_total,
          (SELECT COUNT(*) FROM steps s WHERE s.task_id=t.id AND s.status='منفذة') AS steps_done,
          (SELECT IFNULL(SUM(e.amount_piastres),0) FROM expenses e WHERE e.task_id=t.id) AS total_exp,
          (SELECT IFNULL(SUM(m.amount_piastres),0) FROM collections m WHERE m.task_id=t.id) AS collected
        FROM tasks t
        LEFT JOIN clients c ON c.id=t.client_id
        LEFT JOIN companies co ON co.id=t.company_id
    """

    private fun mapItem(c: Cursor) = TaskListItem(
        task = mapTask(c),
        clientName = c.s("client_name"),
        companyName = c.s("company_name"),
        stepsTotal = c.i("steps_total"),
        stepsDone = c.i("steps_done"),
        totalPiastres = c.l("total_exp"),
        collectedPiastres = c.l("collected")
    )

    fun tasks(statusFilter: String? = null, clientId: Long? = null): List<TaskListItem> {
        val sb = StringBuilder(TASK_SELECT)
        val args = ArrayList<String>()
        val where = ArrayList<String>()
        if (!statusFilter.isNullOrEmpty()) {
            where.add("t.status=?")
            args.add(statusFilter)
        }
        if (clientId != null) {
            where.add("t.client_id=?")
            args.add(clientId.toString())
        }
        if (where.isNotEmpty()) sb.append(" WHERE ").append(where.joinToString(" AND "))
        sb.append(" ORDER BY t.id DESC")
        return q(sb.toString(), args.toTypedArray()) { mapItem(it) }
    }

    fun task(id: Long): Task? =
        q("SELECT * FROM tasks WHERE id=?", arrayOf(id.toString())) { mapTask(it) }.firstOrNull()

    fun taskItem(id: Long): TaskListItem? =
        q("$TASK_SELECT WHERE t.id=?", arrayOf(id.toString())) { mapItem(it) }.firstOrNull()

    fun saveTask(t: Task): Long {
        val cv = ContentValues()
        cv.put("client_id", t.clientId)
        if (t.companyId == null) cv.putNull("company_id") else cv.put("company_id", t.companyId)
        cv.put("title", t.title)
        cv.put("type", t.type)
        cv.put("entity", t.entity)
        cv.put("start_date", t.startDate)
        cv.put("due_date", t.dueDate)
        cv.put("due_time", t.dueTime)
        cv.put("remind_at", t.remindAt)
        cv.put("assignee", t.assignee)
        cv.put("status", t.status)
        cv.put("priority", t.priority)
        cv.put("description", t.description)
        cv.put("notes", t.notes)
        cv.put("created_at", if (t.createdAt == 0L) System.currentTimeMillis() else t.createdAt)
        return if (t.id == 0L) db.insert("tasks", null, cv) else {
            db.update("tasks", cv, "id=?", arrayOf(t.id.toString())); t.id
        }
    }

    fun setTaskStatus(id: Long, status: String) {
        db.update("tasks", ContentValues().apply { put("status", status) }, "id=?", arrayOf(id.toString()))
    }

    fun deleteTask(id: Long) {
        db.delete("tasks", "id=?", arrayOf(id.toString()))
    }

    // ---------- steps ----------
    private fun mapStep(c: Cursor) = Step(
        id = c.l("id"), taskId = c.l("task_id"), title = c.s("title"), description = c.s("description"),
        date = c.s("date"), time = c.s("time"), status = c.s("status"), placeName = c.s("place_name"),
        lat = c.s("lat"), lng = c.s("lng"), mapsUrl = c.s("maps_url"), employeeName = c.s("employee_name"),
        employeePhone = c.s("employee_phone"), requiredDocs = c.s("required_docs"),
        submittedDocs = c.s("submitted_docs"), notes = c.s("notes"), sortOrder = c.i("sort_order"),
        skipReason = c.s("skip_reason"), remindAt = c.l("remind_at")
    )

    fun steps(taskId: Long): List<Step> =
        q("SELECT * FROM steps WHERE task_id=? ORDER BY sort_order, id", arrayOf(taskId.toString())) { mapStep(it) }

    fun step(id: Long): Step? =
        q("SELECT * FROM steps WHERE id=?", arrayOf(id.toString())) { mapStep(it) }.firstOrNull()

    fun saveStep(s: Step): Long {
        val cv = ContentValues()
        cv.put("task_id", s.taskId)
        cv.put("title", s.title)
        cv.put("description", s.description)
        cv.put("date", s.date)
        cv.put("time", s.time)
        cv.put("status", s.status)
        cv.put("place_name", s.placeName)
        cv.put("lat", s.lat)
        cv.put("lng", s.lng)
        cv.put("maps_url", s.mapsUrl)
        cv.put("employee_name", s.employeeName)
        cv.put("employee_phone", s.employeePhone)
        cv.put("required_docs", s.requiredDocs)
        cv.put("submitted_docs", s.submittedDocs)
        cv.put("notes", s.notes)
        cv.put("skip_reason", s.skipReason)
        return if (s.id == 0L) {
            val order = scalarI("SELECT IFNULL(MAX(sort_order),0)+1 FROM steps WHERE task_id=?", arrayOf(s.taskId.toString()))
            cv.put("sort_order", order)
            db.insert("steps", null, cv)
        } else {
            db.update("steps", cv, "id=?", arrayOf(s.id.toString())); s.id
        }
    }

    fun deleteStep(id: Long) {
        db.delete("steps", "id=?", arrayOf(id.toString()))
    }

    fun setStepStatus(id: Long, status: String, reason: String = "") {
        db.update("steps", ContentValues().apply {
            put("status", status)
            put("skip_reason", reason)
        }, "id=?", arrayOf(id.toString()))
    }

    fun moveStep(id: Long, up: Boolean) {
        val cur = step(id) ?: return
        val all = steps(cur.taskId)
        val idx = all.indexOfFirst { it.id == id }
        if (idx < 0) return
        val target = if (up) idx - 1 else idx + 1
        if (target < 0 || target >= all.size) return
        val a = all[idx]
        val b = all[target]
        db.update("steps", ContentValues().apply { put("sort_order", b.sortOrder) }, "id=?", arrayOf(a.id.toString()))
        db.update("steps", ContentValues().apply { put("sort_order", a.sortOrder) }, "id=?", arrayOf(b.id.toString()))
        if (a.sortOrder == b.sortOrder) {
            all.forEachIndexed { i, s ->
                db.update("steps", ContentValues().apply { put("sort_order", i) }, "id=?", arrayOf(s.id.toString()))
            }
        }
    }

    fun copyStep(id: Long): Long {
        val s = step(id) ?: return 0
        return saveStep(s.copy(id = 0, title = s.title + " (نسخة)", status = STEP_PENDING, skipReason = ""))
    }

    fun setRemindAt(stepId: Long, millis: Long) {
        db.update("steps", ContentValues().apply { put("remind_at", millis) }, "id=?", arrayOf(stepId.toString()))
    }

    fun reminderRows(): List<Pair<Long, Long>> =
        q("SELECT id, remind_at FROM steps WHERE remind_at>0 AND status=?", arrayOf(STEP_PENDING)) { it.l("id") to it.l("remind_at") }

    fun setTaskRemindAt(taskId: Long, millis: Long) {
        db.update("tasks", ContentValues().apply { put("remind_at", millis) }, "id=?", arrayOf(taskId.toString()))
    }

    /** كل التنبيهات المستقبلية للمهام اللي لسه مخلّصة — لإعادة الجدولة بعد ريستارت الجهاز. */
    fun taskReminders(): List<TaskReminder> =
        q(
            "SELECT t.id, t.remind_at, t.title, IFNULL(c.name,'') AS client_name FROM tasks t " +
                "LEFT JOIN clients c ON c.id=t.client_id WHERE t.remind_at>0 AND IFNULL(t.status,'') NOT IN (?,?)",
            arrayOf(STATUS_DONE, STATUS_CANCELED)
        ) { TaskReminder(it.l("id"), it.l("remind_at"), it.s("title"), it.s("client_name")) }

    /** كل تنبيهات الخطوات اللي لسه متبقية، مع اسم المهمة بتاعتها. */
    fun stepReminders(): List<StepReminder> =
        q(
            "SELECT s.id, s.remind_at, s.title, IFNULL(t.title,'') AS task_title FROM steps s " +
                "LEFT JOIN tasks t ON t.id=s.task_id WHERE s.remind_at>0 AND IFNULL(s.status,'')=?",
            arrayOf(STEP_PENDING)
        ) { StepReminder(it.l("id"), it.l("remind_at"), it.s("title"), it.s("task_title")) }

    // ---------- step actions ----------
    private fun mapAction(c: Cursor) = StepAction(
        id = c.l("id"), stepId = c.l("step_id"), kind = c.s("kind"), title = c.s("title"),
        date = c.s("date"), notes = c.s("notes"), done = c.b("done")
    )

    /** كل الخطوات في كل المهام — للتصدير. */
    fun allSteps(): List<Step> =
        q("SELECT * FROM steps ORDER BY task_id, sort_order, id", null) { mapStep(it) }

    /** كل إجراءات الخطوات — للتصدير. */
    fun allActions(): List<StepAction> =
        q("SELECT * FROM step_actions ORDER BY step_id, id", null) { mapAction(it) }

    fun actions(stepId: Long, kind: String): List<StepAction> =
        q("SELECT * FROM step_actions WHERE step_id=? AND kind=? ORDER BY id", arrayOf(stepId.toString(), kind)) { mapAction(it) }

    fun addAction(stepId: Long, kind: String, title: String, date: String, notes: String): Long {
        val cv = ContentValues()
        cv.put("step_id", stepId)
        cv.put("kind", kind)
        cv.put("title", title)
        cv.put("date", date)
        cv.put("notes", notes)
        cv.put("done", if (kind == ACTION_DONE) 1 else 0)
        return db.insert("step_actions", null, cv)
    }

    fun toggleAction(id: Long, done: Boolean) {
        db.update("step_actions", ContentValues().apply { put("done", if (done) 1 else 0) }, "id=?", arrayOf(id.toString()))
    }

    fun deleteAction(id: Long) {
        db.delete("step_actions", "id=?", arrayOf(id.toString()))
    }

    // ---------- expenses ----------
    private fun mapExpense(c: Cursor) = Expense(
        id = c.l("id"), taskId = c.l("task_id"), stepId = c.nl("step_id"), name = c.s("name"),
        category = c.s("category"), amountPiastres = c.l("amount_piastres"), date = c.s("date"),
        method = c.s("method"), payer = c.s("payer"), paid = c.b("paid"), notes = c.s("notes")
    )

    fun expensesOfTask(taskId: Long): List<Expense> =
        q("SELECT * FROM expenses WHERE task_id=? ORDER BY id DESC", arrayOf(taskId.toString())) { mapExpense(it) }

    fun expensesOfStep(stepId: Long): List<Expense> =
        q("SELECT * FROM expenses WHERE step_id=? ORDER BY id DESC", arrayOf(stepId.toString())) { mapExpense(it) }

    fun allExpenses(): List<Expense> = q("SELECT * FROM expenses ORDER BY id DESC", null) { mapExpense(it) }

    fun saveExpense(e: Expense): Long {
        val cv = ContentValues()
        cv.put("task_id", e.taskId)
        if (e.stepId == null) cv.putNull("step_id") else cv.put("step_id", e.stepId)
        cv.put("name", e.name)
        cv.put("category", e.category)
        cv.put("amount_piastres", e.amountPiastres)
        cv.put("date", e.date)
        cv.put("method", e.method)
        cv.put("payer", e.payer)
        cv.put("paid", if (e.paid) 1 else 0)
        cv.put("notes", e.notes)
        return if (e.id == 0L) db.insert("expenses", null, cv) else {
            db.update("expenses", cv, "id=?", arrayOf(e.id.toString())); e.id
        }
    }

    fun deleteExpense(id: Long) {
        db.delete("expenses", "id=?", arrayOf(id.toString()))
    }

    fun taskTotal(taskId: Long): Long =
        scalarL("SELECT IFNULL(SUM(amount_piastres),0) FROM expenses WHERE task_id=?", arrayOf(taskId.toString()))

    fun stepTotal(stepId: Long): Long =
        scalarL("SELECT IFNULL(SUM(amount_piastres),0) FROM expenses WHERE step_id=?", arrayOf(stepId.toString()))

    fun taskUnpaid(taskId: Long): Long =
        scalarL("SELECT IFNULL(SUM(amount_piastres),0) FROM expenses WHERE task_id=? AND paid=0", arrayOf(taskId.toString()))

    // ---------- collections ----------
    private fun mapMoney(c: Cursor) = Money(
        id = c.l("id"), taskId = c.l("task_id"), title = c.s("title"),
        amountPiastres = c.l("amount_piastres"), date = c.s("date"), notes = c.s("notes")
    )

    fun collections(taskId: Long): List<Money> =
        q("SELECT * FROM collections WHERE task_id=? ORDER BY id DESC", arrayOf(taskId.toString())) { mapMoney(it) }

    fun saveMoney(m: Money): Long {
        val cv = ContentValues()
        cv.put("task_id", m.taskId)
        cv.put("title", m.title)
        cv.put("amount_piastres", m.amountPiastres)
        cv.put("date", m.date)
        cv.put("notes", m.notes)
        return if (m.id == 0L) db.insert("collections", null, cv) else {
            db.update("collections", cv, "id=?", arrayOf(m.id.toString())); m.id
        }
    }

    fun deleteMoney(id: Long) {
        db.delete("collections", "id=?", arrayOf(id.toString()))
    }

    fun taskCollected(taskId: Long): Long =
        scalarL("SELECT IFNULL(SUM(amount_piastres),0) FROM collections WHERE task_id=?", arrayOf(taskId.toString()))

    // ---------- attachments ----------
    private fun mapAttachment(c: Cursor) = Attachment(
        id = c.l("id"), stepId = c.l("step_id"), path = c.s("path"), name = c.s("name"),
        mime = c.s("mime"), createdAt = c.l("created_at")
    )

    fun attachments(stepId: Long): List<Attachment> =
        q("SELECT * FROM attachments WHERE step_id=? ORDER BY id", arrayOf(stepId.toString())) { mapAttachment(it) }

    fun addAttachment(stepId: Long, path: String, name: String, mime: String): Long {
        val cv = ContentValues()
        cv.put("step_id", stepId)
        cv.put("path", path)
        cv.put("name", name)
        cv.put("mime", mime)
        cv.put("created_at", System.currentTimeMillis())
        return db.insert("attachments", null, cv)
    }

    /** بعد استرجاع نسخة على جهاز تاني: يعيد كتابة مسارات المرفقات لمكان التطبيق الحالي. */
    fun normalizeAttachmentPaths(dir: String) {
        val rows = q("SELECT id, path FROM attachments", null) { it.l("id") to it.s("path") }
        rows.forEach { (id, p) ->
            val name = p.substringAfterLast('/')
            if (name.isNotBlank()) {
                db.update(
                    "attachments",
                    ContentValues().apply { put("path", dir + "/" + name) },
                    "id=?", arrayOf(id.toString())
                )
            }
        }
    }

    fun deleteAttachment(id: Long) {
        db.delete("attachments", "id=?", arrayOf(id.toString()))
    }

    // ---------- templates ----------
    private fun mapTemplate(c: Cursor) = Template(
        id = c.l("id"), category = c.s("category"), name = c.s("name"), entity = c.s("entity"), notes = c.s("notes"),
        mode = c.s("mode").ifBlank { MODE_MIXED },
        departmentId = c.nl("department_id") ?: 0L
    )

    fun departments(): List<Department> =
        q("SELECT * FROM departments ORDER BY sort_order, name", null) {
            Department(it.l("id"), it.s("name"), it.i("sort_order"))
        }

    fun templatesByDepartment(): List<Pair<Department, List<Template>>> {
        val all = templates()
        val byId = all.groupBy { it.departmentId }
        val out = ArrayList<Pair<Department, List<Template>>>()
        for (d in departments()) {
            val list = byId[d.id] ?: continue
            if (list.isNotEmpty()) out.add(d to list)
        }
        // أي قالب من غير شعبة (قوالب قديمة أو أنشأها المستخدم) بيظهر في الآخر
        val orphans = byId[0L].orEmpty()
        if (orphans.isNotEmpty()) out.add(Department(0, "من غير شعبة", 9999) to orphans)
        return out
    }

    fun templates(): List<Template> =
        q("SELECT * FROM templates WHERE deleted=0 ORDER BY category, id", null) { mapTemplate(it) }

    fun template(id: Long): Template? =
        q("SELECT * FROM templates WHERE id=? AND deleted=0", arrayOf(id.toString())) { mapTemplate(it) }.firstOrNull()

    /** أي تعديل في قالب مدمج بيعلّمه كـ"اتلمس" عشان الترقيات تسيبه. */
    private fun markTemplateEdited(templateId: Long) {
        db.update("templates", ContentValues().apply { put("edited", 1) }, "id=? AND builtin=1", arrayOf(templateId.toString()))
    }

    fun templateSteps(templateId: Long): List<TemplateStep> = q(
        "SELECT * FROM template_steps WHERE template_id=? ORDER BY sort_order, id",
        arrayOf(templateId.toString())
    ) { c -> TemplateStep(c.l("id"), c.l("template_id"), c.s("title"), c.s("docs"), c.i("sort_order")) }

    fun saveTemplate(t: Template): Long {
        val cv = ContentValues()
        cv.put("category", t.category)
        cv.put("name", t.name)
        cv.put("entity", t.entity)
        cv.put("notes", t.notes)
        cv.put("mode", t.mode)
        if (t.departmentId > 0) cv.put("department_id", t.departmentId)
        return if (t.id == 0L) db.insert("templates", null, cv) else {
            // تعديل قالب مدمج بيسجّل إنه اتلمس، فمش هيتكتب فوقه في أي ترقية جاية
            db.update("templates", cv, "id=?", arrayOf(t.id.toString()))
            db.update("templates", ContentValues().apply { put("edited", 1) }, "id=? AND builtin=1", arrayOf(t.id.toString()))
            t.id
        }
    }

    fun deleteTemplate(id: Long) {
        // حذف ناعم: القالب المدمج المحذوف ميرجعش تاني مع أي تحديث للـseed
        db.update("templates", ContentValues().apply { put("deleted", 1) }, "id=?", arrayOf(id.toString()))
    }

    fun addTemplateStep(templateId: Long, title: String, docs: String) {
        markTemplateEdited(templateId)
        val order = scalarI("SELECT IFNULL(MAX(sort_order),0)+1 FROM template_steps WHERE template_id=?", arrayOf(templateId.toString()))
        db.insert("template_steps", null, ContentValues().apply {
            put("template_id", templateId)
            put("title", title)
            put("docs", docs)
            put("sort_order", order)
        })
    }

    /** تعديل نص خطوة في قالب. */
    fun updateTemplateStep(id: Long, title: String, docs: String) {
        val templateId = q("SELECT template_id FROM template_steps WHERE id=?", arrayOf(id.toString())) { it.l("template_id") }
            .firstOrNull() ?: return
        markTemplateEdited(templateId)
        db.update("template_steps", ContentValues().apply {
            put("title", title)
            put("docs", docs)
        }, "id=?", arrayOf(id.toString()))
    }

    /** ترتيب خطوة لفوق أو تحت جوه القالب. */
    fun moveTemplateStep(id: Long, up: Boolean) {
        val templateId = q("SELECT template_id FROM template_steps WHERE id=?", arrayOf(id.toString())) { it.l("template_id") }
            .firstOrNull() ?: return
        markTemplateEdited(templateId)
        val all = templateSteps(templateId)
        val idx = all.indexOfFirst { it.id == id }
        if (idx < 0) return
        val target = if (up) idx - 1 else idx + 1
        if (target < 0 || target >= all.size) return
        // إعادة ترقيم كاملة بتضمن ترتيب صحيح حتى لو الأرقام القديمة متكررة
        val reordered = all.toMutableList()
        val moved = reordered.removeAt(idx)
        reordered.add(target, moved)
        reordered.forEachIndexed { i, s ->
            db.update("template_steps", ContentValues().apply { put("sort_order", i) }, "id=?", arrayOf(s.id.toString()))
        }
    }

    /** بتضيف شعبة لو مش موجودة وترجّع الـid. */
    fun ensureDepartment(name: String): Long {
        val clean = name.trim()
        if (clean.isBlank()) return 0L
        q("SELECT id FROM departments WHERE name=?", arrayOf(clean)) { it.l("id") }.firstOrNull()?.let { return it }
        val order = scalarI("SELECT IFNULL(MAX(sort_order),0)+1 FROM departments", null)
        return db.insert("departments", null, ContentValues().apply {
            put("name", clean)
            put("sort_order", order)
        })
    }

    fun deleteTemplateStep(id: Long) {
        q("SELECT template_id FROM template_steps WHERE id=?", arrayOf(id.toString())) { it.l("template_id") }
            .firstOrNull()?.let { markTemplateEdited(it) }
        db.delete("template_steps", "id=?", arrayOf(id.toString()))
    }

    /** نسخة snapshot: خطوات القالب تتنسخ جوه خطوات المهمة، فتعديل القالب لا يغيّر مهام شغالة. */
    fun createTaskFromTemplate(templateId: Long, clientId: Long, title: String, dueDate: String): Long {
        val tpl = template(templateId) ?: return 0
        db.beginTransaction()
        try {
            val taskId = saveTask(
                Task(
                    clientId = clientId,
                    title = title.ifBlank { tpl.name },
                    type = tpl.name,
                    entity = tpl.entity,
                    startDate = Today.value(),
                    dueDate = dueDate,
                    status = STATUS_ACTIVE,
                    description = tpl.notes
                )
            )
            templateSteps(templateId).forEach { ts ->
                saveStep(Step(taskId = taskId, title = ts.title, requiredDocs = ts.docs, status = STEP_PENDING))
            }
            db.setTransactionSuccessful()
            return taskId
        } finally {
            db.endTransaction()
        }
    }

    /** يعمل قالب جديد من مهمة موجود (نسخة من خطواته الحالية). */
    fun saveTaskAsTemplate(taskId: Long, name: String, category: String): Long {
        val t = task(taskId) ?: return 0
        db.beginTransaction()
        try {
            val tplId = saveTemplate(Template(category = category, name = name.ifBlank { t.title }, entity = t.entity, notes = t.description))
            steps(taskId).forEach { s ->
                addTemplateStep(tplId, s.title, s.requiredDocs)
            }
            db.setTransactionSuccessful()
            return tplId
        } finally {
            db.endTransaction()
        }
    }

    // ---------- dashboard ----------
    fun stats(today: String): DashStats = DashStats(
        totalTasks = scalarI("SELECT COUNT(*) FROM tasks", null),
        activeTasks = scalarI("SELECT COUNT(*) FROM tasks WHERE status='قيد التنفيذ'", null),
        doneTasks = scalarI("SELECT COUNT(*) FROM tasks WHERE status='مكتمل'", null),
        overdueTasks = scalarI(
            "SELECT COUNT(*) FROM tasks WHERE status NOT IN ('مكتمل','ملغي') AND due_date<>'' AND due_date<?",
            arrayOf(today)
        ),
        pendingSteps = scalarI("SELECT COUNT(*) FROM steps WHERE status='متبقية'", null),
        todaySteps = scalarI("SELECT COUNT(*) FROM steps WHERE date=? AND status<>'منفذة'", arrayOf(today)),
        totalExpensesPiastres = scalarL("SELECT IFNULL(SUM(amount_piastres),0) FROM expenses", null),
        unpaidExpensesPiastres = scalarL("SELECT IFNULL(SUM(amount_piastres),0) FROM expenses WHERE paid=0", null),
        totalCollectedPiastres = scalarL("SELECT IFNULL(SUM(amount_piastres),0) FROM collections", null),
        clients = scalarI("SELECT COUNT(*) FROM clients WHERE deleted_at=0", null),
        companies = scalarI("SELECT COUNT(*) FROM companies", null)
    )

    fun stepsOnDate(date: String): List<Pair<Step, String>> = q(
        """SELECT s.*, IFNULL(t.title,'') AS task_title FROM steps s
           LEFT JOIN tasks t ON t.id=s.task_id WHERE s.date=? ORDER BY s.time""",
        arrayOf(date)
    ) { c -> mapStep(c) to c.s("task_title") }

    fun upcomingSteps(fromDate: String, limit: Int): List<Pair<Step, String>> = q(
        """SELECT s.*, IFNULL(t.title,'') AS task_title FROM steps s
           LEFT JOIN tasks t ON t.id=s.task_id
           WHERE s.date>? AND s.status='متبقية' ORDER BY s.date, s.time LIMIT ?""",
        arrayOf(fromDate, limit.toString())
    ) { c -> mapStep(c) to c.s("task_title") }

    fun search(text: String): List<SearchHit> {
        val t = "%$text%"
        val hits = ArrayList<SearchHit>()
        // الرقم القومي والرقم الضريبي متشفرين في القاعدة، فالبحث فيهم بيتم على القيم
        // المفكوكة هنا في Kotlin. عدد العملاء صغير فالتكلفة مش محسوسة.
        val needle = text.trim()
        if (needle.isNotEmpty()) {
            clients().filter { c ->
                c.name.contains(needle, true) || c.phone.contains(needle) ||
                    c.nationalId.contains(needle) || c.taxNo.contains(needle)
            }.take(20).forEach { hits.add(SearchHit("عميل", it.id, it.name, it.phone)) }
            allCompanies().filter { co ->
                co.name.contains(needle, true) || co.crn.contains(needle) || co.taxNo.contains(needle)
            }.take(20).forEach { hits.add(SearchHit("شركة", it.id, it.name, it.crn)) }
        }
        q("SELECT * FROM tasks WHERE title LIKE ? OR entity LIKE ? OR type LIKE ? LIMIT 20", arrayOf(t, t, t)) {
            hits.add(SearchHit("مهمة", it.l("id"), it.s("title"), it.s("entity")))
        }
        return hits
    }

    // ---------- backup / restore (JSON) ----------
    fun exportJson(): String {
        val root = JSONObject()
        root.put("app", "maamouriyati")
        root.put("schema", Db.DB_VERSION)
        root.put("exported_at", System.currentTimeMillis())
        for (table in BACKUP_ORDER) {
            val arr = JSONArray()
            db.rawQuery("SELECT * FROM $table", null).use { c ->
                while (c.moveToNext()) {
                    val o = JSONObject()
                    for (i in 0 until c.columnCount) {
                        val name = c.getColumnName(i)
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> o.put(name, JSONObject.NULL)
                            Cursor.FIELD_TYPE_INTEGER -> o.put(name, c.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT -> o.put(name, c.getDouble(i))
                            else -> o.put(name, c.getString(i) ?: "")
                        }
                    }
                    arr.put(o)
                }
            }
            root.put(table, arr)
        }
        return root.toString()
    }

    /** استيراد يستبدل البيانات الحالية بالكامل داخل معاملة واحدة. */
    fun importJson(json: String): Boolean {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            return false
        }
        if (root.optString("app") != "maamouriyati") return false
        db.beginTransaction()
        try {
            for (table in BACKUP_ORDER.reversed()) db.delete(table, null, null)
            for (table in BACKUP_ORDER) {
                val arr = root.optJSONArray(table) ?: continue
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val cv = ContentValues()
                    val it = o.keys()
                    while (it.hasNext()) {
                        val k = it.next()
                        val v = o.get(k)
                        when (v) {
                            is Int -> cv.put(k, v)
                            is Long -> cv.put(k, v)
                            is Double -> cv.put(k, v)
                            is Boolean -> cv.put(k, if (v) 1 else 0)
                            JSONObject.NULL -> cv.putNull(k)
                            else -> cv.put(k, v.toString())
                        }
                    }
                    db.insert(table, null, cv)
                }
            }
            db.setTransactionSuccessful()
            return true
        } catch (e: Exception) {
            return false
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        val BACKUP_ORDER = listOf(
            "clients", "companies", "tasks", "steps", "step_actions", "expenses",
            "collections", "templates", "template_steps", "attachments"
        )
    }
}

object Today {
    private val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)

    fun value(): String = fmt.format(java.util.Date())
    fun format(d: java.util.Date): String = fmt.format(d)
    fun parse(s: String): java.util.Date? = try {
        fmt.parse(s)
    } catch (e: Exception) {
        null
    }

    fun pretty(s: String): String {
        val d = parse(s) ?: return s
        val loc = if (I18n.en) java.util.Locale.US else java.util.Locale("ar", "EG")
        return java.text.SimpleDateFormat("d MMM yyyy", loc).format(d)
    }

    fun epoch(date: String, time: String): Long {
        val d = parse(date) ?: return 0L
        val cal = java.util.Calendar.getInstance()
        cal.time = d
        if (time.isNotBlank()) {
            val parts = time.split(":")
            cal.set(java.util.Calendar.HOUR_OF_DAY, parts.getOrNull(0)?.toIntOrNull() ?: 9)
            cal.set(java.util.Calendar.MINUTE, parts.getOrNull(1)?.toIntOrNull() ?: 0)
        } else {
            cal.set(java.util.Calendar.HOUR_OF_DAY, 9)
            cal.set(java.util.Calendar.MINUTE, 0)
        }
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
