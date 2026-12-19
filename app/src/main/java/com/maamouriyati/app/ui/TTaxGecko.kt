package com.maamouriyati.app.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.maamouriyati.app.data.EtaIdentity
import com.maamouriyati.app.data.I18n
import com.maamouriyati.app.data.PortalLogin
import com.maamouriyati.app.data.SavedLogin
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import java.util.UUID

/**
 * دخول بوابة الفاتورة الإلكترونية في GeckoView (محرك فايرفوكس).
 *
 * قراءة التوكن: البوابة بعد الدخول بترجع على
 * https://invoicing.eta.gov.eg/login#access_token=… — بنراقب تغيّر العنوان من
 * NavigationDelegate ونقرا التوكن من الـfragment.
 *
 * مهم: GeckoRuntime واحد بس لكل عملية (GeckoView بيرمي
 * IllegalStateException لو اتعمل أكتر من واحد). عشان كده بنحتفظ بيه في
 * GeckoRuntimeHolder ونعيد استخدامه كل مرة، وبنعمل GeckoSession جديدة كل مرة
 * ونقفلها لما الشاشة تتقفل.
 */
private object GeckoRuntimeHolder {
    private var runtime: GeckoRuntime? = null

    fun get(ctx: Context): GeckoRuntime {
        runtime?.let { return it }
        // تعبئة فورم الدخول بالحفظ مشتغّلة افتراضيًا، وبنفعّلها صريح عشان
        // ميبقاش سلوكها معتمد على نسخة المحرك.
        val settings = GeckoRuntimeSettings.Builder()
            .loginAutofillEnabled(true)
            .build()
        val created = GeckoRuntime.create(ctx.applicationContext, settings)
        // تخزين الدخول المحفوظ: المحرك بيسأل هنا قبل ما يعبّي فورم الدخول،
        // وبيسلّم هنا الباسورد اللي المستخدم كتبه وبعت الفورم.
        created.autocompleteStorageDelegate = PortalStorage(ctx.applicationContext)
        runtime = created
        return created
    }
}

/**
 * وصلة «احفظ كلمة المرور» مع محرك البوابة.
 *
 * - [onLoginFetch]: لو المستخدم معلّم التشيك بوكس وفيه دخول محفوظ، بنرجّع
 *   دخول واحد للمضيف المطلوب، والمحرك بيعبّي بيه الفورم لوحده.
 * - [onLoginSave]: لما المستخدم يبعت فورم الدخول، المحرك بيسلّمنا اليوزر
 *   والباسورد، فبنحفظهم مشفّرين — بشرط التشيك بوكس. من غير العلامة مفيش حفظ.
 * - أي استثناء هنا مبيوصلش للواجهة: الدخول بيكمل عادي.
 */
private class PortalStorage(private val app: Context) : Autocomplete.StorageDelegate {

    override fun onLoginFetch(domain: String): GeckoResult<Array<Autocomplete.LoginEntry>> {
        val none = GeckoResult.fromValue(emptyArray<Autocomplete.LoginEntry>())
        return try {
            if (!PortalLogin.isPortalHost(domain)) return none
            if (!PortalLogin.remember(app)) return none
            val saved = PortalLogin.load(app) ?: return none
            if (saved.username.isBlank() || saved.password.isBlank()) return none
            val entry = Autocomplete.LoginEntry.Builder()
                .origin("https://" + domain)
                .username(saved.username)
                .password(saved.password)
                .build()
            GeckoResult.fromValue(arrayOf(entry))
        } catch (e: Throwable) {
            none
        }
    }

    override fun onLoginSave(login: Autocomplete.LoginEntry) {
        try {
            if (!PortalLogin.remember(app)) return
            val host = PortalLogin.hostOf(login.origin)
            if (!PortalLogin.isPortalHost(host)) return
            val user = login.username
            val pass = login.password
            if (user.isBlank() || pass.isBlank()) return
            PortalLogin.save(app, SavedLogin(user, pass, login.origin))
        } catch (e: Throwable) {
            // الحفظ فشل: مش بنعمل حاجة، والدخول شغال عادي
        }
    }
}

/**
 * البوابة بتسأل المحرك «تحفظ الدخول ده؟» عن طريق prompt، ولو مفيش رد
 * المحرك بيعتبر السؤال مرفوض ومش بيبعت الدخول لـ[PortalStorage]. عشان كده
 * بنأكد طلب الحفظ هنا، والقرار الحقيقي (يحفظ ولا لأ) في [PortalStorage]
 * اللي بيقرا التشيك بوكس. باقي الأسئلة بتفضل زي ما كانت: مفيش رد.
 */
