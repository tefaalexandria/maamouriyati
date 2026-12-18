package com.maamouriyati.app.ui

import com.maamouriyati.app.data.I18n
import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maamouriyati.app.data.PRIORITIES
import com.maamouriyati.app.data.Today
import com.maamouriyati.app.notify.Reminders

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Screen(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    fab: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 19.sp, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = I18n.t("رجوع"))
                        }
                    }
                },
                actions = {
                    LangToggle()
                    actions()
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        floatingActionButton = fab,
        bottomBar = bottomBar,
        containerColor = MaterialTheme.colorScheme.background,
        content = content
    )
}

@Composable
fun LangToggle() {
    val ctx = LocalContext.current
    TextButton(
        onClick = { I18n.toggle(ctx); Reminders.ensureChannel(ctx) },
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary)
    ) {
        Text(if (I18n.en) "ع" else "EN", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun TField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    supporting: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = singleLine,
        minLines = minLines,
        shape = RoundedCornerShape(12.dp),
        isError = supporting != null,
        trailingIcon = trailing
    )
    if (supporting != null) {
        Text(supporting, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp, top = 2.dp))
    }
}

@Composable
fun DateField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            OutlinedTextField(
                value = if (value.isBlank()) "" else Today.pretty(value),
                onValueChange = {},
                readOnly = true,
                label = { Text(label) },
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                shape = RoundedCornerShape(12.dp)
            )
            Box(
                Modifier
                    .matchParentSize()
                    .clickable {
                        val cal = java.util.Calendar.getInstance()
                        Today.parse(value)?.let { cal.time = it }
                        DatePickerDialog(
                            ctx,
                            { _, y, m, d ->
                                val c = java.util.Calendar.getInstance()
                                c.set(y, m, d)
                                onChange(Today.format(c.time))
                            },
                            cal.get(java.util.Calendar.YEAR),
                            cal.get(java.util.Calendar.MONTH),
                            cal.get(java.util.Calendar.DAY_OF_MONTH)
                        ).show()
                    }
            )
        }
        if (value.isNotBlank()) {
            IconButton(onClick = { onChange("") }) {
                Icon(Icons.Default.Clear, contentDescription = I18n.t("مسح التاريخ"))
            }
        }
    }
}

@Composable
fun TimeField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            OutlinedTextField(
                value = value,
                onValueChange = {},
                readOnly = true,
                label = { Text(label) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
            Box(
                Modifier
                    .matchParentSize()
                    .clickable {
                        val cal = java.util.Calendar.getInstance()
                        val parts = value.split(":")
                        parts.getOrNull(0)?.toIntOrNull()?.let { cal.set(java.util.Calendar.HOUR_OF_DAY, it) }
                        parts.getOrNull(1)?.toIntOrNull()?.let { cal.set(java.util.Calendar.MINUTE, it) }
                        TimePickerDialog(
                            ctx,
                            { _, h, m ->
                                onChange(String.format(java.util.Locale.US, "%02d:%02d", h, m))
                            },
                            cal.get(java.util.Calendar.HOUR_OF_DAY),
                            cal.get(java.util.Calendar.MINUTE),
                            true
                        ).show()
                    }
            )
        }
        if (value.isNotBlank()) {
            IconButton(onClick = { onChange("") }) {
                Icon(Icons.Default.Clear, contentDescription = I18n.t("مسح الوقت"))
            }
        }
    }
}

@Composable
fun DropdownField(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        Box {
            OutlinedButton(
                onClick = { open = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = if (selected.isBlank()) label else I18n.td(selected),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Start,
                    color = if (selected.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { opt ->
                    DropdownMenuItem(
                        text = { Text(I18n.td(opt)) },
                        onClick = {
                            onSelect(opt)
                            open = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
fun InfoRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(120.dp))
        Text(value, fontSize = 13.sp, color = valueColor, modifier = Modifier.weight(1f))
    }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirmLabel: String = I18n.t("حذف"), onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirmLabel, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(I18n.t("إلغاء")) } }
    )
}

@Composable
fun ChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o ->
            FilterChip(
                selected = o == selected,
                onClick = { onSelect(o) },
                label = { Text(I18n.td(o), fontSize = 12.sp) }
            )
        }
    }
}


/**
 * زرار يفتح دفتر التليفونات ويختار جهة اتصال.
 * الصلاحية تُطلب وقت الاستخدام؛ لو اترفضت الخانة تفضل يدوية عادي.
 */
@Composable
fun ContactPickerButton(onPicked: (name: String, phone: String) -> Unit) {
    val ctx = LocalContext.current

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            val uri = res.data?.data ?: return@rememberLauncherForActivityResult
            try {
                ctx.contentResolver.query(
                    uri,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    null, null, null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val n = c.getString(0) ?: ""
                        val p = c.getString(1) ?: ""
                        onPicked(n, p)
                    }
                }
            } catch (e: Exception) {
                // فشل قراءة جهة الاتصال — الخانة تفضل يدوية
            }
        }
    }

    val launchPicker: () -> Unit = {
        try {
            picker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
        } catch (e: Exception) {
            // مفيش تطبيق جهات اتصال
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchPicker()
    }

    IconButton(onClick = {
        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) launchPicker() else permission.launch(Manifest.permission.READ_CONTACTS)
    }) {
        Icon(Icons.Default.Person, contentDescription = I18n.t("اختيار من جهات الاتصال"))
    }
}

/** الأولوية بثلاث درجات مكتوبة بكلام واضح: عادية / مهم / مهم جدًا. */
@Composable
fun PriorityPicker(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text(I18n.t("الأولوية"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PRIORITIES.forEach { p ->
                FilterChip(
                    selected = p == value,
                    onClick = { onChange(p) },
                    label = { Text(p, fontSize = 13.sp) }
                )
            }
        }
    }
}

/** تحذير واضح لو الإشعارات أو المنبه الدقيق مش مسموحين. */
@Composable
fun ReminderPermissionNote(ctx: android.content.Context, modifier: Modifier = Modifier) {
    // إذن الإشعارات بيتطلب هنا — وقت ما المستخدم بيظبط تذكير — مش عند فتح التطبيق
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    if (!Reminders.canNotify(ctx)) {
        val canAsk = android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        Column(modifier.fillMaxWidth()) {
            Text(
                I18n.t("الإشعارات مقفولة للتطبيق، فالتنبيه مش هيظهر. افتح الإعدادات وفعّل الإشعارات."),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.error
            )
            TextButton(onClick = {
                if (canAsk) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                else Reminders.openNotificationSettings(ctx)
            }) { Text(if (canAsk) I18n.t("السماح بالإشعارات") else I18n.t("فتح إعدادات الإشعارات")) }
        }
    } else if (!Reminders.canExact(ctx)) {
        Column(modifier.fillMaxWidth()) {
            Text(
                I18n.t("السماح بالمنبه الدقيق مش مفعّل، فالتنبيه ممكن يتأخر شوية."),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = { Reminders.openExactAlarmSettings(ctx) }) { Text(I18n.t("السماح بالتنبيه الدقيق")) }
        }
    }
}
