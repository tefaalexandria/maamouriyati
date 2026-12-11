package com.maamouriyati.app.data

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

/**
 * جلسة على بوابة الخدمات الضريبية eservice.incometax.gov.eg.
 *
 * كل حساب بياخد جلسة لوحده (كوكيز لوحده). الخطوات:
 *  1) GET /ETax/Account/Login → توكن __RequestVerificationToken + قيمة الكابتشا المخفية + كوكيز
 *  2) GET /ETax/DefaultCaptcha/Generate?t=<القيمة> → صورة الكابتشا
 *  3) POST /ETax/Account/Login باليوزر والباسورد والكابتشا
 * مفيش أي بيانات بتتبعت لأي مكان غير البوابة نفسها.
 */
object EtaPortal {

    const val BASE = "https://eservice.incometax.gov.eg"
    private const val LOGIN = "/ETax/Account/Login"
    private const val CAPTCHA = "/ETax/DefaultCaptcha/Generate"
    private const val DECLARATIONS = "/ETax/IncomeCarTax/ShowDeclarationData"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"

    /** صفحة الدخول: التوكن وقيمة الكابتشا. */
    data class LoginPage(val token: String, val captchaId: String, val cookies: String)

    sealed interface Result<out T> {
        data class Ok<T>(val value: T) : Result<T>
        data object NoNetwork : Result<Nothing>
        data class Failed(val reason: String) : Result<Nothing>
    }

    /** نتيجة محاولة الدخول. */
    sealed interface Login {
        data class Success(val cookies: String) : Login
        /** الكابتشا اتقرت غلط — البوابة بترجّع نفس الصفحة برسالة. */
        data object CaptchaWrong : Login
        /** اليوزر أو الباسورد مرفوض. */
        data object BadCredentials : Login
        data class Failed(val reason: String) : Login
    }

    // ---------- قراءة الصفحة (منطق خالص بيتختبر) ----------

    /** بيلاقي توكن الفورم وقيمة الكابتشا من صفحة الدخول. */
    fun parseLoginPage(html: String): Pair<String, String>? {
        // الصفحة فيها أكتر من فورم، ولكل واحد توكنه. بناخد الفورم اللي فيه User_Name
        // (فورم الدخول بالحساب) وبنقرا التوكن والكابتشا بتوعه هو بالذات.
        val at = html.indexOf("name=\"User_Name\"")
        if (at < 0) return null
        val start = html.lastIndexOf("<form", at).coerceAtLeast(0)
        val end = html.indexOf("</form>", at).let { if (it < 0) html.length else it }
        val form = html.substring(start, end)
        val token = Regex("name=\"__RequestVerificationToken\"[^>]*value=\"([^\"]+)\"").find(form)?.groupValues?.get(1)
        val cap = Regex("name=\"CaptchaDeText\"[^>]*value=\"([^\"]+)\"").find(form)?.groupValues?.get(1)
        if (token.isNullOrBlank() || cap.isNullOrBlank()) return null
        return token to cap
    }

    /**
     * بيصنّف رد الدخول.
     * النجاح = البوابة ما رجّعتش فورم الدخول تاني (يعني عملت redirect للرئيسية).
     */
    fun classifyLoginResponse(body: String, finalUrl: String): Login {
        val lower = body.lowercase()
        val stillLogin = finalUrl.contains("/Account/Login", ignoreCase = true) ||
            lower.contains("captchainputtext")
        if (!stillLogin) return Login.Success("")
        val captchaError = lower.contains("captcha") && (
            lower.contains("incorrect") || lower.contains("invalid") || lower.contains("خطأ") ||
                lower.contains("غير صحيح") || lower.contains("غلط")
            )
        if (captchaError) return Login.CaptchaWrong
        val badPass = lower.contains("كلمة المرور") && (
            lower.contains("غير صحيح") || lower.contains("خطأ") || lower.contains("incorrect")
            )
        if (badPass) return Login.BadCredentials
        // رجع لنفس الصفحة من غير رسالة واضحة: بنعتبرها كابتشا غلط (الأكثر شيوعًا)
        return Login.CaptchaWrong
    }

    // ---------- الشبكة ----------

    private fun readAll(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        input.use { it.copyTo(out) }
        return out.toByteArray()
    }

    private fun open(path: String, cookies: String?): HttpURLConnection {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.connectTimeout = 20000
        c.readTimeout = 30000
        c.instanceFollowRedirects = false
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "ar,en")
        if (!cookies.isNullOrBlank()) c.setRequestProperty("Cookie", cookies)
        return c
    }

    private fun cookiesFrom(c: HttpURLConnection): String =
        c.headerFields["Set-Cookie"].orEmpty()
            .mapNotNull { it.substringBefore(';').takeIf { kv -> kv.contains('=') } }
            .joinToString("; ")

    fun fetchLoginPage(): Result<LoginPage> = try {
        val c = open(LOGIN, null)
        val html = String(readAll(c.inputStream), Charsets.UTF_8)
        val cookies = cookiesFrom(c)
        c.disconnect()
        val parsed = parseLoginPage(html)
        if (parsed == null) Result.Failed("no-form") else Result.Ok(LoginPage(parsed.first, parsed.second, cookies))
    } catch (e: UnknownHostException) {
        Result.NoNetwork
    } catch (e: ConnectException) {
        Result.NoNetwork
    } catch (e: SocketTimeoutException) {
        Result.NoNetwork
    } catch (e: Exception) {
        Result.Failed("io")
    }

    fun fetchCaptcha(page: LoginPage): Result<ByteArray> = try {
        val c = open(CAPTCHA + "?t=" + URLEncoder.encode(page.captchaId, "UTF-8"), page.cookies)
        val bytes = readAll(c.inputStream)
        c.disconnect()
        if (bytes.size < 200) Result.Failed("empty") else Result.Ok(bytes)
    } catch (e: Exception) {
        Result.Failed("io")
    }

    /** محاولة دخول واحدة بكابتشا مكتوبة. */
    fun login(page: LoginPage, username: String, password: String, captcha: String): Login = try {
        val body = buildString {
            append("User_Name=").append(URLEncoder.encode(username, "UTF-8"))
            append("&Password=").append(URLEncoder.encode(password, "UTF-8"))
            append("&CaptchaDeText=").append(URLEncoder.encode(page.captchaId, "UTF-8"))
            append("&CaptchaInputText=").append(URLEncoder.encode(captcha, "UTF-8"))
            append("&__RequestVerificationToken=").append(URLEncoder.encode(page.token, "UTF-8"))
            append("&RememberMe=false")
        }
        val c = open(LOGIN, page.cookies)
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        c.setRequestProperty("Referer", BASE + LOGIN)
        c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        val location = c.getHeaderField("Location").orEmpty()
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val html = if (stream != null) String(readAll(stream), Charsets.UTF_8) else ""
        val cookies = cookiesFrom(c)
        c.disconnect()
        if (code in 300..399 && !location.contains("Login", ignoreCase = true)) {
            Login.Success(if (cookies.isBlank()) page.cookies else cookies)
        } else {
            classifyLoginResponse(html, location.ifBlank { LOGIN })
        }
    } catch (e: Exception) {
        Login.Failed("io")
    }

    /** صفحة الإقرارات لممول بعد الدخول — بنحفظ الرد الخام لحد ما نتأكد من شكله. */
    fun fetchDeclarations(cookies: String): Result<String> = try {
        val c = open(DECLARATIONS, cookies)
        val html = String(readAll(c.inputStream), Charsets.UTF_8)
        c.disconnect()
        Result.Ok(html)
    } catch (e: Exception) {
        Result.Failed("io")
    }
}
