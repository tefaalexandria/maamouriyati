package com.maamouriyati.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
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
import androidx.compose.ui.layout.ContentScale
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
import java.nio.ByteBuffer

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
    var captchaBmp by remember { mutableStateOf<Bitmap?>(null) }
    var captcha by remember { mutableStateOf("") }
    var cookies by remember { mutableStateOf("") }
    var declarations by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var captchaProblem by remember { mutableStateOf("") }

    /** رسالة واضحة بدل مربع مكسور: كل سبب فشل ليه كلام مفهوم. */
    fun reasonText(r: EtaPortal.Result<*>): String = when (r) {
        is EtaPortal.Result.NoNetwork -> I18n.t("محتاج نت")
        is EtaPortal.Result.Failed -> when {
            r.reason.startsWith("http-404") -> I18n.t("البوابة رجعت صفحة مش موجودة (404)")
            r.reason.startsWith("http-5") -> I18n.t("البوابة فيها مشكلة دلوقتي (" + r.reason.removePrefix("http-") + ")")
            r.reason.startsWith("http-") -> I18n.t("البوابة رجعت خطأ (" + r.reason.removePrefix("http-") + ")")
            r.reason == "not-image" -> I18n.t("البوابة رجعت رد مش صورة")
            r.reason == "no-form" -> I18n.t("صفحة الدخول اتغيرت — مش لاقي فورم الدخول")
            r.reason == "empty" -> I18n.t("الصورة رجعت فاضية")
            else -> I18n.t("مشكلة في الاتصال بالبوابة")
        }
        is EtaPortal.Result.Ok -> ""
    }

    fun decodeCaptcha(bytes: ByteArray): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
        } else {
            @Suppress("DEPRECATION")
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    } catch (e: Exception) {
        null
    }

    /**
     * البوابة بترجّع صورة 200×70 سودا وعليها علامة X حمرا (لونين بس) لما الطلب
     * مرفوض أو لما نفس قيمة الكابتشا تتحاول تاني. الصورة الحقيقية فيها عشرات الألوان.
     */
    fun looksRejected(bmp: Bitmap): Boolean {
        val colors = HashSet<Int>()
        var x = 0
        while (x < bmp.width) {
            var y = 0
            while (y < bmp.height) {
                colors.add(bmp.getPixel(x, y))
                if (colors.size > 3) return false
                y += 5
            }
            x += 5
        }
        return colors.size <= 2
    }

    /** بيجيب صفحة دخول جديدة (وبالتالي قيمة كابتشا جديدة) وبعدها الصورة. */
    fun loadCaptcha(silent: Boolean = false) {
        if (busy) return
        busy = true; failed = false; captchaProblem = ""
        if (!silent) note = I18n.t("بيفتح صفحة الدخول...")
        scope.launch {
            var lastReason = ""
            var done = false
            // محاولتين: لو الصورة رجعت "مرفوضة" بنجرب جلسة جديدة مرة واحدة.
            for (attempt in 1..2) {
                when (val r = withContext(Dispatchers.IO) { EtaPortal.fetchLoginPage() }) {
                    is EtaPortal.Result.Ok -> {
                        page = r.value
                        when (val cap = withContext(Dispatchers.IO) { EtaPortal.fetchCaptcha(r.value) }) {
                            is EtaPortal.Result.Ok -> {
                                val bmp = withContext(Dispatchers.Default) { decodeCaptcha(cap.value) }
                                if (bmp == null) {
                                    lastReason = I18n.t("الصورة اللي رجعت مش مقروءة")
                                } else if (looksRejected(bmp)) {
                                    lastReason = I18n.t("البوابة رفضت طلب الصورة")
                                } else {
                                    captchaBmp = bmp
                                    captcha = ""
                                    note = I18n.t("اكتب الحروف اللي في الصورة")
                                    done = true
                                }
                            }
                            else -> lastReason = reasonText(cap)
                        }
                    }
                    else -> lastReason = reasonText(r)
                }
                if (done) break
                if (attempt == 1) withContext(Dispatchers.IO) { kotlinx.coroutines.delay(700) }
            }
            if (!done) {
                captchaBmp = null
                captchaProblem = if (lastReason.isBlank()) I18n.t("مقدرتش أجيب صورة الكابتشا") else lastReason
                note = captchaProblem
                failed = true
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
                        else -> {
                            note = I18n.t("الدخول نجح بس سحب الإقرارات فشل: ") + reasonText(d)
                            failed = true
                        }
                    }
                }
                EtaPortal.Login.CaptchaWrong -> {
                    note = I18n.t("الكابتشا غلط. بجيب صورة جديدة...")
                    failed = true
                    busy = false
                    loadCaptcha(silent = true)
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
                Button(onClick = { loadCaptcha() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(I18n.t("افتح صفحة الدخول"))
                }
            }

            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("الكابتشا")) {
                val bmp = captchaBmp
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = I18n.t("صورة الكابتشا"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(90.dp)
                    )
                } else {
                    Text(
                        if (captchaProblem.isNotBlank()) captchaProblem else I18n.t("دوس «افتح صفحة الدخول» الأول عشان تظهر الصورة"),
                        fontSize = 12.sp,
                        color = if (captchaProblem.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                TField(I18n.t("الحروف الأربعة"), captcha, { captcha = it.uppercase().take(4) })
                Spacer(Modifier.height(8.dp))
                Button(onClick = { doLogin() }, enabled = !busy && bmp != null, modifier = Modifier.fillMaxWidth()) {
                    Text(I18n.t("ادخل"))
                }
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { loadCaptcha(silent = true) }, enabled = !busy) {
                    Text(I18n.t("صورة تانية"))
                }
                if (busy) {
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
