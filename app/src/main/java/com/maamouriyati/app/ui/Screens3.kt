package com.maamouriyati.app.ui

import com.maamouriyati.app.data.I18n
import com.maamouriyati.app.data.Updater
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maamouriyati.app.data.*
import com.maamouriyati.app.notify.Reminders
import com.maamouriyati.app.util.Backup
import com.maamouriyati.app.util.Files
import com.maamouriyati.app.util.Xlsx

@Composable
fun StepDetailScreen(vm: AppViewModel, stepId: Long, taskIdArg: Long) {
    val repo = vm.repo
    val ctx = LocalContext.current
    val existing = remember(stepId) { if (stepId > 0) repo.step(stepId) else null }
    val taskId = existing?.taskId ?: taskIdArg
    val task = remember(vm.tick, taskId) { repo.task(taskId) }

    var title by remember { mutableStateOf(existing?.title ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var date by remember { mutableStateOf(existing?.date ?: "") }
    var time by remember { mutableStateOf(existing?.time ?: "") }
    var place by remember { mutableStateOf(existing?.placeName ?: "") }
    var maps by remember { mutableStateOf(existing?.mapsUrl ?: "") }
    var empName by remember { mutableStateOf(existing?.employeeName ?: "") }
    var empPhone by remember { mutableStateOf(existing?.employeePhone ?: "") }
    var requiredDocs by remember { mutableStateOf(existing?.requiredDocs ?: "") }
    var submittedDocs by remember { mutableStateOf(existing?.submittedDocs ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var remind by remember { mutableStateOf(if (existing == null) true else existing.remindAt > 0) }
    var savedId by remember { mutableStateOf(stepId) }
    var err by remember { mutableStateOf(false) }
    var showDone by remember { mutableStateOf(false) }
    var showPending by remember { mutableStateOf(false) }
    var showExpense by remember { mutableStateOf(false) }
    var showSkip by remember { mutableStateOf(false) }

    val doneActions = remember(vm.tick, savedId) { if (savedId > 0) repo.actions(savedId, ACTION_DONE) else emptyList() }
    val pendingActions = remember(vm.tick, savedId) { if (savedId > 0) repo.actions(savedId, ACTION_PENDING) else emptyList() }
    val stepExpenses = remember(vm.tick, savedId) { if (savedId > 0) repo.expensesOfStep(savedId) else emptyList() }
    val attachments = remember(vm.tick, savedId) { if (savedId > 0) repo.attachments(savedId) else emptyList() }
    val current = remember(vm.tick, savedId) { if (savedId > 0) repo.step(savedId) else null }

    var pendingFile by remember { mutableStateOf<java.io.File?>(null) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            val f = Files.importFromUri(ctx, it)
            if (f != null && savedId > 0) {
                repo.addAttachment(savedId, f.absolutePath, f.name, "image/*")
                vm.bump()
            }
        }
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            pendingFile?.let { f ->
                if (savedId > 0 && f.exists()) {
                    repo.addAttachment(savedId, f.absolutePath, f.name, "image/*")
                    vm.bump()
                }
            }
        }
    }

    fun persist(status: String? = null) {
        if (title.isBlank()) { err = true; return }
        val newId = repo.saveStep(
            Step(
                id = savedId, taskId = taskId, title = title.trim(), description = description,
                date = date, time = time, status = status ?: (existing?.status ?: STEP_PENDING),
                placeName = place, mapsUrl = maps, employeeName = empName, employeePhone = empPhone,
                requiredDocs = requiredDocs, submittedDocs = submittedDocs, notes = notes,
                sortOrder = existing?.sortOrder ?: 0, skipReason = existing?.skipReason ?: ""
            )
        )
        savedId = newId
        if (remind && date.isNotBlank()) {
            val at = Today.epoch(date, time)
            repo.setRemindAt(newId, at)
            Reminders.schedule(
                ctx, ReminderLogic.KIND_STEP, newId,
                ReminderLogic.stepTitleLine(),
                ReminderLogic.stepBody(task?.title ?: "", title), at
            )
        } else {
            repo.setRemindAt(newId, 0)
            Reminders.cancel(ctx, ReminderLogic.KIND_STEP, newId)
        }
        vm.bump()
    }

    Screen(
        title = if (savedId > 0) I18n.t("خطوة") else I18n.t("خطوة جديدة"),
        onBack = { vm.back() },
        actions = {
            if (savedId > 0) {
                IconButton(onClick = { repo.copyStep(savedId); vm.bump(); vm.back() }) {
                    Icon(Icons.Default.Add, contentDescription = I18n.t("نسخ"))
                }
                IconButton(onClick = {
                    Reminders.cancel(ctx, ReminderLogic.KIND_STEP, savedId)
                    repo.deleteStep(savedId); vm.bump(); vm.back()
                }) { Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف")) }
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            if (task != null) {
                Text(I18n.t("المهمة: ${task.title}"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
            }
            TField(I18n.t("عنوان الخطوة *"), title, { title = it; err = false }, supporting = if (err) I18n.t("عنوان الخطوة مطلوب") else null)
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("وصف تفصيلي"), description, { description = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            DateField(I18n.t("تاريخ التنفيذ"), date, { date = it })
            Spacer(Modifier.height(8.dp))
            TimeField(I18n.t("وقت التنفيذ"), time, { time = it })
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
            TField(I18n.t("عنوان المكان"), place, { place = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("رابط خرائط جوجل"), maps, { maps = it })
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = {
                    val q = if (place.isNotBlank()) place else maps
                    if (q.isNotBlank()) Links.openMap(ctx, q, maps)
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(I18n.t("افتح المكان على الخريطة")) }
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("اسم الموظف المختص"), empName, { empName = it })
            Spacer(Modifier.height(8.dp))
            TField(
                I18n.t("رقم تليفون الموظف"), empPhone, { empPhone = it },
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                trailing = {
                    ContactPickerButton { n, p ->
                        empPhone = p
                        if (empName.isBlank()) empName = n
                    }
                }
            )
            if (empPhone.isNotBlank()) {
                LinkRow(I18n.t("اتصال بالموظف"), empPhone, null, I18n.t("اتصال بالموظف المختص")) { Links.openPhone(ctx, empPhone) }
            }
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("المستندات المطلوبة"), requiredDocs, { requiredDocs = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("المستندات اللي اتقدمت"), submittedDocs, { submittedDocs = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("ملاحظات"), notes, { notes = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { persist() }, modifier = Modifier.fillMaxWidth()) {
                Text(if (savedId > 0) I18n.t("حفظ الخطوة") else I18n.t("إضافة الخطوة"))
            }

            if (savedId > 0 && current != null) {
                Spacer(Modifier.height(12.dp))
                SectionCard(I18n.t("حالة الخطوة: ${current.status}")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { repo.setStepStatus(savedId, STEP_DONE); Reminders.cancel(ctx, ReminderLogic.KIND_STEP, savedId); repo.setRemindAt(savedId, 0); vm.bump() }) { Text(I18n.t("تم التنفيذ")) }
                        OutlinedButton(onClick = { showSkip = true }) { Text(I18n.t("تخطي")) }
                        OutlinedButton(onClick = { repo.setStepStatus(savedId, STEP_PENDING); vm.bump() }) { Text(I18n.t("إرجاع لمتبقية")) }
                    }
                    if (current.skipReason.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(I18n.t("سبب التخطي: ${current.skipReason}"), fontSize = 12.sp)
                    }
                }

                Spacer(Modifier.height(10.dp))
                SectionCard(I18n.t("الإجراءات المنفذة (${doneActions.size})")) {
                    doneActions.forEach { a ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.title, fontSize = 13.sp)
                                if (a.date.isNotBlank()) Text(Today.pretty(a.date), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { repo.deleteAction(a.id); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف"), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    TextButton(onClick = { showDone = true }) { Text(I18n.t("+ إجراء منفذ")) }
                }

                Spacer(Modifier.height(10.dp))
                SectionCard(I18n.t("الإجراءات المتبقية (${pendingActions.size})")) {
                    pendingActions.forEach { a ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = a.done, onCheckedChange = { repo.toggleAction(a.id, it); vm.bump() })
                            Column(Modifier.weight(1f)) {
                                Text(a.title, fontSize = 13.sp)
                                if (a.date.isNotBlank()) Text(Today.pretty(a.date), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { repo.deleteAction(a.id); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف"), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    TextButton(onClick = { showPending = true }) { Text(I18n.t("+ إجراء متبقي")) }
                }

                Spacer(Modifier.height(10.dp))
                SectionCard(I18n.t("مصروفات الخطوة: ${money(repo.stepTotal(savedId))}")) {
                    stepExpenses.forEach { e ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name, fontSize = 13.sp)
                                Text(listOf(I18n.td(e.category), if (e.paid) I18n.t("مدفوع") else I18n.t("مستحق")).joinToString(" • "), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(money(e.amountPiastres), fontSize = 13.sp)
                            IconButton(onClick = { repo.deleteExpense(e.id); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف"), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    TextButton(onClick = { showExpense = true }) { Text(I18n.t("+ إضافة تكلفة")) }
                }

                Spacer(Modifier.height(10.dp))
                SectionCard(I18n.t("المرفقات (${attachments.size})")) {
                    attachments.forEach { a ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(a.name, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { Links.openAttachment(ctx, a.path, a.mime) }) { Text(I18n.t("فتح")) }
                            IconButton(onClick = { repo.deleteAttachment(a.id); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف"), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { pickImage.launch("image/*") }, modifier = Modifier.weight(1f)) { Text(I18n.t("من المعرض")) }
                        OutlinedButton(
                            onClick = {
                                val f = Files.newImageFile(ctx)
                                pendingFile = f
                                val uri = Files.uriFor(ctx, f)
                                val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                                    putExtra(MediaStore.EXTRA_OUTPUT, uri)
                                    addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    clipData = android.content.ClipData.newRawUri("photo", uri)
                                }
                                try {
                                    takePhoto.launch(i)
                                } catch (e: Exception) {
                                    // مفيش كاميرا
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(I18n.t("من الكاميرا")) }
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }

    if (showDone) {
        ActionDialog(I18n.t("إضافة إجراء منفذ"), { showDone = false }) { t, d, n ->
            repo.addAction(savedId, ACTION_DONE, t, d, n); vm.bump()
        }
    }
    if (showPending) {
        ActionDialog(I18n.t("إضافة إجراء متبقي"), { showPending = false }) { t, d, n ->
            repo.addAction(savedId, ACTION_PENDING, t, d, n); vm.bump()
        }
    }
    if (showExpense) {
        ExpenseDialog(Expense(taskId = taskId, stepId = savedId, date = Today.value()), savedId, { showExpense = false }) { e ->
            repo.saveExpense(e); vm.bump()
        }
    }
    if (showSkip) {
        TextInputDialog(I18n.t("سبب التخطي"), I18n.t("السبب"), { showSkip = false }) { reason ->
            repo.setStepStatus(savedId, STEP_SKIPPED, reason); vm.bump()
        }
    }
}

@Composable
fun TemplatesScreen(vm: AppViewModel, bottomBar: @Composable () -> Unit = {}) {
    val repo = vm.repo
    val templates = remember(vm.tick) { repo.templates() }
    val grouped = remember(vm.tick) { repo.templatesByDepartment() }
    Screen(
        title = I18n.t("مكتبة القوالب (${templates.size})"),
        actions = {
            IconButton(onClick = { vm.go(Scr.TemplateForm(0)) }) {
                Icon(Icons.Default.Add, contentDescription = I18n.t("قالب جديد"))
            }
        },
        bottomBar = bottomBar
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            grouped.forEach { (dept, list) ->
                item {
                    Text(dept.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                    Text(I18n.t("${list.size} مأمورية"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(list) { t ->
                    Card(
                        Modifier.fillMaxWidth().clickable { vm.go(Scr.TemplateDetail(t.id)) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(t.name, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            val sub = listOf(I18n.td(modeLabel(t.mode)), t.entity).filter { it.isNotBlank() }.joinToString(" • ")
                            if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(70.dp)) }
        }
    }
}

@Composable
fun TemplateDetailScreen(vm: AppViewModel, id: Long) {
    val repo = vm.repo
    val tpl = remember(id) { repo.template(id) }
    val steps = remember(id) { repo.templateSteps(id) }
    val deptName = remember(id, vm.tick) {
        repo.departments().firstOrNull { it.id == (tpl?.departmentId ?: 0L) }?.name ?: ""
    }
    val clients = remember(vm.tick) { repo.clients() }
    var showUse by remember { mutableStateOf(false) }
    if (tpl == null) {
        Screen(title = I18n.t("قالب"), onBack = { vm.back() }) { pad -> EmptyState(I18n.t("القالب مش موجود"), Modifier.padding(pad)) }
        return
    }
    var showDelete by remember { mutableStateOf(false) }
    var showAddStep by remember { mutableStateOf(false) }
    var editStep by remember { mutableStateOf<TemplateStep?>(null) }

    Screen(
        title = tpl.name,
        onBack = { vm.back() },
        actions = {
            IconButton(onClick = { vm.go(Scr.TemplateForm(tpl.id)) }) {
                Icon(Icons.Default.Edit, contentDescription = I18n.t("تعديل القالب"))
            }
            IconButton(onClick = { showDelete = true }) {
                Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف القالب"))
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            SectionCard(I18n.t("القالب")) {
                InfoRow(I18n.t("الشعبة/الإدارة"), deptName)
                InfoRow(I18n.t("نوع التنفيذ"), I18n.td(modeLabel(tpl.mode)))
                InfoRow(I18n.t("التصنيف"), tpl.category)
                InfoRow(I18n.t("الجهة"), tpl.entity)
                InfoRow(I18n.t("ملاحظات"), tpl.notes)
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("الخطوات (${steps.size})")) {
                steps.forEachIndexed { i, s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${i + 1}. ${s.title}", fontSize = 14.sp)
                            if (s.docs.isNotBlank()) Text(I18n.t("المستندات: ${s.docs}"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(
                            onClick = { repo.moveTemplateStep(s.id, true); vm.bump() },
                            enabled = i > 0,
                            modifier = Modifier.size(32.dp)
                        ) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = I18n.t("تحريك الخطوة لفوق"), modifier = Modifier.size(18.dp)) }
                        IconButton(
                            onClick = { repo.moveTemplateStep(s.id, false); vm.bump() },
                            enabled = i < steps.size - 1,
                            modifier = Modifier.size(32.dp)
                        ) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = I18n.t("تحريك الخطوة لتحت"), modifier = Modifier.size(18.dp)) }
                        IconButton(onClick = { editStep = s }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = I18n.t("تعديل الخطوة"), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { repo.deleteTemplateStep(s.id); vm.bump() }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف الخطوة"), modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { showAddStep = true }, modifier = Modifier.fillMaxWidth()) { Text(I18n.t("+ إضافة خطوة")) }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = { showUse = true }, modifier = Modifier.fillMaxWidth()) { Text(I18n.t("استخدم القالب في مهمة جديد")) }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (showDelete) {
        ConfirmDialog(
            I18n.t("حذف القالب"),
            I18n.t("هيتشال من المكتبة ومش هيظهر تاني. المهام اللي اتعملت منه قبل كده مش بتتأثر."),
            I18n.t("احذف القالب"),
            { repo.deleteTemplate(tpl.id); vm.bump(); vm.back() }
        ) { showDelete = false }
    }
    if (showAddStep) {
        TemplateStepDialog(I18n.t("إضافة خطوة"), "", "", { showAddStep = false }) { title, docs ->
            repo.addTemplateStep(tpl.id, title, docs); vm.bump()
        }
    }
    editStep?.let { step ->
        TemplateStepDialog(I18n.t("تعديل الخطوة"), step.title, step.docs, { editStep = null }) { title, docs ->
            repo.updateTemplateStep(step.id, title, docs); vm.bump()
        }
    }
    if (showUse) {
        if (clients.isEmpty()) {
            ConfirmDialog(I18n.t("مفيش عملاء"), I18n.t("لازم تضيف عميل الأول."), I18n.t("تمام"), { vm.go(Scr.ClientForm(0)) }) { showUse = false }
        } else {
            PickDialog(I18n.t("اختر العميل"), clients.map { it.name }, { showUse = false }) { name ->
                clients.firstOrNull { it.name == name }?.let { c ->
                    vm.go(Scr.TaskForm(0, c.id, tpl.id))
                }
            }
        }
    }
}

@Composable
fun ExpensesScreen(vm: AppViewModel) {
    val repo = vm.repo
    val expenses = remember(vm.tick) { repo.allExpenses() }
    val tasksMap = remember(vm.tick) { repo.tasks(null).associate { it.task.id to it.task.title } }
    val total = expenses.sumOf { it.amountPiastres }
    val unpaid = expenses.filter { !it.paid }.sumOf { it.amountPiastres }
    Screen(title = I18n.t("المصروفات"), onBack = { vm.back() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Card(Modifier.fillMaxWidth().padding(12.dp), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(I18n.t("الإجمالي: ${money(total)}"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
                    Text(I18n.t("غير مدفوع: ${money(unpaid)}"), fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(expenses) { e ->
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    listOf(tasksMap[e.taskId] ?: "", I18n.td(e.category), if (e.paid) I18n.t("مدفوع") else I18n.t("مستحق"))
                                        .filter { it.isNotBlank() }.joinToString(" • "),
                                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(money(e.amountPiastres), fontSize = 13.sp)
                            IconButton(onClick = { repo.deleteExpense(e.id); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف"), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchScreen(vm: AppViewModel) {
    val repo = vm.repo
    var q by remember { mutableStateOf("") }
    val hits = remember(q, vm.tick) { if (q.length < 2) emptyList() else repo.search(q) }
    Screen(title = I18n.t("بحث"), onBack = { vm.back() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(12.dp)) {
            TField(I18n.t("اكتب اسم عميل أو شركة أو مهمة"), q, { q = it })
            Spacer(Modifier.height(10.dp))
            if (q.length < 2) {
                EmptyState(I18n.t("اكتب حرفين على الأقل"))
            } else if (hits.isEmpty()) {
                EmptyState(I18n.t("مفيش نتائج"))
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(hits) { h ->
                        Card(
                            Modifier.fillMaxWidth().clickable {
                                when (h.kind) {
                                    "عميل" -> vm.go(Scr.ClientDetail(h.id))
                                    "مهمة" -> vm.go(Scr.TaskDetail(h.id))
                                    else -> vm.go(Scr.Search)
                                }
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text("${h.kind}: ${h.title}", fontSize = 13.sp)
                                if (h.sub.isNotBlank()) Text(h.sub, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel, bottomBar: @Composable () -> Unit = {}) {
    val repo = vm.repo
    val ctx = LocalContext.current
    val stats = remember(vm.tick) { repo.stats(Today.value()) }
    var message by remember { mutableStateOf("") }
    var lastExport by remember { mutableStateOf<java.io.File?>(null) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var confirmImport by remember { mutableStateOf(false) }
    var xlsxFile by remember { mutableStateOf<java.io.File?>(null) }
    var emptySheet by remember { mutableStateOf<java.io.File?>(null) }

    val saveEmptySheet = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        val f = emptySheet
        if (uri != null && f != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                message = I18n.t("اتحفظ الشيت الفاضي على الجهاز")
            } catch (e: Exception) {
                message = I18n.t("فشل حفظ الملف")
            }
        }
    }

    val createXlsx = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        val f = xlsxFile
        if (uri != null && f != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                message = I18n.t("اتحفظ ملف Excel على الجهاز")
            } catch (e: Exception) {
                message = I18n.t("فشل حفظ ملف Excel")
            }
        }
    }

    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        val f = lastExport
        if (uri != null && f != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                message = I18n.t("اتحفظت النسخة على الجهاز")
            } catch (e: Exception) {
                message = I18n.t("فشل حفظ النسخة")
            }
        }
    }

    val pickImport = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            pendingUri = uri
            confirmImport = true
        }
    }

    fun exportZip(): java.io.File? = try {
        val f = Backup.create(ctx, repo)
        lastExport = f
        message = I18n.t("النسخة جاهزة (") + (f.length() / 1024) + I18n.t(" كيلو)")
        f
    } catch (e: Exception) {
        message = I18n.t("فشل تجهيز النسخة")
        null
    }

    fun exportXlsx(): java.io.File? = try {
        val f = Xlsx.exportReport(ctx, repo)
        xlsxFile = f
        message = I18n.t("ملف Excel جاهز (") + (f.length() / 1024) + I18n.t(" كيلو)")
        f
    } catch (e: Exception) {
        message = I18n.t("فشل تجهيز ملف Excel")
        null
    }

    fun shareZip() {
        val f = exportZip() ?: return
        try {
            val uri = Files.uriFor(ctx, f)
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(i, I18n.t("مشاركة النسخة الاحتياطية")))
        } catch (e: Exception) {
            message = I18n.t("فشل المشاركة")
        }
    }

    Screen(title = I18n.t("الإعدادات"), bottomBar = bottomBar) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            SectionCard(I18n.t("لغة التطبيق")) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !I18n.en,
                        onClick = { I18n.setEnglish(ctx, false); Reminders.ensureChannel(ctx) },
                        label = { Text(I18n.t("عربي"), fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = I18n.en,
                        onClick = { I18n.setEnglish(ctx, true); Reminders.ensureChannel(ctx) },
                        label = { Text("English", fontSize = 12.sp) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("الخصوصية")) {
                Text(
                    I18n.t("بياناتك بتتخزن على جهازك بس. الإحصاءات (Firebase) بتتبعت لجوجل بعد موافقتك، وتقدر توقفها من هنا في أي وقت."),
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = Privacy.analyticsOn(ctx),
                        onClick = { Privacy.setAnalyticsOn(ctx, true); vm.bump() },
                        label = { Text(I18n.t("الإحصاءات مفعّلة"), fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = !Privacy.analyticsOn(ctx),
                        onClick = { Privacy.setAnalyticsOn(ctx, false); vm.bump() },
                        label = { Text(I18n.t("الإحصاءات مقفولة"), fontSize = 12.sp) }
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { vm.go(Scr.Privacy) }, modifier = Modifier.fillMaxWidth()) {
                    Text(I18n.t("اقرا سياسة الخصوصية كاملة"))
                }
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = {
                    try {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Privacy.POLICY_URL)))
                    } catch (e: Exception) {
                        message = I18n.t("مش قادر أفتح اللينك")
                    }
                }) { Text(Privacy.POLICY_URL, fontSize = 11.sp) }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("النسخ الاحتياطي")) {
                Text(I18n.t("النسخة ملف zip واحد فيه البيانات كلها + صور المرفقات، وبتترجع على أي تليفون."), fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    I18n.t("جواها: العملاء، الشركات، المهام، الخطوات، الإجراءات المنفذة والمتبقية، المصروفات، المبالغ المحصلة، القوالب، والصور."),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (exportZip() != null) {
                            try {
                                createDoc.launch("maamouriyati-backup-" + Today.value() + ".zip")
                            } catch (e: Exception) {
                                message = I18n.t("فشل فتح شاشة الحفظ")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(I18n.t("حفظ النسخة على الجهاز")) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { shareZip() }, modifier = Modifier.fillMaxWidth()) {
                    Text(I18n.t("مشاركة النسخة (واتساب/درايف)"))
                }
                Spacer(Modifier.height(12.dp))
                Divider()
                Spacer(Modifier.height(8.dp))
                Text(I18n.t("استرجاع نسخة"), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(
                    I18n.t("الاسترجاع بيمسح كل البيانات الحالية ويستبدلها بمحتوى الملف."),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { pickImport.launch("*/*") }, modifier = Modifier.fillMaxWidth()) {
                    Text(I18n.t("استيراد نسخة احتياطية"))
                }
                if (message.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(message, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("تصدير Excel")) {
                Text(I18n.t("ملف Excel واحد (.xlsx) فيه شيت لكل جدول: العملاء، الشركات، المهام، الخطوات، إجراءات الخطوات، المصروفات، القوالب."), fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    I18n.t("المبالغ أرقام حقيقية بالجنيه، والتواريخ تواريخ حقيقية، والعناوين عربية من اليمين للشمال."),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { vm.go(Scr.ImportClients) }, modifier = Modifier.fillMaxWidth()) {
                    Text(I18n.t("استيراد عملاء من شيت Excel"))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        try {
                            emptySheet = com.maamouriyati.app.util.Files.templateSheet(ctx)
                            saveEmptySheet.launch(com.maamouriyati.app.util.Files.TEMPLATE_FILE_NAME)
                        } catch (e: Exception) {
                            message = I18n.t("فشل تجهيز الشيت الفاضي")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(I18n.t("نزّل شيت فاضي")) }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (exportXlsx() != null) {
                            try {
                                createXlsx.launch("maamouriyati-" + Today.value() + ".xlsx")
                            } catch (e: Exception) {
                                message = I18n.t("فشل فتح شاشة الحفظ")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(I18n.t("تصدير Excel وحفظه على الجهاز")) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val f = exportXlsx() ?: return@OutlinedButton
                        try {
                            val uri = Files.uriFor(ctx, f)
                            val i = Intent(Intent.ACTION_SEND).apply {
                                type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            ctx.startActivity(Intent.createChooser(i, I18n.t("مشاركة ملف Excel")))
                        } catch (e: Exception) {
                            message = I18n.t("فشل المشاركة")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(I18n.t("مشاركة ملف Excel (واتساب/درايف)")) }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("T TAX — بوابة الضرائب")) {
                Text(
                    I18n.t("الدخول على بوابة الخدمات الضريبية بحساب الممول، وجلب بيانات الممول برقم التسجيل."),
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { vm.go(Scr.TTax) }, modifier = Modifier.fillMaxWidth()) {
                    Text(I18n.t("افتح T TAX"))
                }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("إحصائيات")) {
                InfoRow(I18n.t("العملاء"), stats.clients.toString())
                InfoRow(I18n.t("الشركات"), stats.companies.toString())
                InfoRow(I18n.t("المهام"), stats.totalTasks.toString())
                InfoRow(I18n.t("خطوات متبقية"), stats.pendingSteps.toString())
                InfoRow(I18n.t("إجمالي المصروفات"), money(stats.totalExpensesPiastres))
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("عن التطبيق")) {
                InfoRow(I18n.t("اسم التطبيق"), I18n.t("مأمورياتي"))
                InfoRow(I18n.t("رقم النسخة"), Updater.installedVersion(ctx))
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { vm.go(Scr.About) }, modifier = Modifier.fillMaxWidth()) {
                    Text(I18n.t("عن التطبيق والتحديثات"))
                }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("صاحب التطبيق")) {
                Text(I18n.t("أحمد توفيق — محاسب قانوني"), fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                LinkRow(I18n.t("الإيميل"), "ebnalex@gmail.com", Links.mailUri("ebnalex@gmail.com"), I18n.t("إرسال إيميل لأحمد")) { Links.openMail(ctx, "ebnalex@gmail.com") }
                LinkRow(I18n.t("التليفون"), "+201270180195", Links.telUri("+201270180195"), I18n.t("اتصال بأحمد")) { Links.openPhone(ctx, "+201270180195") }
                LinkRow(I18n.t("واتساب"), I18n.t("محادثة على واتساب"), Links.webUri("https://wa.me/201270180195"), I18n.t("فتح واتساب على رقم أحمد")) { Links.open(ctx, Links.webUri("https://wa.me/201270180195")) }
                LinkRow(I18n.t("فيسبوك"), I18n.t("صفحة صاحب التطبيق"), Links.webUri("https://www.facebook.com/share/1EZaUS5iTV/"), I18n.t("فتح صفحة فيسبوك")) { Links.open(ctx, Links.webUri("https://www.facebook.com/share/1EZaUS5iTV/")) }
                LinkRow(I18n.t("جيت هاب"), "github.com/tefaalexandria", Links.webUri("https://github.com/tefaalexandria"), I18n.t("فتح حساب جيت هاب")) { Links.open(ctx, Links.webUri("https://github.com/tefaalexandria")) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false; pendingUri = null },
            title = { Text(I18n.t("استرجاع نسخة احتياطية")) },
            text = {
                Text(I18n.t("هيتم مسح كل البيانات الموجودة حالياً (العملاء والمهام والخطوات والمصروفات) واستبدالها بمحتوى الملف. الخطوة دي مش بترجع. متأكد؟"))
            },
            confirmButton = {
                TextButton(onClick = {
                    val uri = pendingUri
                    confirmImport = false
                    pendingUri = null
                    if (uri != null) {
                        try {
                            ctx.contentResolver.openInputStream(uri)?.use { ins ->
                                message = if (Backup.restore(ctx, repo, ins)) I18n.t("تم استرجاع النسخة") else I18n.t("الملف مش نسخة صالحة")
                            }
                        } catch (e: Exception) {
                            message = I18n.t("فشل الاسترجاع")
                        }
                        vm.bump()
                    }
                }) { Text(I18n.t("امسح واسترجع"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmImport = false; pendingUri = null }) { Text(I18n.t("إلغاء")) }
            }
        )
    }
}

/** حوار إضافة/تعديل خطوة في القالب: عنوان + مستندات. */
@Composable
fun TemplateStepDialog(
    title: String,
    initialTitle: String,
    initialDocs: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var t by remember { mutableStateOf(initialTitle) }
    var d by remember { mutableStateOf(initialDocs) }
    var err by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                TField(I18n.t("عنوان الخطوة *"), t, { t = it; err = false }, supporting = if (err) I18n.t("العنوان مطلوب") else null)
                Spacer(Modifier.height(8.dp))
                TField(I18n.t("المستندات المطلوبة"), d, { d = it }, singleLine = false, minLines = 2)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (t.isBlank()) { err = true; return@TextButton }
                onSave(t.trim(), d.trim())
                onDismiss()
            }) { Text(I18n.t("حفظ")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(I18n.t("إلغاء")) } }
    )
}

/** إنشاء قالب جديد من الصفر أو تعديل بيانات قالب موجود. */
@Composable
fun TemplateFormScreen(vm: AppViewModel, id: Long) {
    val repo = vm.repo
    val existing = remember(id) { if (id > 0L) repo.template(id) else null }
    val depts = remember(vm.tick) { repo.departments() }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var entity by remember { mutableStateOf(existing?.entity ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var mode by remember { mutableStateOf(existing?.mode ?: MODE_MIXED) }
    var deptName by remember {
        mutableStateOf(depts.firstOrNull { it.id == (existing?.departmentId ?: 0L) }?.name ?: "")
    }
    var showNewDept by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf(false) }

    val deptOptions = listOf("من غير شعبة") + depts.map { it.name }.filter { it != "من غير شعبة" }
    val modeOptions = listOf(modeLabel(MODE_ONLINE), modeLabel(MODE_FIELD), modeLabel(MODE_MIXED))

    Screen(
        title = if (id > 0L) I18n.t("تعديل القالب") else I18n.t("قالب جديد"),
        onBack = { vm.back() }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            SectionCard(I18n.t("بيانات المأمورية")) {
                TField(
                    I18n.t("اسم المأمورية *"), name, { name = it; err = false },
                    supporting = if (err) I18n.t("الاسم مطلوب") else null
                )
                Spacer(Modifier.height(8.dp))
                DropdownField(
                    I18n.t("الشعبة/الإدارة"),
                    deptOptions,
                    deptName.ifBlank { "من غير شعبة" },
                    { picked -> deptName = if (picked == "من غير شعبة") "" else picked }
                )
                TextButton(onClick = { showNewDept = true }) { Text(I18n.t("+ شعبة جديدة")) }
                Spacer(Modifier.height(4.dp))
                DropdownField(I18n.t("نوع التنفيذ"), modeOptions, modeLabel(mode), { picked ->
                    mode = when (picked) {
                        modeLabel(MODE_ONLINE) -> MODE_ONLINE
                        modeLabel(MODE_FIELD) -> MODE_FIELD
                        else -> MODE_MIXED
                    }
                })
                Spacer(Modifier.height(8.dp))
                TField(I18n.t("الجهة"), entity, { entity = it })
                Spacer(Modifier.height(8.dp))
                TField(I18n.t("ملاحظات"), notes, { notes = it }, singleLine = false, minLines = 3)
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    if (name.isBlank()) { err = true; return@Button }
                    val deptId = if (deptName.isBlank()) 0L else repo.ensureDepartment(deptName)
                    val newId = repo.saveTemplate(
                        Template(
                            id = id,
                            category = deptName,
                            name = name.trim(),
                            entity = entity.trim(),
                            notes = notes.trim(),
                            mode = mode,
                            departmentId = deptId
                        )
                    )
                    vm.bump()
                    if (id > 0L) vm.back() else vm.go(Scr.TemplateDetail(newId))
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(I18n.t("حفظ")) }
            if (id == 0L) {
                Spacer(Modifier.height(8.dp))
                Text(
                    I18n.t("بعد الحفظ هتقدر تضيف خطواته وترتبها من شاشة القالب."),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showNewDept) {
        TextInputDialog(I18n.t("شعبة جديدة"), I18n.t("اسم الشعبة"), { showNewDept = false }) { v ->
            deptName = v.trim()
        }
    }
}
