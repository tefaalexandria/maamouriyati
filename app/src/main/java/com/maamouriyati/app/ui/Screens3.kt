package com.maamouriyati.app.ui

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
    var remind by remember { mutableStateOf((existing?.id ?: 0L) > 0 && repo.step(stepId)?.let { it.date.isNotBlank() } == true) }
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
            Reminders.schedule(ctx, newId, title, at)
        } else {
            repo.setRemindAt(newId, 0)
            Reminders.cancel(ctx, newId)
        }
        vm.bump()
    }

    Screen(
        title = if (savedId > 0) "خطوة" else "خطوة جديدة",
        onBack = { vm.back() },
        actions = {
            if (savedId > 0) {
                IconButton(onClick = { repo.copyStep(savedId); vm.bump(); vm.back() }) {
                    Icon(Icons.Default.Add, contentDescription = "نسخ")
                }
                IconButton(onClick = {
                    Reminders.cancel(ctx, savedId)
                    repo.deleteStep(savedId); vm.bump(); vm.back()
                }) { Icon(Icons.Default.Delete, contentDescription = "حذف") }
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            if (task != null) {
                Text("التاسك: ${task.title}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
            }
            TField("عنوان الخطوة *", title, { title = it; err = false }, supporting = if (err) "عنوان الخطوة مطلوب" else null)
            Spacer(Modifier.height(8.dp))
            TField("وصف تفصيلي", description, { description = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            DateField("تاريخ التنفيذ", date, { date = it })
            Spacer(Modifier.height(8.dp))
            TimeField("وقت التنفيذ", time, { time = it })
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = remind, onCheckedChange = { remind = it })
                Spacer(Modifier.width(8.dp))
                Text("منبه على الموعد", fontSize = 13.sp)
            }
            Spacer(Modifier.height(8.dp))
            TField("عنوان المكان", place, { place = it })
            Spacer(Modifier.height(8.dp))
            TField("رابط خرائط جوجل", maps, { maps = it })
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = {
                    val q = if (maps.isNotBlank()) maps else place
                    if (q.isNotBlank()) {
                        try {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q))))
                        } catch (e: Exception) {
                            // مفيش تطبيق خرائط
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("افتح المكان على الخريطة") }
            Spacer(Modifier.height(8.dp))
            TField("اسم الموظف المختص", empName, { empName = it })
            Spacer(Modifier.height(8.dp))
            TField(
                "رقم تليفون الموظف", empPhone, { empPhone = it },
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                trailing = {
                    ContactPickerButton { n, p ->
                        empPhone = p
                        if (empName.isBlank()) empName = n
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            TField("المستندات المطلوبة", requiredDocs, { requiredDocs = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            TField("المستندات اللي اتقدمت", submittedDocs, { submittedDocs = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            TField("ملاحظات", notes, { notes = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { persist() }, modifier = Modifier.fillMaxWidth()) {
                Text(if (savedId > 0) "حفظ الخطوة" else "إضافة الخطوة")
            }

            if (savedId > 0 && current != null) {
                Spacer(Modifier.height(12.dp))
                SectionCard("حالة الخطوة: ${current.status}") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { repo.setStepStatus(savedId, STEP_DONE); Reminders.cancel(ctx, savedId); vm.bump() }) { Text("تم التنفيذ") }
                        OutlinedButton(onClick = { showSkip = true }) { Text("تخطي") }
                        OutlinedButton(onClick = { repo.setStepStatus(savedId, STEP_PENDING); vm.bump() }) { Text("إرجاع لمتبقية") }
                    }
                    if (current.skipReason.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text("سبب التخطي: ${current.skipReason}", fontSize = 12.sp)
                    }
                }

                Spacer(Modifier.height(10.dp))
                SectionCard("الإجراءات المنفذة (${doneActions.size})") {
                    doneActions.forEach { a ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.title, fontSize = 13.sp)
                                if (a.date.isNotBlank()) Text(Today.pretty(a.date), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { repo.deleteAction(a.id); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    TextButton(onClick = { showDone = true }) { Text("+ إجراء منفذ") }
                }

                Spacer(Modifier.height(10.dp))
                SectionCard("الإجراءات المتبقية (${pendingActions.size})") {
                    pendingActions.forEach { a ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = a.done, onCheckedChange = { repo.toggleAction(a.id, it); vm.bump() })
                            Column(Modifier.weight(1f)) {
                                Text(a.title, fontSize = 13.sp)
                                if (a.date.isNotBlank()) Text(Today.pretty(a.date), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { repo.deleteAction(a.id); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    TextButton(onClick = { showPending = true }) { Text("+ إجراء متبقي") }
                }

                Spacer(Modifier.height(10.dp))
                SectionCard("مصروفات الخطوة: ${money(repo.stepTotal(savedId))}") {
                    stepExpenses.forEach { e ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name, fontSize = 13.sp)
                                Text(listOf(e.category, if (e.paid) "مدفوع" else "مستحق").joinToString(" • "), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(money(e.amountPiastres), fontSize = 13.sp)
                            IconButton(onClick = { repo.deleteExpense(e.id); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    TextButton(onClick = { showExpense = true }) { Text("+ إضافة تكلفة") }
                }

                Spacer(Modifier.height(10.dp))
                SectionCard("المرفقات (${attachments.size})") {
                    attachments.forEach { a ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(a.name, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                try {
                                    val i = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(Files.uriFor(ctx, java.io.File(a.path)), "image/*")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    ctx.startActivity(i)
                                } catch (e: Exception) {
                                    // مفيش عارض صور
                                }
                            }) { Text("فتح") }
                            IconButton(onClick = { repo.deleteAttachment(a.id); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { pickImage.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("من المعرض") }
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
                        ) { Text("من الكاميرا") }
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }

    if (showDone) {
        ActionDialog("إضافة إجراء منفذ", { showDone = false }) { t, d, n ->
            repo.addAction(savedId, ACTION_DONE, t, d, n); vm.bump()
        }
    }
    if (showPending) {
        ActionDialog("إضافة إجراء متبقي", { showPending = false }) { t, d, n ->
            repo.addAction(savedId, ACTION_PENDING, t, d, n); vm.bump()
        }
    }
    if (showExpense) {
        ExpenseDialog(Expense(taskId = taskId, stepId = savedId, date = Today.value()), savedId, { showExpense = false }) { e ->
            repo.saveExpense(e); vm.bump()
        }
    }
    if (showSkip) {
        TextInputDialog("سبب التخطي", "السبب", { showSkip = false }) { reason ->
            repo.setStepStatus(savedId, STEP_SKIPPED, reason); vm.bump()
        }
    }
}

@Composable
fun TemplatesScreen(vm: AppViewModel, bottomBar: @Composable () -> Unit = {}) {
    val repo = vm.repo
    val templates = remember(vm.tick) { repo.templates() }
    val grouped = templates.groupBy { it.category }
    Screen(title = "مكتبة القوالب (${templates.size})", bottomBar = bottomBar) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            grouped.forEach { (cat, list) ->
                item { Text(cat, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary) }
                items(list) { t ->
                    Card(
                        Modifier.fillMaxWidth().clickable { vm.go(Scr.TemplateDetail(t.id)) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(t.name, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            if (t.entity.isNotBlank()) Text(t.entity, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val clients = remember(vm.tick) { repo.clients() }
    var showUse by remember { mutableStateOf(false) }
    if (tpl == null) {
        Screen(title = "قالب", onBack = { vm.back() }) { pad -> EmptyState("القالب مش موجود", Modifier.padding(pad)) }
        return
    }
    Screen(title = tpl.name, onBack = { vm.back() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            SectionCard("القالب") {
                InfoRow("التصنيف", tpl.category)
                InfoRow("الجهة", tpl.entity)
                InfoRow("ملاحظات", tpl.notes)
            }
            Spacer(Modifier.height(10.dp))
            SectionCard("الخطوات (${steps.size})") {
                steps.forEachIndexed { i, s ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text("${i + 1}. ${s.title}", fontSize = 14.sp)
                        if (s.docs.isNotBlank()) Text("المستندات: ${s.docs}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = { showUse = true }, modifier = Modifier.fillMaxWidth()) { Text("استخدم القالب في تاسك جديد") }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (showUse) {
        if (clients.isEmpty()) {
            ConfirmDialog("مفيش عملاء", "لازم تضيف عميل الأول.", "تمام", { vm.go(Scr.ClientForm(0)) }) { showUse = false }
        } else {
            PickDialog("اختر العميل", clients.map { it.name }, { showUse = false }) { name ->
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
    Screen(title = "المصروفات", onBack = { vm.back() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Card(Modifier.fillMaxWidth().padding(12.dp), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("الإجمالي: ${money(total)}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
                    Text("غير مدفوع: ${money(unpaid)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(expenses) { e ->
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    listOf(tasksMap[e.taskId] ?: "", e.category, if (e.paid) "مدفوع" else "مستحق")
                                        .filter { it.isNotBlank() }.joinToString(" • "),
                                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(money(e.amountPiastres), fontSize = 13.sp)
                            IconButton(onClick = { repo.deleteExpense(e.id); vm.bump() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", modifier = Modifier.size(16.dp))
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
    Screen(title = "بحث", onBack = { vm.back() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(12.dp)) {
            TField("اكتب اسم عميل أو شركة أو تاسك", q, { q = it })
            Spacer(Modifier.height(10.dp))
            if (q.length < 2) {
                EmptyState("اكتب حرفين على الأقل")
            } else if (hits.isEmpty()) {
                EmptyState("مفيش نتائج")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(hits) { h ->
                        Card(
                            Modifier.fillMaxWidth().clickable {
                                when (h.kind) {
                                    "عميل" -> vm.go(Scr.ClientDetail(h.id))
                                    "تاسك" -> vm.go(Scr.TaskDetail(h.id))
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

    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        val f = lastExport
        if (uri != null && f != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                message = "اتحفظت النسخة على الجهاز"
            } catch (e: Exception) {
                message = "فشل حفظ النسخة"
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
        message = "النسخة جاهزة (" + (f.length() / 1024) + " كيلو)"
        f
    } catch (e: Exception) {
        message = "فشل تجهيز النسخة"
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
            ctx.startActivity(Intent.createChooser(i, "مشاركة النسخة الاحتياطية"))
        } catch (e: Exception) {
            message = "فشل المشاركة"
        }
    }

    Screen(title = "الإعدادات", bottomBar = bottomBar) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            SectionCard("النسخ الاحتياطي") {
                Text("النسخة ملف zip واحد فيه البيانات كلها + صور المرفقات، وبتترجع على أي تليفون.", fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "جواها: العملاء، الشركات، التاسكات، الخطوات، الإجراءات المنفذة والمتبقية، المصروفات، المبالغ المحصلة، القوالب، والصور.",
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
                                message = "فشل فتح شاشة الحفظ"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("حفظ النسخة على الجهاز") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { shareZip() }, modifier = Modifier.fillMaxWidth()) {
                    Text("مشاركة النسخة (واتساب/درايف)")
                }
                Spacer(Modifier.height(12.dp))
                Divider()
                Spacer(Modifier.height(8.dp))
                Text("استرجاع نسخة", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(
                    "الاسترجاع بيمسح كل البيانات الحالية ويستبدلها بمحتوى الملف.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { pickImport.launch("*/*") }, modifier = Modifier.fillMaxWidth()) {
                    Text("استيراد نسخة احتياطية")
                }
                if (message.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(message, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard("إحصائيات") {
                InfoRow("العملاء", stats.clients.toString())
                InfoRow("الشركات", stats.companies.toString())
                InfoRow("التاسكات", stats.totalTasks.toString())
                InfoRow("خطوات متبقية", stats.pendingSteps.toString())
                InfoRow("إجمالي المصروفات", money(stats.totalExpensesPiastres))
            }
            Spacer(Modifier.height(10.dp))
            SectionCard("عن التطبيق") {
                Text("مأمورياتي — إدارة المأموريات والإجراءات الحكومية والضريبية للمحاسبين والمحامين.", fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Text("الإصدار 1.0.0 • بيانات محلية على الجهاز • أوفلاين بالكامل", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false; pendingUri = null },
            title = { Text("استرجاع نسخة احتياطية") },
            text = {
                Text("هيتم مسح كل البيانات الموجودة حالياً (العملاء والتاسكات والخطوات والمصروفات) واستبدالها بمحتوى الملف. الخطوة دي مش بترجع. متأكد؟")
            },
            confirmButton = {
                TextButton(onClick = {
                    val uri = pendingUri
                    confirmImport = false
                    pendingUri = null
                    if (uri != null) {
                        try {
                            ctx.contentResolver.openInputStream(uri)?.use { ins ->
                                message = if (Backup.restore(ctx, repo, ins)) "تم استرجاع النسخة" else "الملف مش نسخة صالحة"
                            }
                        } catch (e: Exception) {
                            message = "فشل الاسترجاع"
                        }
                        vm.bump()
                    }
                }) { Text("امسح واسترجع", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmImport = false; pendingUri = null }) { Text("إلغاء") }
            }
        )
    }
}
