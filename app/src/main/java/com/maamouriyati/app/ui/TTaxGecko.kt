package com.maamouriyati.app.ui

import android.content.Context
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
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import java.util.UUID

/**
 * دخول بوابة الفاتورة الإلكترونية في GeckoView (محرك فايرفوكس).
 *
 * السبب: WebView بتاع النظام بيرسم خلفية الصفحة بس ومش بيرسم الفورم على أجهزة
 * شاومي عندنا، وGeckoView محرك كامل ومختلف واتأكدنا إنه بيرسم ويسجّل دخول.
 *
 * قراءة التوكن: البوابة بعد الدخول بترجع على
 * https://invoicing.eta.gov.eg/login#access_token=… — بنراقب تغيّر العنوان من
 * NavigationDelegate ونقرا التوكن من الـfragment. ولو الدخول خلّص على الصفحة
 * الرئيسية بدل الـcallback، بنعيد طلب authorize على نفس الجلسة (مرة واحدة)
 * عشان البوابة ترجّع التوكن في اللينك.
 */
@Composable
fun PortalGeckoDialog(
    onToken: (EtaIdentity.Token, String) -> Unit,
    onClose: () -> Unit
) {
    val lines = remember { mutableStateListOf<String>() }
    var showReport by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var attempts by remember { mutableStateOf(0) }

    fun record(s: String) {
        if (lines.size > 40) lines.removeAt(0)
        lines.add(s)
    }

    fun freshAuthorize(): String =
        EtaIdentity.authorizeUrl(UUID.randomUUID().toString(), UUID.randomUUID().toString())

    val startUrl = remember { freshAuthorize() }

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
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx: Context ->
                        val runtime = GeckoRuntime.create(ctx)
                        val session = GeckoSession()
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
                                            onToken(tok, lines.joinToString("\n"))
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
                                // الدخول خلّص على صفحة البوابة من غير توكن؟
                                // نعيد طلب authorize على نفس الجلسة عشان اللينك يرجع بالتوكن.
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
