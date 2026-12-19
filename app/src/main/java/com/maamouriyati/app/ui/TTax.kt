package com.maamouriyati.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maamouriyati.app.data.EtaApi
import com.maamouriyati.app.data.EtaIdentity
import com.maamouriyati.app.data.EtaLookup
import com.maamouriyati.app.data.EtaPortal
import com.maamouriyati.app.data.I18n
import com.maamouriyati.app.data.PortalLogin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * T TAX — الدخول على بوابة الفاتورة الإلكترونية وجلب بيانات الممول.
 *
 * الفلو المباشر: صفحة الدخول → POST بالحقول المخفية → اختيار الممول لو ظهرت →
 * إعادة طلب authorize على نفس الجلسة → التوكن من لينك الرجوع.
 * بعد الدخول: رقم التسجيل → /api/v1/taxpayers/core/{rin} → كل الحقول بأسماء عربية.
 */
@Composable
fun TTaxScreen(vm: AppViewModel, bottomBar: @Composable () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    var token by remember { mutableStateOf<EtaIdentity.Token?>(null) }
    var showGecko by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf("") }

    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }

    var trn by remember { mutableStateOf("") }
    var savePassword by remember { mutableStateOf(PortalLogin.remember(ctx)) }
    var fields by remember { mutableStateOf(listOf<EtaPortal.Field>()) }
    var raw by remember { mutableStateOf("") }
    var fieldsUrl by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf("") }
    var addedClient by remember { mutableStateOf(false) }

    fun fieldValue(label: String): String =
        fields.firstOrNull { it.label == label }?.value.orEmpty()

    /** بيضيف الممول اللي اتجاب من البوابة كعميل في قايمة المكتب. */
    fun addAsClient() {
        val number = EtaLookup.normalize(trn)
        if (number.isBlank() || fields.isEmpty()) {
            note = I18n.t("اجلب بيانات الممول الأول")
            failed = true
            return
        }
        val existing = vm.repo.clients().firstOrNull {
            EtaLookup.normalize(it.taxNo) == number && number.isNotBlank()
        }
        if (existing != null) {
            note = I18n.t("العميل موجود بالفعل: ") + existing.name
            failed = true
            return
        }
        val card = if (raw.isNotBlank()) EtaApi.card(raw) else EtaApi.TaxpayerCard()
        val name = card.displayName
            .ifBlank { fieldValue(I18n.t("الاسم (عربي)")) }
            .ifBlank { number }
        val address = listOf(card.address, card.governorate).filter { it.isNotBlank() }
            .joinToString(" - ")
            .ifBlank { fieldValue(I18n.t("العنوان")) }
        val saved = vm.repo.saveClient(
            com.maamouriyati.app.data.Client(
                name = name,
                taxNo = number,
                phone = card.phone.ifBlank { fieldValue(I18n.t("التليفون")) },
                address = address,
                type = card.taxpayerType,
                mandate = card.taxOffice,
                activity = card.activity,
                sector = card.sector,
                taxStatus = card.status,
                taxFileNo = card.taxFileNumber,
                governorate = card.governorate
            )
        )
        if (saved > 0) {
            addedClient = true
            vm.bump()
            note = I18n.t("تمت إضافة العميل: ") + name
            failed = false
        } else {
            note = I18n.t("مش قادر أضيف العميل — جرّب تاني")
            failed = true
        }
    }

    fun copy(label: String, value: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        copied = label
    }

    fun fetchTaxpayer() {
        val t = token
        if (t == null) {
            note = I18n.t("محتاج تدخل الأول")
            failed = true
            return
        }
        val number = EtaLookup.normalize(trn)
        if (number.length < 6) {
            note = I18n.t("اكتب رقم تسجيل صحيح")
            failed = true
            return
        }
        if (busy) return
        busy = true; failed = false
        fields = emptyList(); raw = ""; copied = ""; addedClient = false
        note = I18n.t("بجيب بيانات الممول من البوابة...")
        scope.launch {
            try {
                val res = withContext(Dispatchers.IO) { EtaApi.taxpayer(number, t) }
                when (res) {
                    is EtaPortal.Result.Ok -> {
                        fields = res.value.fields
                        raw = res.value.json
                        fieldsUrl = EtaIdentity.API_BASE + "/api/v1/taxpayers/core/" + number
                        note = I18n.t("بيانات الممول اتجابت من البوابة")
                    }
                    is EtaPortal.Result.Failed -> {
                        note = I18n.t("مش قادر أجيب بيانات الممول: ") + res.reason
                        failed = true
                    }
                    EtaPortal.Result.NoNetwork -> {
                        note = I18n.t("محتاج نت")
                        failed = true
                    }
                }
            } catch (e: Throwable) {
                note = I18n.t("حصلت مشكلة غير متوقعة — جرّب تاني")
                failed = true
            } finally {
                busy = false
            }
        }
    }

    if (showGecko) {
        PortalGeckoDialog(
            onToken = { t, log ->
                token = t
                report = log
                showGecko = false
                note = I18n.t("تم الدخول على البوابة. اكتب رقم التسجيل واطلب بيانات الممول.")
                failed = false
            },
            onClose = { showGecko = false }
        )
        return
    }

    Screen(title = I18n.t("استعلام"), onBack = { vm.back() }, bottomBar = bottomBar) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {

            SectionCard(I18n.t("حساب بوابة الفاتورة الإلكترونية")) {
                Text(
                    I18n.t("الدخول بيحصل جوه صفحة البوابة نفسها (محرك GeckoView). تكتب إيميلك وكلمة المرور وتختار الممول لو ظهرت شاشته. علّم «احفظ كلمة المرور» لو عايز التطبيق يفتكرها لك."),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = savePassword,
                        onCheckedChange = { on ->
                            savePassword = on
                            // إلغاء التفعيل بيمسح المحفوظ على طول
                            PortalLogin.setRemember(ctx, on)
                        }
                    )
                    Text(I18n.t("احفظ كلمة المرور"), fontSize = 13.sp)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { showGecko = true },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (token == null) I18n.t("دخول على البوابة") else I18n.t("دخول من جديد"))
                }
                if (token != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        I18n.t("تم الدخول على البوابة. اكتب رقم التسجيل واطلب بيانات الممول."),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (report.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = { copy(I18n.t("تقرير المحاولة"), report) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text(
                            if (copied == I18n.t("تقرير المحاولة")) I18n.t("اتنسخ") else I18n.t("انسخ تقرير المحاولة"),
                            fontSize = 11.sp
                        )
                    }
                }
                val vInfo = remember {
                    try {
                        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
                        "v" + pi.versionName + " (" + pi.versionCode + ")"
                    } catch (e: Throwable) { "" }
                }
                Spacer(Modifier.height(4.dp))
                Text(vInfo, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("بيانات الممول")) {
                Text(
                    I18n.t("اكتب رقم التسجيل اللي عايز بياناته. محتاج تدخل الأول عشان البوابة ترجّع البيانات."),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                TField(
                    I18n.t("رقم التسجيل المطلوب الحصول على بياناته"),
                    trn,
                    { trn = it },
                    keyboardType = KeyboardType.Number
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { fetchTaxpayer() },
                    enabled = !busy && token != null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (busy) I18n.t("بجيب...") else I18n.t("جلب بيانات الممول"))
                }

                if (fields.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    fields.forEach { f ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                f.label + ":",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(f.value, fontSize = 12.sp, modifier = Modifier.weight(1.5f))
                            TextButton(
                                onClick = { copy(f.label, f.value) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    if (copied == f.label) I18n.t("اتنسخ") else I18n.t("انسخ"),
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { addAsClient() },
                        enabled = !addedClient,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (addedClient) I18n.t("العميل اتضاف") else I18n.t("أضيفه كعميل"))
                    }
                    if (fieldsUrl.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(fieldsUrl, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (note.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    note,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
