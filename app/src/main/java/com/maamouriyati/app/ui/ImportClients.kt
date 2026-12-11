package com.maamouriyati.app.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maamouriyati.app.data.ClientImport
import com.maamouriyati.app.data.I18n
import com.maamouriyati.app.data.ImportField
import com.maamouriyati.app.data.ImportSummary
import com.maamouriyati.app.util.Files
import com.maamouriyati.app.util.SheetReader

/**
 * استيراد بيانات العملاء من شيت Excel (.xlsx) أو CSV.
 * الشاشة بتقرا الملف، بتخمّن الأعمدة، وبتوري معاينة قبل أي كتابة في القاعدة.
 */
@Composable
fun ImportClientsScreen(
    vm: AppViewModel,
    startSheet: List<List<String>> = emptyList(),
    startFileName: String = ""
) {
    val repo = vm.repo
    val ctx = LocalContext.current
    var fileName by remember { mutableStateOf(startFileName) }
    var sheet by remember { mutableStateOf(startSheet) }
    var hasHeader by remember { mutableStateOf(startSheet.firstOrNull()?.let { ClientImport.guess(it).size >= 2 } ?: true) }
    var mapping by remember { mutableStateOf(startSheet.firstOrNull()?.let { ClientImport.guess(it) } ?: emptyMap()) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<ImportSummary?>(null) }
    var emptyFile by remember { mutableStateOf<java.io.File?>(null) }

    val saveEmpty = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        val f = emptyFile
        if (uri != null && f != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                message = I18n.t("اتحفظ الشيت الفاضي على الجهاز")
            } catch (e: Exception) {
                error = I18n.t("فشل حفظ الملف")
            }
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        error = ""
        message = ""
        result = null
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
            if (bytes.isEmpty()) {
                error = I18n.t("الملف فاضي")
                return@rememberLauncherForActivityResult
            }
            val read = SheetReader.read(bytes)
            val clean = read.rows.filter { row -> row.any { it.isNotBlank() } }
            if (clean.isEmpty()) {
                error = I18n.t("مفيش صفوف في الملف")
                return@rememberLauncherForActivityResult
            }
            fileName = displayName(ctx, uri)
            sheet = clean
            hasHeader = ClientImport.guess(clean.first()).size >= 2
            mapping = ClientImport.guess(clean.first())
        } catch (e: Exception) {
            sheet = emptyList()
            error = I18n.t("مقدرتش أقرا الملف. اتأكد إنه ملف Excel بصيغة xlsx أو CSV.")
        }
    }

    val labels = ClientImport.columnLabels(sheet.firstOrNull().orEmpty(), hasHeader)
    val importRows = ClientImport.rowsFrom(sheet, hasHeader, mapping)
    val preview = if (mapping[ImportField.NAME] != null && importRows.isNotEmpty()) {
        ClientImport.run(repo, importRows, true)
    } else null

    Screen(title = I18n.t("استيراد عملاء من Excel"), onBack = { vm.back() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            SectionCard(I18n.t("الملف")) {
                Text(
                    I18n.t("نزّل الشيت الفاضي، املاه، وبعدين ارفعه هنا. الأعمدة: اسم العميل، اسم الشركة، رقم التسجيل (الضريبي والسجل التجاري)، التليفون، العنوان، المأمورية، نوع الممول، نوع الإقرار."),
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    I18n.t("بيشتغل مع ملفات Excel بصيغة xlsx ومع CSV. ملفات xls القديمة لازم تتحفظ بصيغة xlsx الأول."),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { pick.launch("*/*") }, modifier = Modifier.fillMaxWidth()) {
                    Text(I18n.t("اختار ملف Excel"))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        try {
                            emptyFile = Files.templateSheet(ctx)
                            saveEmpty.launch(Files.TEMPLATE_FILE_NAME)
                        } catch (e: Exception) {
                            error = I18n.t("فشل تجهيز الشيت الفاضي")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(I18n.t("نزّل شيت فاضي")) }
                if (fileName.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    // اسم الملف بيتعرض باتجاه LTR عشان امتداد الملف ميتقلبش مع الاسم العربي
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
                    ) {
                        Text(fileName, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    Text(
                        I18n.t("عدد الصفوف في الملف: ") + sheet.size,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
            }

            if (sheet.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                SectionCard(I18n.t("أعمدة الشيت")) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(I18n.t("الصف الأول فيه عناوين"), fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Switch(checked = hasHeader, onCheckedChange = { hasHeader = it })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        I18n.t("اختار كل حقل بيقابله أنهي عمود في الشيت. اللي مش موجود سيب عليه «مش مستخدم»."),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    for (field in ImportField.values()) {
                        val selected = mapping[field]?.let { labels.getOrNull(it) }.orEmpty()
                        Text(
                            I18n.t(field.label) + if (field.required) " *" else "",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        DropdownField(
                            label = I18n.t("مش مستخدم"),
                            options = listOf(I18n.t("مش مستخدم")) + labels,
                            selected = selected,
                            onSelect = { choice ->
                                val idx = if (choice == I18n.t("مش مستخدم")) -1 else labels.indexOf(choice)
                                mapping = if (idx < 0) mapping - field else mapping + (field to idx)
                            }
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }

                if (mapping[ImportField.NAME] == null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        I18n.t("اختار عمود اسم العميل الأول."),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (preview != null) {
                    Spacer(Modifier.height(10.dp))
                    SectionCard(I18n.t("معاينة")) {
                        importRows.take(3).forEach { row ->
                            val parts = ImportField.values().mapNotNull { f ->
                                val v = row[f].orEmpty()
                                if (v.isBlank()) null else I18n.t(f.label) + ": " + v
                            }
                            Text(parts.joinToString(" • "), fontSize = 11.sp)
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    SectionCard(I18n.t("اللي هيحصل")) {
                        InfoRow(I18n.t("صفوف هتتقرا"), preview.rows.toString())
                        InfoRow(I18n.t("عملاء جداد"), preview.newClients.toString())
                        InfoRow(I18n.t("عملاء موجودين هيتكمّلوا"), preview.updatedClients.toString())
                        InfoRow(I18n.t("شركات جديدة"), preview.newCompanies.toString())
                        InfoRow(I18n.t("شركات هتتكمّل"), preview.updatedCompanies.toString())
                        InfoRow(I18n.t("صفوف من غير اسم (هتتخطى)"), preview.skipped.toString())
                        InfoRow(I18n.t("رقم تسجيل من غير اسم شركة"), preview.regNoWithoutCompany.toString())
                        Spacer(Modifier.height(6.dp))
                        Text(
                            I18n.t("الاستيراد بيكمّل اللي ناقص بس. أي بيانات موجودة عند العميل مش هتتغيّر."),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val done = ClientImport.run(repo, importRows, false)
                                result = done
                                message = I18n.t("خلص الاستيراد")
                                vm.bump()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(I18n.t("استورد")) }
                    }
                }
            }

            if (result != null) {
                Spacer(Modifier.height(10.dp))
                SectionCard(I18n.t("نتيجة الاستيراد")) {
                    InfoRow(I18n.t("عملاء جداد"), result!!.newClients.toString())
                    InfoRow(I18n.t("عملاء موجودين هيتكمّلوا"), result!!.updatedClients.toString())
                    InfoRow(I18n.t("شركات جديدة"), result!!.newCompanies.toString())
                    InfoRow(I18n.t("شركات هتتكمّل"), result!!.updatedCompanies.toString())
                    if (message.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(message, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { vm.top(); vm.go(Scr.Clients) }, modifier = Modifier.fillMaxWidth()) {
                        Text(I18n.t("العملاء"))
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** اسم الملف اللي المستخدم اختاره زي ما هو ظاهر في التطبيق اللي بعته. */
private fun displayName(ctx: android.content.Context, uri: Uri): String {
    return try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) ?: "" else ""
        } ?: uri.lastPathSegment.orEmpty()
    } catch (e: Exception) {
        uri.lastPathSegment.orEmpty()
    }
}
