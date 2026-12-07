package com.maamouriyati.app.ui

import com.maamouriyati.app.data.I18n
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maamouriyati.app.data.*
import com.maamouriyati.app.notify.Reminders

@Composable
fun TasksScreen(vm: AppViewModel, bottomBar: @Composable () -> Unit = {}) {
    val repo = vm.repo
    var filter by remember { mutableStateOf("") }
    val all = remember(vm.tick) { repo.tasks(null) }
    val list = if (filter.isBlank()) all else all.filter { it.task.status == filter }
    Screen(
        title = I18n.t("المهام (${all.size})"),
        bottomBar = bottomBar,
        actions = { IconButton(onClick = { vm.go(Scr.Search) }) { Icon(Icons.Default.Search, contentDescription = I18n.t("بحث")) } },
        fab = {
            FloatingActionButton(onClick = { vm.go(Scr.TaskForm(0, 0, 0)) }) {
                Icon(Icons.Default.Add, contentDescription = I18n.t("مهمة جديد"))
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            ChipRow(listOf("") + TASK_STATUSES, filter, { filter = it })
            if (list.isEmpty()) {
                EmptyState(I18n.t("مفيش مهام. اضغط + لإنشاء مهمة"))
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(list) { item -> TaskCard(item) { vm.go(Scr.TaskDetail(item.task.id)) } }
                    item { Spacer(Modifier.height(70.dp)) }
                }
            }
        }
    }
}

