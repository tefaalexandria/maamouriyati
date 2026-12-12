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
 *
 * ملاحظة مهمة عن الكابتشا (اتأكدت منها على البوابة الحقيقية):
 *  - طلب صورة الكابتشا لازم يبعت هيدر `Referer` بصفحة الدخول، وإلا البوابة بترجّع
 *    صورة 200×70 سودا وعليها علامة X حمرا (صورة "مرفوض") بدل الكابتشا الحقيقية.
 *  - كل قيمة `t` بتشتغل مرة واحدة؛ إعادة الطلب بنفس القيمة بترجّع صورة المرفوض.
 *    فالصورة الجديدة لازم `t` جديد من صفحة الدخول.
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

        /** reason: no-form / http-404 / http-500 / not-image / empty / io / blocked */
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

    /** هل البايتات دي صورة حقيقية؟ (علامة الصيغة في أول الملف). */
    fun isImage(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        val png = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        val gif = bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()
        val jpg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
        val bmp = bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()
        val webp = bytes.size > 12 && bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        return png || gif || jpg || bmp || webp
    }

    // ---------- الشبكة ----------

    private fun readAll(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        input.use { it.copyTo(out) }
        return out.toByteArray()
    }

    private fun openUrl(url: String, cookies: String?): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20000
        c.readTimeout = 30000
        c.instanceFollowRedirects = false
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "ar,en")
        c.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        if (!cookies.isNullOrBlank()) c.setRequestProperty("Cookie", cookies)
        return c
    }

    private fun open(path: String, cookies: String?): HttpURLConnection = openUrl(BASE + path, cookies)

    /** بيقرا كل كوكيز الرد. لو نفس الاسم اتكرر، الأخير هو اللي بيفضل. */
    private fun collectCookies(c: HttpURLConnection, into: MutableMap<String, String>) {
        c.headerFields["Set-Cookie"].orEmpty().forEach { line ->
            val kv = line.substringBefore(';')
            val name = kv.substringBefore('=')
            val value = kv.substringAfter('=', "")
            if (name.isNotBlank() && kv.contains('=')) into[name] = value
        }
    }

    private fun cookieHeader(map: Map<String, String>): String =
        map.entries.joinToString("; ") { it.key + "=" + it.value }

    /**
     * بيفتح صفحة الدخول. بيمشي ورا التحويلات بنفسه عشان يجمع كوكيز
     * البوابة (فيه كوكيز بتيجي من خطوات التحويل، ومن غيرها الكابتشا بترجع مرفوضة).
     */
    fun fetchLoginPage(): Result<LoginPage> = try {
        val cookies = LinkedHashMap<String, String>()
        var url = BASE + LOGIN
        var html = ""
        var status = 0
        var hops = 0
        while (hops < 6) {
            val c = openUrl(url, cookieHeader(cookies).ifBlank { null })
            status = c.responseCode
            collectCookies(c, cookies)
            if (status in 300..399) {
                val loc = c.getHeaderField("Location").orEmpty()
                c.disconnect()
                if (loc.isBlank()) break
                url = when {
                    loc.startsWith("http") -> loc
                    loc.startsWith("/") -> BASE + loc
                    else -> BASE + "/" + loc
                }
                hops++
                continue
            }
            if (status in 200..299) html = String(readAll(c.inputStream), Charsets.UTF_8)
            c.disconnect()
            break
        }
        if (status !in 200..299) {
            Result.Failed("http-" + status)
        } else {
            val parsed = parseLoginPage(html)
            if (parsed == null) Result.Failed("no-form")
            else Result.Ok(LoginPage(parsed.first, parsed.second, cookieHeader(cookies)))
        }
    } catch (e: UnknownHostException) {
        Result.NoNetwork
    } catch (e: ConnectException) {
        Result.NoNetwork
    } catch (e: SocketTimeoutException) {
        Result.NoNetwork
    } catch (e: Exception) {
        Result.Failed("io")
    }

    /**
     * بيجيب صورة الكابتشا للصفحة دي. كل `t` بتشتغل مرة واحدة، فلو عايز صورة
     * تانية لازم تجيب صفحة دخول جديدة (`fetchLoginPage`) وتستخدم نتيجتها هنا.
     */
    fun fetchCaptcha(page: LoginPage): Result<ByteArray> = try {
        val c = open(CAPTCHA + "?t=" + URLEncoder.encode(page.captchaId, "UTF-8"), page.cookies)
        // الهيدرين دول مهمين: من غير Referer البوابة بترجّع صورة "مرفوض".
        c.setRequestProperty("Referer", BASE + LOGIN)
        c.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
        val code = c.responseCode
        val type = c.contentType.orEmpty()
        val bytes = if (code in 200..299) readAll(c.inputStream) else ByteArray(0)
        c.disconnect()
        when {
            code !in 200..299 -> Result.Failed("http-" + code)
            !type.startsWith("image/") -> Result.Failed("not-image")
            !isImage(bytes) -> Result.Failed("not-image")
            bytes.isEmpty() -> Result.Failed("empty")
            else -> Result.Ok(bytes)
        }
    } catch (e: UnknownHostException) {
        Result.NoNetwork
    } catch (e: ConnectException) {
        Result.NoNetwork
    } catch (e: SocketTimeoutException) {
        Result.NoNetwork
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
        c.setRequestProperty("Origin", BASE)
        c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        val location = c.getHeaderField("Location").orEmpty()
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val html = if (stream != null) String(readAll(stream), Charsets.UTF_8) else ""
        val cookies = LinkedHashMap<String, String>()
        page.cookies.split("; ").forEach { kv ->
            if (kv.contains('=')) cookies[kv.substringBefore('=')] = kv.substringAfter('=', "")
        }
        collectCookies(c, cookies)
        c.disconnect()
        if (code in 300..399 && !location.contains("Login", ignoreCase = true)) {
            Login.Success(cookieHeader(cookies))
        } else {
            classifyLoginResponse(html, location.ifBlank { LOGIN })
        }
    } catch (e: Exception) {
        Login.Failed("io")
    }

    /** صفحة الإقرارات لممول بعد الدخول — بنحفظ الرد الخام لحد ما نتأكد من شكله. */
    fun fetchDeclarations(cookies: String): Result<String> = try {
        val c = open(DECLARATIONS, cookies)
        val code = c.responseCode
        val html = if (code in 200..299) String(readAll(c.inputStream), Charsets.UTF_8) else ""
        c.disconnect()
        if (code !in 200..299) Result.Failed("http-" + code) else Result.Ok(html)
    } catch (e: Exception) {
        Result.Failed("io")
    }
}
