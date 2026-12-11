package com.maamouriyati.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maamouriyati.app.data.EtaPortal
import com.maamouriyati.app.data.I18n
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * T TAX — الدخول على بوابة الضرائب بحساب الممول وسحب بيانات إقراراته.
 * النسخة الحالية: حساب واحد، والكابتشا بيكتبها المستخدم بنفسه.
 */
@Composable
fun TTaxScreen(vm: AppViewModel) {
    val scope = rememberCoroutineScope()

    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var page by remember { mutableStateOf<EtaPortal.LoginPage?>(null) }
    var captchaBytes by remember { mutableStateOf<ByteArray?>(null) }
    var captcha by remember { mutableStateOf("") }
    var cookies by remember { mutableStateOf("") }
    var declarations by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun loadPage() {
        if (busy) return
        busy = true; failed = false; note = I18n.t("بيفتح صفحة الدخول...")
        scope.launch {
            when (val r = withContext(Dispatchers.IO) { EtaPortal.fetchLoginPage() }) {
                is EtaPortal.Result.Ok -> {
                    page = r.value
                    val cap = withContext(Dispatchers.IO) { EtaPortal.fetchCaptcha(r.value) }
                    if (cap is EtaPortal.Result.Ok) {
                        captchaBytes = cap.value
                        captcha = ""
                        note = I18n.t("اكتب الحروف اللي في الصورة")
                    } else {
                        note = I18n.t("مقدرتش أجيب صورة الكابتشا"); failed = true
                    }
                }
                EtaPortal.Result.NoNetwork -> { note = I18n.t("محتاج نت"); failed = true }
                else -> { note = I18n.t("البوابة مش بترد دلوقتي"); failed = true }
            }
            busy = false
        }
    }

    fun doLogin() {
        val p = page ?: return
        if (busy) return
        if (user.isBlank() || pass.isBlank()) { note = I18n.t("اكتب اسم المستخدم وكلمة المرور"); failed = true; return }
        if (captcha.trim().length != 4) { note = I18n.t("الكابتشا ٤ حروف"); failed = true; return }
        busy = true; failed = false; note = I18n.t("بيدخل على البوابة...")
        scope.launch {
            val res = withContext(Dispatchers.IO) { EtaPortal.login(p, user.trim(), pass, captcha.trim()) }
            when (res) {
                is EtaPortal.Login.Success -> {
                    cookies = res.cookies.ifBlank { p.cookies }
                    note = I18n.t("دخل. بيسحب بيانات الإقرارات...")
                    val d = withContext(Dispatchers.IO) { EtaPortal.fetchDeclarations(cookies) }
                    when (d) {
                        is EtaPortal.Result.Ok -> {
                            declarations = d.value
                            note = if (d.value.isBlank()) I18n.t("الصفحة رجعت فاضية") else I18n.t("وصلت صفحة الإقرارات")
                        }
                        else -> { note = I18n.t("الدخول نجح بس سحب الإقرارات فشل"); failed = true }
                    }
                }
                EtaPortal.Login.CaptchaWrong -> {
                    note = I18n.t("الكابتشا غلط. جرّب تاني")
                    failed = true
                    busy = false
                    loadPage()
                    return@launch
                }
                EtaPortal.Login.BadCredentials -> { note = I18n.t("اسم المستخدم أو كلمة المرور مرفوضة"); failed = true }
                else -> { note = I18n.t("الدخول فشل"); failed = true }
            }
            busy = false
        }
    }

    Screen(title = I18n.t("T TAX — بوابة الضرائب"), onBack = { vm.back() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            SectionCard(I18n.t("حساب الممول")) {
                Text(
                    I18n.t("بيانات الدخول بتتبعت لبوابة مصلحة الضرائب بس، ومش بتتخزن في التطبيق في النسخة دي."),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                TField(I18n.t("اسم المستخدم"), user, { user = it })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text(I18n.t("كلمة المرور")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { loadPage() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(I18n.t("افتح صفحة الدخول"))
                }
            }

            val bytes = captchaBytes
            if (bytes != null) {
                Spacer(Modifier.height(10.dp))
                SectionCard(I18n.t("الكابتشا")) {
                    val bmp = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = I18n.t("صورة الكابتشا"),
                            modifier = Modifier.fillMaxWidth().height(90.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TField(I18n.t("الحروف الأربعة"), captcha, { captcha = it.uppercase().take(4) })
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { doLogin() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text(I18n.t("ادخل"))
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = { loadPage() }, enabled = !busy) { Text(I18n.t("صورة تانية")) }
                }
            }

            if (note.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    note,
                    fontSize = 12.sp,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }

            if (declarations.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                SectionCard(I18n.t("صفحة الإقرارات")) {
                    Text(
                        I18n.t("دي الصفحة اللي رجعت من البوابة زي ما هي — لسه محتاجة تأكيد على حساب حقيقي."),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(declarations.take(4000), fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