@Composable
fun TaskCard(item: TaskListItem, onClick: () -> Unit) {
    val overdue = ReminderLogic.isOverdue(item.task.dueDate, item.task.dueTime, System.currentTimeMillis()) &&
        item.task.status != STATUS_DONE && item.task.status != STATUS_CANCELED
    Card(Modifier.fillMaxWidth().clickable { onClick() }, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.task.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                AssistChip(
                    onClick = onClick,
                    label = { Text(if (overdue) I18n.t("متأخر") else I18n.td(item.task.status), fontSize = 11.sp) }
                )
            }
            Text(item.clientName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Row {
                Text(I18n.t("خطوات ${item.stepsDone}/${item.stepsTotal}"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(I18n.t("مصروفات ") + money(item.totalPiastres), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                if (item.task.dueDate.isNotBlank()) {
                    Spacer(Modifier.width(12.dp))
                    val whenText = Today.pretty(item.task.dueDate) +
                        (if (item.task.dueTime.isNotBlank()) " - " + item.task.dueTime else "")
                    Text(whenText, fontSize = 12.sp, color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                Text(I18n.td(item.task.priority), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun TaskFormScreen(vm: AppViewModel, id: Long, preClientId: Long, templateId: Long) {
    val repo = vm.repo
    val existing = remember(id) { if (id > 0) repo.task(id) else null }
    val tpl = remember(templateId) { if (templateId > 0) repo.template(templateId) else null }
    val clients = remember(vm.tick) { repo.clients() }
    var clientId by remember { mutableStateOf(existing?.clientId ?: preClientId) }
    var title by remember { mutableStateOf(existing?.title ?: tpl?.name ?: "") }
    var companyId by remember { mutableStateOf(existing?.companyId ?: 0L) }
    var type by remember { mutableStateOf(existing?.type ?: tpl?.name ?: "") }
    var entity by remember { mutableStateOf(existing?.entity ?: tpl?.entity ?: "") }
    var startDate by remember { mutableStateOf(existing?.startDate ?: Today.value()) }
    var dueDate by remember { mutableStateOf(existing?.dueDate ?: "") }
    var dueTime by remember { mutableStateOf(existing?.dueTime ?: "") }
    var remind by remember { mutableStateOf(existing?.let { it.remindAt > 0 } ?: true) }
    var assignee by remember { mutableStateOf(existing?.assignee ?: "") }
    var status by remember { mutableStateOf(existing?.status ?: STATUS_NEW) }
    var priority by remember { mutableStateOf(existing?.priority ?: PRIO_NORMAL) }
    var description by remember { mutableStateOf(existing?.description ?: tpl?.notes ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var titleErr by remember { mutableStateOf(false) }
    var clientErr by remember { mutableStateOf(false) }
    val companies = remember(clientId) { if (clientId > 0) repo.companies(clientId) else emptyList() }
    val ctx = LocalContext.current

    Screen(title = if (id > 0) I18n.t("تعديل مهمة") else I18n.t("مهمة جديد"), onBack = { vm.back() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            if (clients.isEmpty()) {
                SectionCard(I18n.t("محتاج عميل الأول")) {
                    Text(I18n.t("المهمة لازم يكون لعميل. أضف عميل وبعدها ارجع."), fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { vm.go(Scr.ClientForm(0)) }) { Text(I18n.t("إضافة عميل")) }
                }
            } else {
                DropdownField(
                    I18n.t("العميل *"),
                    clients.map { it.name },
                    clients.firstOrNull { it.id == clientId }?.name ?: "",
                    { name ->
                        clients.firstOrNull { it.name == name }?.let { clientId = it.id; clientErr = false }
                    }
                )
                if (clientErr) Text(I18n.t("اختر العميل"), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                TField(I18n.t("اسم المهمة *"), title, { title = it; titleErr = false }, supporting = if (titleErr) I18n.t("اسم المهمة مطلوب") else null)
                Spacer(Modifier.height(8.dp))
                if (companies.isNotEmpty()) {
                    DropdownField(
                        I18n.t("الشركة (اختياري)"),
                        listOf("بدون شركة") + companies.map { it.name },
                        companies.firstOrNull { it.id == companyId }?.name ?: "بدون شركة",
                        { name -> companyId = companies.firstOrNull { it.name == name }?.id ?: 0L }
                    )
                    Spacer(Modifier.height(8.dp))
                }
                TField(I18n.t("نوع المأمورية"), type, { type = it })
                Spacer(Modifier.height(8.dp))
                TField(I18n.t("الجهة الحكومية"), entity, { entity = it })
                Spacer(Modifier.height(8.dp))
                DateField(I18n.t("تاريخ البداية"), startDate, { startDate = it })
                Spacer(Modifier.height(8.dp))
                DateField(I18n.t("الموعد النهائي"), dueDate, { dueDate = it })
                Spacer(Modifier.height(8.dp))
                TimeField(I18n.t("وقت الموعد"), dueTime, { dueTime = it })
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = remind, onCheckedChange = { remind = it })
                    Spacer(Modifier.width(8.dp))
                    Text(I18n.t("منبه على الموعد"), fontSize = 13.sp)
                }
                if (remind) {
                    Spacer(Modifier.height(4.dp))
                    ReminderPermissionNote(ctx)
                }
                Spacer(Modifier.height(8.dp))
                TField(I18n.t("المسؤول عن التنفيذ"), assignee, { assignee = it })
                Spacer(Modifier.height(8.dp))
                DropdownField(I18n.t("الحالة"), TASK_STATUSES, status, { status = it })
                Spacer(Modifier.height(8.dp))
                PriorityPicker(priority, { priority = it })
                Spacer(Modifier.height(8.dp))
                TField(I18n.t("وصف المهمة"), description, { description = it }, singleLine = false, minLines = 3)
                Spacer(Modifier.height(8.dp))
                TField(I18n.t("ملاحظات"), notes, { notes = it }, singleLine = false, minLines = 2)
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        if (title.isBlank()) { titleErr = true; return@Button }
                        if (clientId == 0L) { clientErr = true; return@Button }
                        if (id == 0L && templateId > 0) {
                            val newId = repo.createTaskFromTemplate(templateId, clientId, title.trim(), dueDate)
                            vm.bump()
                            if (newId > 0) vm.back() else vm.back()
                        } else {
                            val at = if (remind && dueDate.isNotBlank()) Today.epoch(dueDate, dueTime) else 0L
                            val newId = repo.saveTask(
                                Task(
                                    id = existing?.id ?: 0, clientId = clientId,
                                    companyId = if (companyId == 0L) null else companyId,
                                    title = title.trim(), type = type, entity = entity,
                                    startDate = startDate, dueDate = dueDate, dueTime = dueTime,
                                    assignee = assignee, status = status, priority = priority,
                                    description = description, notes = notes,
                                    createdAt = existing?.createdAt ?: 0, remindAt = at
                                )
                            )
                            if (at > System.currentTimeMillis()) {
                                val clientName = clients.firstOrNull { it.id == clientId }?.name ?: ""
                                Reminders.schedule(
                                    ctx, ReminderLogic.KIND_TASK, newId,
                                    ReminderLogic.taskTitleLine(),
                                    ReminderLogic.taskBody(title.trim(), clientName), at
                                )
                            } else {
                                Reminders.cancel(ctx, ReminderLogic.KIND_TASK, newId)
                            }
                            vm.bump()
                            if (id == 0L) { vm.back(); vm.go(Scr.TaskDetail(newId)) } else vm.back()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (id > 0) I18n.t("حفظ التعديلات") else I18n.t("إنشاء المهمة")) }
                if (templateId > 0 && id == 0L) {
                    Spacer(Modifier.height(6.dp))
                    Text(I18n.t("هيتم نسخ خطوات القالب (${repo.templateSteps(templateId).size} خطوة) جوه المهمة."), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun TaskDetailScreen(vm: AppViewModel, id: Long) {
    val repo = vm.repo
    val ctx = LocalContext.current
    val item = remember(vm.tick, id) { repo.taskItem(id) }
    val steps = remember(vm.tick, id) { repo.steps(id) }
    val expenses = remember(vm.tick, id) { repo.expensesOfTask(id) }
    val moneyRows = remember(vm.tick, id) { repo.collections(id) }
    var showExpense by remember { mutableStateOf(false) }
    var showMoney by remember { mutableStateOf(false) }
    var showTemplate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (item == null) {
        Screen(title = I18n.t("مهمة"), onBack = { vm.back() }) { pad -> EmptyState(I18n.t("المهمة مش موجود"), Modifier.padding(pad)) }
        return
    }
    val t = item.task
    Screen(
        title = t.title,
        onBack = { vm.back() },
        actions = {
            IconButton(onClick = { vm.go(Scr.TaskForm(t.id, t.clientId, 0)) }) { Icon(Icons.Default.Add, contentDescription = I18n.t("تعديل")) }
            IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف")) }
        },
        fab = {
            ExtendedFloatingActionButton(
                onClick = { vm.go(Scr.StepDetail(0, t.id)) },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(I18n.t("خطوة")) }
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            SectionCard(I18n.t("بيانات المهمة")) {
                InfoRow(I18n.t("العميل"), item.clientName)
                InfoRow(I18n.t("الشركة"), item.companyName)
                InfoRow(I18n.t("الجهة"), t.entity)
                InfoRow(I18n.t("النوع"), t.type)
                InfoRow(I18n.t("البداية"), if (t.startDate.isBlank()) "" else Today.pretty(t.startDate))
                InfoRow(I18n.t("الموعد النهائي"), if (t.dueDate.isBlank()) "" else Today.pretty(t.dueDate))
                InfoRow(I18n.t("المسؤول"), t.assignee)
                InfoRow(I18n.t("الأولوية"), I18n.td(t.priority))
                InfoRow(I18n.t("الوصف"), t.description)
                InfoRow(I18n.t("ملاحظات"), t.notes)
                Spacer(Modifier.height(8.dp))
                Text(I18n.t("الحالة"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                ChipRow(TASK_STATUSES, t.status) { repo.setTaskStatus(t.id, it); vm.bump() }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("التكاليف والأتعاب")) {
                InfoRow(I18n.t("إجمالي المصروفات"), money(repo.taskTotal(t.id)))
                InfoRow(I18n.t("مستحق غير مدفوع"), money(repo.taskUnpaid(t.id)), MaterialTheme.colorScheme.error)
                InfoRow(I18n.t("المحصل من العميل"), money(repo.taskCollected(t.id)))
                val net = repo.taskCollected(t.id) - repo.taskTotal(t.id)
                InfoRow(I18n.t("الصافي"), money(net), if (net < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showExpense = true }, modifier = Modifier.weight(1f)) { Text(I18n.t("+ تكلفة")) }
                    OutlinedButton(onClick = { showMoney = true }, modifier = Modifier.weight(1f)) { Text(I18n.t("+ مبلغ محصل")) }
                }
                if (expenses.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(I18n.t("المصروفات (${expenses.size})"), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    expenses.forEach { e ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name, fontSize = 13.sp)
                                Text(listOf(I18n.td(e.category), if (e.paid) I18n.t("مدفوع") else I18n.t("مستحق")).joinToString(" • "), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(money(e.amountPiastres), fontSize = 13.sp)
                            IconButton(onClick = { repo.deleteExpense(e.id); vm.bump() }) {
                                Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف"), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                if (moneyRows.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(I18n.t("المبالغ المحصلة"), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    moneyRows.forEach { m ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(m.title.ifBlank { I18n.t("مبلغ") }, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(money(m.amountPiastres), fontSize = 13.sp)
                            IconButton(onClick = { repo.deleteMoney(m.id); vm.bump() }) {
                                Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف"), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("الخطوات (${steps.size})")) {
                if (steps.isEmpty()) EmptyState(I18n.t("مفيش خطوات. اضغط + خطوة"))
                steps.forEachIndexed { index, s ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).clickable { vm.go(Scr.StepDetail(s.id)) }) {
                            Text("${index + 1}. ${s.title}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            val sub = listOf(
                                I18n.td(s.status),
                                if (s.date.isBlank()) "" else Today.pretty(s.date),
                                if (s.time.isBlank()) "" else s.time
                            ).filter { it.isNotBlank() }.joinToString(" • ")
                            Text(sub, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(money(repo.stepTotal(s.id)), fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            Row {
                                IconButton(onClick = { repo.moveStep(s.id, true); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = I18n.t("فوق"), modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { repo.moveStep(s.id, false); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = I18n.t("تحت"), modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { repo.deleteStep(s.id); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف"), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    Divider()
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { showTemplate = true }, modifier = Modifier.fillMaxWidth()) {
                Text(I18n.t("اعمل قالب من المهمة ده"))
            }
            Spacer(Modifier.height(80.dp))
        }
    }

    if (showExpense) {
        ExpenseDialog(Expense(taskId = t.id, date = Today.value(), stepId = null), null, { showExpense = false }) { e ->
            repo.saveExpense(e); vm.bump()
        }
    }
    if (showMoney) {
        MoneyDialog(I18n.t("تسجيل مبلغ محصل"), { showMoney = false }) { title, amount, date ->
            repo.saveMoney(Money(taskId = t.id, title = title, amountPiastres = amount, date = date)); vm.bump()
        }
    }
    if (showTemplate) {
        TextInputDialog(I18n.t("اسم القالب"), I18n.t("اسم القالب"), { showTemplate = false }) { name ->
            repo.saveTaskAsTemplate(t.id, name, t.type.ifBlank { "قوالب مخصصة" }); vm.bump()
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = I18n.t("حذف المهمة"),
            text = I18n.t("هيتحذف المهمة وكل خطواته ومصروفاته."),
            confirmLabel = I18n.t("حذف"),
            onConfirm = {
                Reminders.cancel(ctx, ReminderLogic.KIND_TASK, t.id)
                repo.deleteTask(t.id); vm.bump(); vm.back()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}