private class PortalPrompts : GeckoSession.PromptDelegate {

    override fun onLoginSave(
        session: GeckoSession,
        request: GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSaveOption>
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
        val option = request.options.firstOrNull() ?: return null
        return GeckoResult.fromValue(request.confirm(option))
    }

    override fun onLoginSelect(
        session: GeckoSession,
        request: GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSelectOption>
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
        val option = request.options.firstOrNull() ?: return null
        return GeckoResult.fromValue(request.confirm(option))
    }
}

@Composable
fun PortalGeckoDialog(
    onToken: (EtaIdentity.Token, String) -> Unit,
    onClose: () -> Unit
) {
    val lines = remember { mutableStateListOf<String>() }
    var showReport by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var attempts by remember { mutableStateOf(0) }
    var fatal by remember { mutableStateOf("") }
    val sessionRef = remember { mutableStateOf<GeckoSession?>(null) }

    val main = remember { Handler(Looper.getMainLooper()) }

    fun onUi(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    fun record(s: String) {
        onUi {
            if (lines.size > 40) lines.removeAt(0)
            lines.add(s)
        }
    }

    fun freshAuthorize(): String =
        EtaIdentity.authorizeUrl(UUID.randomUUID().toString(), UUID.randomUUID().toString())

    val startUrl = remember { freshAuthorize() }

    DisposableEffect(Unit) {
        onDispose {
            val s = sessionRef.value
            sessionRef.value = null
            if (s != null) {
                try {
                    s.close()
                } catch (_: Throwable) {
                }
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    I18n.t("دخول بوابة الفاتورة الإلكترونية"),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { showReport = !showReport }) {
                    Text(I18n.t("تقرير"), fontSize = 12.sp)
                }
                TextButton(onClick = onClose) { Text(I18n.t("إغلاق")) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (fatal.isNotBlank()) {
                    Text(
                        fatal,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                } else {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx: Context ->
                            val runtime = try {
                                GeckoRuntimeHolder.get(ctx)
                            } catch (e: Throwable) {
                                val msg = I18n.t("مش قادر أفتح محرك المتصفح: ") + (e.message ?: "")
                                fatal = msg
                                return@AndroidView TextView(ctx).apply {
                                    text = msg
                                    textSize = 13f
                                    setPadding(32, 32, 32, 32)
                                }
                            }
                            val session = GeckoSession()
                            session.promptDelegate = PortalPrompts()
                            sessionRef.value = session
                            val view = GeckoView(ctx)
                            val current = arrayOf("")

                            session.navigationDelegate = object : GeckoSession.NavigationDelegate {
                                override fun onLoadRequest(
                                    session: GeckoSession,
                                    request: GeckoSession.NavigationDelegate.LoadRequest
                                ): GeckoResult<AllowOrDeny>? {
                                    val url = request.uri
                                    current[0] = url
                                    if (!done) {
                                        record("load: " + short(url))
                                        if (url.startsWith(REDIRECT)) {
                                            val tok = EtaIdentity.parseTokens(url)
                                            if (tok != null) {
                                                done = true
                                                record("token: ok")
                                                val report = lines.joinToString("\n")
                                                onUi { onToken(tok, report) }
                                            } else {
                                                record("redirect without token")
                                            }
                                        }
                                    }
                                    return GeckoResult.allow()
                                }
                            }

                            session.progressDelegate = object : GeckoSession.ProgressDelegate {
                                override fun onPageStart(session: GeckoSession, url: String) {
                                    current[0] = url
                                    record("start: " + short(url))
                                }

                                override fun onPageStop(session: GeckoSession, success: Boolean) {
                                    record("stop success=" + success)
                                    if (done) return
                                    val u = current[0]
                                    record("at: " + short(u))
                                    if (u.startsWith("https://invoicing.eta.gov.eg") &&
                                        !u.contains("access_token") && attempts < 2
                                    ) {
                                        attempts++
                                        record("re-authorize #" + attempts)
                                        session.loadUri(freshAuthorize())
                                    }
                                }
                            }
                            session.open(runtime)
                            view.setSession(session)
                            session.loadUri(startUrl)
                            record("gecko: " + short(startUrl))
                            view
                        }
                    )
                }
                if (showReport) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        tonalElevation = 3.dp
                    ) {
                        Column(Modifier.padding(8.dp)) {
                            Text(
                                I18n.t("تقرير المحاولة"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                                Text(
                                    lines.joinToString("\n"),
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val REDIRECT = "https://invoicing.eta.gov.eg/login"

private fun short(s: String): String = if (s.length <= 100) s else s.take(100) + "…"
