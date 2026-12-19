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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import com.maamouriyati.app.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(vm: AppViewModel, bottomBar: @Composable () -> Unit = {}) {
    val repo = vm.repo
    val today = Today.value()
    val stats = remember(vm.tick, today) { repo.stats(today) }
    val todaySteps = remember(vm.tick, today) { repo.stepsOnDate(today) }
    val upcoming = remember(vm.tick, today) { repo.upcomingSteps(today, 8) }

    Screen(
        title = I18n.t("مأمورياتي"),
        bottomBar = bottomBar,
        actions = {
            IconButton(onClick = { vm.go(Scr.Search) }) { Icon(Icons.Default.Search, contentDescription = I18n.t("بحث")) }
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(I18n.t("إجمالي المهام"), stats.totalTasks.toString(), Modifier.weight(1f))
                    StatTile(I18n.t("جارية"), stats.activeTasks.toString(), Modifier.weight(1f))
                    StatTile(I18n.t("مكتملة"), stats.doneTasks.toString(), Modifier.weight(1f))
                    StatTile(I18n.t("متأخرة"), stats.overdueTasks.toString(), Modifier.weight(1f), MaterialTheme.colorScheme.error)
                }
            }
            item {
                SectionCard(I18n.t("المصروفات والأتعاب")) {
                    InfoRow(I18n.t("إجمالي المصروفات"), money(stats.totalExpensesPiastres))
                    InfoRow(I18n.t("غير مدفوع"), money(stats.unpaidExpensesPiastres), MaterialTheme.colorScheme.error)
                    InfoRow(I18n.t("المحصل من العملاء"), money(stats.totalCollectedPiastres))
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.go(Scr.Expenses) }, modifier = Modifier.weight(1f)) { Text(I18n.t("كل المصروفات")) }
                        OutlinedButton(onClick = { vm.go(Scr.Clients) }, modifier = Modifier.weight(1f)) { Text(I18n.t("العملاء (${stats.clients})")) }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.go(Scr.TaskForm(0, 0, 0)) }, modifier = Modifier.weight(1f)) { Text(I18n.t("مهمة جديد")) }
                    OutlinedButton(onClick = { vm.go(Scr.ClientForm(0)) }, modifier = Modifier.weight(1f)) { Text(I18n.t("عميل جديد")) }
                }
            }
            item {
                SectionCard(I18n.t("مواعيد النهاردة (${todaySteps.size})")) {
                    if (todaySteps.isEmpty()) {
                        EmptyState(I18n.t("مفيش خطوات متسجلة النهاردة"))
                    } else {
                        todaySteps.forEach { (step, taskTitle) ->
                            Row(
                                Modifier.fillMaxWidth().clickable { vm.go(Scr.StepDetail(step.id)) }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(step.title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Text("${step.time} • $taskTitle", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                AssistChip(onClick = { vm.go(Scr.StepDetail(step.id)) }, label = { Text(I18n.td(step.status), fontSize = 11.sp) })
                            }
                        }
                    }
                }
            }
            item {
                SectionCard(I18n.t("الخطوات القادمة")) {
                    if (upcoming.isEmpty()) {
                        EmptyState(I18n.t("مفيش مواعيد قادمة"))
                    } else {
                        upcoming.forEach { (step, taskTitle) ->
                            Row(
                                Modifier.fillMaxWidth().clickable { vm.go(Scr.StepDetail(step.id)) }.padding(vertical = 6.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(step.title, fontSize = 14.sp)
                                    Text("${Today.pretty(step.date)} • $taskTitle", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(60.dp)) }
        }
    }
}

@Composable
fun ClientsScreen(vm: AppViewModel, bottomBar: @Composable () -> Unit = {}) {
    val repo = vm.repo
    val clients = remember(vm.tick) { repo.clients() }
    Screen(
        title = I18n.t("العملاء (${clients.size})"),
        bottomBar = bottomBar,
        fab = {
            FloatingActionButton(onClick = { vm.go(Scr.ClientForm(0)) }) {
                Icon(Icons.Default.Add, contentDescription = I18n.t("عميل جديد"))
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            OutlinedButton(
                onClick = { vm.go(Scr.ImportClients) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            ) { Text(I18n.t("استيراد عملاء من Excel")) }
            if (clients.isEmpty()) {
                EmptyState(I18n.t("مفيش عملاء لسه. اضغط + لإضافة أول عميل"))
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(clients) { c ->
                        Card(
                            Modifier.fillMaxWidth().clickable { vm.go(Scr.ClientDetail(c.id)) },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(c.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                val sub = listOf(c.phone, c.mandate, c.type).filter { it.isNotBlank() }.joinToString(" • ")
                                if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(I18n.t("المصروفات: ") + money(repo.clientTotal(c.id)), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(70.dp)) }
                }
            }
        }
    }
}

@Composable
fun ClientDetailScreen(vm: AppViewModel, id: Long) {
    val repo = vm.repo
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val client = remember(vm.tick, id) { repo.client(id) }
    val companies = remember(vm.tick, id) { repo.companies(id) }
    val tasks = remember(vm.tick, id) { repo.tasks(null, id) }
    if (client == null) {
        Screen(title = I18n.t("عميل"), onBack = { vm.back() }) { pad -> EmptyState(I18n.t("العميل مش موجود"), Modifier.padding(pad)) }
        return
    }
    Screen(
        title = client.name,
        onBack = { vm.back() },
        actions = {
            IconButton(onClick = { vm.go(Scr.ClientForm(client.id)) }) { Icon(Icons.Default.Add, contentDescription = I18n.t("تعديل")) }
            IconButton(onClick = {
                // بنمسح الكاش والملفات المؤقتة بتاعت العميل قبل الحذف
                val referenced = repo.tasks(null, client.id).flatMap { t ->
                    repo.steps(t.task.id).flatMap { s -> repo.attachments(s.id).map { it.path } }
                }.toSet()
                repo.softDeleteClient(client.id)
                com.maamouriyati.app.util.Files.clearClientTemp(ctx, referenced)
                vm.bump(); vm.back()
            }) {
                Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف"))
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            SectionCard(I18n.t("بيانات العميل")) {
                LinkRow(I18n.t("الهاتف"), client.phone, null, I18n.t("اتصال بالعميل")) { Links.openPhone(ctx, client.phone) }
                InfoRow(I18n.t("الرقم القومي"), client.nationalId)
                LinkRow(I18n.t("العنوان"), client.address, Links.mapUri(client.address), I18n.t("فتح عنوان العميل على الخريطة"))
                LinkRow(I18n.t("الإيميل"), client.email, null, I18n.t("إرسال إيميل للعميل")) { Links.openMail(ctx, client.email) }
                InfoRow(I18n.t("النوع"), I18n.td(client.type))
                InfoRow(I18n.t("رقم التسجيل (الرقم الضريبي)"), client.taxNo)
                InfoRow(I18n.t("المأمورية"), client.mandate)
                if (client.activity.isNotBlank()) InfoRow(I18n.t("النشاط"), client.activity)
                if (client.sector.isNotBlank()) InfoRow(I18n.t("القطاع"), client.sector)
                if (client.governorate.isNotBlank()) InfoRow(I18n.t("المحافظة"), client.governorate)
                if (client.taxStatus.isNotBlank()) InfoRow(I18n.t("الموقف الضريبي"), client.taxStatus)
                if (client.taxFileNo.isNotBlank()) InfoRow(I18n.t("رقم الملف الضريبي"), client.taxFileNo)
                InfoRow(I18n.t("نوع الإقرار"), I18n.td(client.declaration))
                InfoRow(I18n.t("ملاحظات"), client.notes)
                InfoRow(I18n.t("إجمالي المصروفات"), money(repo.clientTotal(client.id)))
                InfoRow(I18n.t("إجمالي المحصل"), money(repo.clientCollected(client.id)))
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("الشركات (${companies.size})")) {
                companies.forEach { co ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(co.name, fontSize = 14.sp)
                            Text(listOf(I18n.td(co.legalForm), co.crn, co.taxNo).filter { it.isNotBlank() }.joinToString(" • "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(money(repo.companyTotal(co.id)), fontSize = 12.sp)
                        IconButton(onClick = { repo.deleteCompany(co.id); vm.bump() }) {
                            Icon(Icons.Default.Delete, contentDescription = I18n.t("حذف"), modifier = Modifier.size(18.dp))
                        }
                    }
                }
                TextButton(onClick = { vm.go(Scr.CompanyForm(client.id, 0)) }) { Text(I18n.t("+ إضافة شركة")) }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("مهام العميل (${tasks.size})")) {
                if (tasks.isEmpty()) EmptyState(I18n.t("مفيش مهام"))
                tasks.forEach { item ->
                    Column(
                        Modifier.fillMaxWidth().clickable { vm.go(Scr.TaskDetail(item.task.id)) }.padding(vertical = 6.dp)
                    ) {
                        Text(item.task.title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("${I18n.td(item.task.status)} • ${money(item.totalPiastres)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                TextButton(onClick = { vm.go(Scr.TaskForm(0, client.id, 0)) }) { Text(I18n.t("+ مهمة جديدة للعميل")) }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun ClientFormScreen(vm: AppViewModel, id: Long) {
    val repo = vm.repo
    val existing = remember(id) { if (id > 0) repo.client(id) else null }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var nid by remember { mutableStateOf(existing?.nationalId ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var type by remember { mutableStateOf(existing?.type ?: "") }
    var mandate by remember { mutableStateOf(existing?.mandate ?: "") }
    var declaration by remember { mutableStateOf(existing?.declaration ?: "") }
    var activity by remember { mutableStateOf(existing?.activity ?: "") }
    var sector by remember { mutableStateOf(existing?.sector ?: "") }
    var governorate by remember { mutableStateOf(existing?.governorate ?: "") }
    var taxStatus by remember { mutableStateOf(existing?.taxStatus ?: "") }
    var taxFileNo by remember { mutableStateOf(existing?.taxFileNo ?: "") }
    var taxNo by remember { mutableStateOf(existing?.taxNo ?: "") }
    var lookupBusy by remember { mutableStateOf(false) }
    var lookupNote by remember { mutableStateOf("") }
    var lookupFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var err by remember { mutableStateOf(false) }

    Screen(title = if (id > 0) I18n.t("تعديل عميل") else I18n.t("عميل جديد"), onBack = { vm.back() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            TField(I18n.t("اسم العميل *"), name, { name = it; err = false }, supporting = if (err) I18n.t("اسم العميل مطلوب") else null)
            Spacer(Modifier.height(8.dp))
            TField(
                I18n.t("رقم التسجيل (الرقم الضريبي)"), taxNo,
                { taxNo = it; lookupNote = "" },
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    if (lookupBusy) return@OutlinedButton
                    val trn = EtaLookup.normalize(taxNo)
                    if (trn.length < 6) {
                        lookupNote = I18n.t("اكتب رقم التسجيل الأول")
                        lookupFailed = true
                        return@OutlinedButton
                    }
                    lookupBusy = true
                    lookupFailed = false
                    lookupNote = I18n.t("بيدوّر في المصلحة...")
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { EtaLookup.query(trn) }
                        lookupBusy = false
                        when (result) {
                            is EtaLookup.Outcome.Found -> {
                                name = result.name
                                lookupNote = I18n.t("الحالة: ") + result.status
                                lookupFailed = false
                            }
                            EtaLookup.Outcome.NotFound -> {
                                lookupNote = I18n.t("رقم غير موجود في المصلحة")
                                lookupFailed = true
                            }
                            EtaLookup.Outcome.NoNetwork -> {
                                lookupNote = I18n.t("محتاج نت عشان يجيب الاسم")
                                lookupFailed = true
                            }
                            else -> {
                                lookupNote = I18n.t("الخدمة مش بترد دلوقتي. جرّب تاني أو اكتب البيانات بنفسك.")
                                lookupFailed = true
                            }
                        }
                    }
                },
                enabled = !lookupBusy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(I18n.t("هات الاسم من المصلحة")) }
            if (lookupNote.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    lookupNote,
                    fontSize = 12.sp,
                    color = if (lookupFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(8.dp))
            TField(
                I18n.t("رقم الهاتف"), phone, { phone = it },
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                trailing = {
                    ContactPickerButton { n, p ->
                        phone = p
                        if (name.isBlank()) name = n
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("الرقم القومي"), nid, { nid = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("العنوان"), address, { address = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("البريد الإلكتروني"), email, { email = it }, keyboardType = androidx.compose.ui.text.input.KeyboardType.Email)
            Spacer(Modifier.height(8.dp))
            DropdownField(I18n.t("نوع العميل"), CLIENT_TYPES, type, { type = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("المأمورية"), mandate, { mandate = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("النشاط"), activity, { activity = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("القطاع"), sector, { sector = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("المحافظة"), governorate, { governorate = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("رقم الملف الضريبي"), taxFileNo, { taxFileNo = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("الموقف الضريبي"), taxStatus, { taxStatus = it })
            Spacer(Modifier.height(8.dp))
            DropdownField(I18n.t("نوع الإقرار"), DECLARATION_TYPES, declaration, { declaration = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("ملاحظات"), notes, { notes = it }, singleLine = false, minLines = 3)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    if (name.isBlank()) { err = true; return@Button }
                    repo.saveClient(
                        Client(
                            id = existing?.id ?: 0,
                            name = name.trim(), phone = phone, nationalId = nid, address = address,
                            email = email, type = type, mandate = mandate, declaration = declaration,
                            taxNo = taxNo.trim(), activity = activity, sector = sector,
                            governorate = governorate, taxStatus = taxStatus, taxFileNo = taxFileNo,
                            notes = notes
                        )
                    )
                    vm.bump(); vm.back()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(I18n.t("حفظ")) }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun CompanyFormScreen(vm: AppViewModel, clientId: Long, id: Long) {
    val repo = vm.repo
    val existing = remember(id) { if (id > 0) repo.company(id) else null }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var form by remember { mutableStateOf(existing?.legalForm ?: "") }
    var activity by remember { mutableStateOf(existing?.activity ?: "") }
    var crn by remember { mutableStateOf(existing?.crn ?: "") }
    var tax by remember { mutableStateOf(existing?.taxNo ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var founded by remember { mutableStateOf(existing?.foundedAt ?: "") }
    var contact by remember { mutableStateOf(existing?.contact ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var err by remember { mutableStateOf(false) }

    Screen(title = if (id > 0) I18n.t("تعديل شركة") else I18n.t("شركة جديدة"), onBack = { vm.back() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            TField(I18n.t("اسم الشركة *"), name, { name = it; err = false }, supporting = if (err) I18n.t("اسم الشركة مطلوب") else null)
            Spacer(Modifier.height(8.dp))
            DropdownField(I18n.t("الشكل القانوني"), COMPANY_FORMS, form, { form = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("النشاط"), activity, { activity = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("رقم السجل التجاري"), crn, { crn = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("الرقم الضريبي"), tax, { tax = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("العنوان"), address, { address = it })
            Spacer(Modifier.height(8.dp))
            DateField(I18n.t("تاريخ التأسيس"), founded, { founded = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("بيانات التواصل"), contact, { contact = it })
            Spacer(Modifier.height(8.dp))
            TField(I18n.t("ملاحظات"), notes, { notes = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    if (name.isBlank()) { err = true; return@Button }
                    repo.saveCompany(
                        Company(
                            id = existing?.id ?: 0, clientId = clientId, name = name.trim(), legalForm = form,
                            activity = activity, crn = crn, taxNo = tax, address = address,
                            foundedAt = founded, contact = contact, notes = notes
                        )
                    )
                    vm.bump(); vm.back()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(I18n.t("حفظ")) }
            Spacer(Modifier.height(20.dp))
        }
    }
}
