package com.maamouriyati.app.ui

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
import com.maamouriyati.app.data.*

@Composable
fun HomeScreen(vm: AppViewModel, bottomBar: @Composable () -> Unit = {}) {
    val repo = vm.repo
    val today = Today.value()
    val stats = remember(vm.tick, today) { repo.stats(today) }
    val todaySteps = remember(vm.tick, today) { repo.stepsOnDate(today) }
    val upcoming = remember(vm.tick, today) { repo.upcomingSteps(today, 8) }

    Screen(
        title = "مأمورياتي",
        bottomBar = bottomBar,
        actions = {
            IconButton(onClick = { vm.go(Scr.Search) }) { Icon(Icons.Default.Search, contentDescription = "بحث") }
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("إجمالي التاسكات", stats.totalTasks.toString(), Modifier.weight(1f))
                    StatTile("جارية", stats.activeTasks.toString(), Modifier.weight(1f))
                    StatTile("مكتملة", stats.doneTasks.toString(), Modifier.weight(1f))
                    StatTile("متأخرة", stats.overdueTasks.toString(), Modifier.weight(1f), MaterialTheme.colorScheme.error)
                }
            }
            item {
                SectionCard("المصروفات والأتعاب") {
                    InfoRow("إجمالي المصروفات", money(stats.totalExpensesPiastres))
                    InfoRow("غير مدفوع", money(stats.unpaidExpensesPiastres), MaterialTheme.colorScheme.error)
                    InfoRow("المحصل من العملاء", money(stats.totalCollectedPiastres))
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.go(Scr.Expenses) }, modifier = Modifier.weight(1f)) { Text("كل المصروفات") }
                        OutlinedButton(onClick = { vm.go(Scr.Clients) }, modifier = Modifier.weight(1f)) { Text("العملاء (${stats.clients})") }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.go(Scr.TaskForm(0, 0, 0)) }, modifier = Modifier.weight(1f)) { Text("تاسك جديد") }
                    OutlinedButton(onClick = { vm.go(Scr.ClientForm(0)) }, modifier = Modifier.weight(1f)) { Text("عميل جديد") }
                }
            }
            item {
                SectionCard("مواعيد النهاردة (${todaySteps.size})") {
                    if (todaySteps.isEmpty()) {
                        EmptyState("مفيش خطوات متسجلة النهاردة")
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
                                AssistChip(onClick = { vm.go(Scr.StepDetail(step.id)) }, label = { Text(step.status, fontSize = 11.sp) })
                            }
                        }
                    }
                }
            }
            item {
                SectionCard("الخطوات القادمة") {
                    if (upcoming.isEmpty()) {
                        EmptyState("مفيش مواعيد قادمة")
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
        title = "العملاء (${clients.size})",
        bottomBar = bottomBar,
        fab = {
            FloatingActionButton(onClick = { vm.go(Scr.ClientForm(0)) }) {
                Icon(Icons.Default.Add, contentDescription = "عميل جديد")
            }
        }
    ) { pad ->
        if (clients.isEmpty()) {
            EmptyState("مفيش عملاء لسه. اضغط + لإضافة أول عميل", Modifier.padding(pad))
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(pad),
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
                            val sub = listOf(c.phone, c.type).filter { it.isNotBlank() }.joinToString(" • ")
                            if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("المصروفات: " + money(repo.clientTotal(c.id)), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                item { Spacer(Modifier.height(70.dp)) }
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
        Screen(title = "عميل", onBack = { vm.back() }) { pad -> EmptyState("العميل مش موجود", Modifier.padding(pad)) }
        return
    }
    Screen(
        title = client.name,
        onBack = { vm.back() },
        actions = {
            IconButton(onClick = { vm.go(Scr.ClientForm(client.id)) }) { Icon(Icons.Default.Add, contentDescription = "تعديل") }
            IconButton(onClick = { repo.softDeleteClient(client.id); vm.bump(); vm.back() }) {
                Icon(Icons.Default.Delete, contentDescription = "حذف")
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            SectionCard("بيانات العميل") {
                LinkRow("الهاتف", client.phone, null, "اتصال بالعميل") { Links.openPhone(ctx, client.phone) }
                InfoRow("الرقم القومي", client.nationalId)
                LinkRow("العنوان", client.address, Links.mapUri(client.address), "فتح عنوان العميل على الخريطة")
                LinkRow("الإيميل", client.email, null, "إرسال إيميل للعميل") { Links.openMail(ctx, client.email) }
                InfoRow("النوع", client.type)
                InfoRow("ملاحظات", client.notes)
                InfoRow("إجمالي المصروفات", money(repo.clientTotal(client.id)))
                InfoRow("إجمالي المحصل", money(repo.clientCollected(client.id)))
            }
            Spacer(Modifier.height(10.dp))
            SectionCard("الشركات (${companies.size})") {
                companies.forEach { co ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(co.name, fontSize = 14.sp)
                            Text(listOf(co.legalForm, co.crn).filter { it.isNotBlank() }.joinToString(" • "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(money(repo.companyTotal(co.id)), fontSize = 12.sp)
                        IconButton(onClick = { repo.deleteCompany(co.id); vm.bump() }) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                TextButton(onClick = { vm.go(Scr.CompanyForm(client.id, 0)) }) { Text("+ إضافة شركة") }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard("تاسكات العميل (${tasks.size})") {
                if (tasks.isEmpty()) EmptyState("مفيش تاسكات")
                tasks.forEach { item ->
                    Column(
                        Modifier.fillMaxWidth().clickable { vm.go(Scr.TaskDetail(item.task.id)) }.padding(vertical = 6.dp)
                    ) {
                        Text(item.task.title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("${item.task.status} • ${money(item.totalPiastres)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                TextButton(onClick = { vm.go(Scr.TaskForm(0, client.id, 0)) }) { Text("+ تاسك جديد للعميل") }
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
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var err by remember { mutableStateOf(false) }

    Screen(title = if (id > 0) "تعديل عميل" else "عميل جديد", onBack = { vm.back() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            TField("اسم العميل *", name, { name = it; err = false }, supporting = if (err) "اسم العميل مطلوب" else null)
            Spacer(Modifier.height(8.dp))
            TField(
                "رقم الهاتف", phone, { phone = it },
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                trailing = {
                    ContactPickerButton { n, p ->
                        phone = p
                        if (name.isBlank()) name = n
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            TField("الرقم القومي", nid, { nid = it })
            Spacer(Modifier.height(8.dp))
            TField("العنوان", address, { address = it })
            Spacer(Modifier.height(8.dp))
            TField("البريد الإلكتروني", email, { email = it }, keyboardType = androidx.compose.ui.text.input.KeyboardType.Email)
            Spacer(Modifier.height(8.dp))
            DropdownField("نوع العميل", CLIENT_TYPES, type, { type = it })
            Spacer(Modifier.height(8.dp))
            TField("ملاحظات", notes, { notes = it }, singleLine = false, minLines = 3)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    if (name.isBlank()) { err = true; return@Button }
                    repo.saveClient(
                        Client(
                            id = existing?.id ?: 0,
                            name = name.trim(), phone = phone, nationalId = nid, address = address,
                            email = email, type = type, notes = notes
                        )
                    )
                    vm.bump(); vm.back()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("حفظ") }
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

    Screen(title = if (id > 0) "تعديل شركة" else "شركة جديدة", onBack = { vm.back() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            TField("اسم الشركة *", name, { name = it; err = false }, supporting = if (err) "اسم الشركة مطلوب" else null)
            Spacer(Modifier.height(8.dp))
            DropdownField("الشكل القانوني", COMPANY_FORMS, form, { form = it })
            Spacer(Modifier.height(8.dp))
            TField("النشاط", activity, { activity = it })
            Spacer(Modifier.height(8.dp))
            TField("رقم السجل التجاري", crn, { crn = it })
            Spacer(Modifier.height(8.dp))
            TField("الرقم الضريبي", tax, { tax = it })
            Spacer(Modifier.height(8.dp))
            TField("العنوان", address, { address = it })
            Spacer(Modifier.height(8.dp))
            DateField("تاريخ التأسيس", founded, { founded = it })
            Spacer(Modifier.height(8.dp))
            TField("بيانات التواصل", contact, { contact = it })
            Spacer(Modifier.height(8.dp))
            TField("ملاحظات", notes, { notes = it }, singleLine = false, minLines = 2)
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
            ) { Text("حفظ") }
            Spacer(Modifier.height(20.dp))
        }
    }
}
