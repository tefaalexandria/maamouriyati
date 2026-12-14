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

    /**
     * جرة كوكيز واحدة لكل التطبيق. من غيرها كنا بنقرا Set-Cookie بإيدينا ونبعت
     * هيدر Cookie مبني من عندنا، وأي كوكي (زي كوكي الـanti-forgery بتاع البوابة)
     * كان ممكن يضيع في الطريق، فالبوابة ترفض الطلب وترجّع صفحة الدخول تاني.
     * دلوقتي HttpURLConnection بيحفظ ويبعت الكوكيز بنفسه زي المتصفح.
     */
    private val cookieJar = java.net.CookieManager(null, java.net.CookiePolicy.ACCEPT_ALL)

    init { java.net.CookieHandler.setDefault(cookieJar) }
    private const val LOGIN = "/ETax/Account/Login"
    private const val CAPTCHA = "/ETax/DefaultCaptcha/Generate"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"

    /** صفحة الدخول: التوكن وقيمة الكابتشا. */
    data class LoginPage(val token: String, val captchaId: String, val cookies: String)

    /** حقل في صفحة بيانات الممول: اسم الحقل زي ما هو على الشاشة + قيمته. */
    data class Field(val label: String, val value: String)

    /** بيانات الممول زي ما ظهرت في صفحة البوابة بعد الدخول. */
    data class Profile(val url: String, val fields: List<Field>)

    /** صفحة بعد الدخول: العنوان النهائي + المحتوى + الجلسة بعد التحويلات. */
    data class Page(val url: String, val html: String, val cookies: String)

    sealed interface Result<out T> {
        data class Ok<T>(val value: T) : Result<T>
        data object NoNetwork : Result<Nothing>

        /** reason: no-form / http-404 / http-500 / not-image / empty / io / blocked */
        data class Failed(val reason: String) : Result<Nothing>
    }

    /** نتيجة محاولة الدخول. */
    sealed interface Login {
        /** نجاح + الجلسة + الصفحة اللي البوابة حوّلت عليها بعد الدخول. */
        data class Success(val cookies: String, val homeUrl: String = "") : Login

        /** الكابتشا اتقرت غلط — البوابة بترجّع نفس الصفحة برسالة. */
        data class CaptchaWrong(val hint: String = "") : Login

        /** اليوزر أو الباسورد مرفوض. */
        data object BadCredentials : Login

        /** البوابة رفضت المحاولة (صفحة OperationFailedPage) — كابتشا أو بيانات. */
        data object Rejected : Login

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
        // البوابة بترمي أي محاولة مرفوضة (كابتشا غلط أو بيانات غلط) على الصفحة دي
        if (finalUrl.contains("OperationFailed", ignoreCase = true)) return Login.Rejected
        val stillLogin = finalUrl.contains("/Account/Login", ignoreCase = true) ||
            lower.contains("captchainputtext")
        if (!stillLogin) return Login.Success("")
        val captchaError = lower.contains("captcha") && (
            lower.contains("incorrect") || lower.contains("invalid") || lower.contains("خطأ") ||
                lower.contains("غير صحيح") || lower.contains("غلط")
            )
        if (captchaError) return Login.CaptchaWrong(errorHint(body))
        val badPass = lower.contains("كلمة المرور") && (
            lower.contains("غير صحيح") || lower.contains("خطأ") || lower.contains("incorrect")
            )
        if (badPass) return Login.BadCredentials
        // رجع لنفس الصفحة من غير رسالة واضحة: بنعتبرها كابتشا غلط (الأكثر شيوعًا)
        return Login.CaptchaWrong(errorHint(body))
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
        c.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
        c.setRequestProperty("Upgrade-Insecure-Requests", "1")
        return c
    }

    private fun open(path: String, cookies: String?): HttpURLConnection = openUrl(BASE + path, cookies)

    /** يحوّل مسار نسبي من البوابة لعنوان كامل. */
    fun absolute(location: String): String = when {
        location.isBlank() -> ""
        location.startsWith("http") -> location
        location.startsWith("/") -> BASE + location
        else -> BASE + "/" + location
    }

    /** الحقول المهمة اللي بنتابعها، وكلماتها اللي بتدل عليها في صفحة البوابة. */
    val KEY_FIELDS: List<Pair<String, List<String>>> = listOf(
        "العنوان" to listOf("عنوان", "address"),
        "المأمورية" to listOf("مأمور", "office", "district"),
        "النشاط" to listOf("نشاط", "activity"),
        "تاريخ التسجيل" to listOf("تاريخ التسجيل", "registration date", "register date"),
        "الرقم القومي" to listOf("قومي", "national")
    )

    /** صفحة دخول أو صفحة فشل؟ لو آه يبقى الجلسة مش مفتوحة. */
    fun isLoginOrFailure(url: String): Boolean {
        val low = url.lowercase()
        return low.contains("/account/login") || low.contains("operationfailed") || low.contains("/account/logout")
    }

    /**
     * بيفتح صفحة داخل الجلسة ويمشي ورا التحويلات بنفسه (زي المتصفح)،
     * وبينضّم أي كوكيز جديدة، وبيرجع العنوان النهائي والمحتوى والجلسة.
     */
    fun fetchPage(url: String, cookies: String, maxHops: Int = 6): Result<Page> {
        return try {
            var current = absolute(url)
            var session = cookies
            var hops = 0
            while (hops <= maxHops) {
                val c = openUrl(current, session)
                val code = c.responseCode
                val jar = LinkedHashMap<String, String>()
                session.split("; ").forEach { kv ->
                    if (kv.contains('=')) jar[kv.substringBefore('=')] = kv.substringAfter('=', "")
                }
                collectCookies(c, jar)
                session = cookieHeader(jar)
                val loc = c.getHeaderField("Location").orEmpty()
                if (code in 300..399) {
                    c.disconnect()
                    if (loc.isBlank()) return Result.Failed("http-" + code)
                    current = absolute(loc)
                    hops++
                    continue
                }
                val html = if (code in 200..299) String(readAll(c.inputStream), Charsets.UTF_8) else ""
                c.disconnect()
                return if (code in 200..299) Result.Ok(Page(current, html, session))
                else Result.Failed("http-" + code)
            }
            Result.Failed("too-many-redirects")
        } catch (e: UnknownHostException) {
            Result.NoNetwork
        } catch (e: ConnectException) {
            Result.NoNetwork
        } catch (e: SocketTimeoutException) {
            Result.NoNetwork
        } catch (e: Exception) {
            Result.Failed("io")
        }
    }

    /** كلمات بتدل على صفحة بيانات الممول في قوائم البوابة بعد الدخول. */
    private val PROFILE_WORDS = listOf(
        "بيانات الممول", "بياناتي", "بياناتى", "الملف الضريبي", "الملف الضريبى", "ملف الممول",
        "بطاقة ضريبية", "البطاقة الضريبية", "بيانات التسجيل", "بيانات المنشأة", "بيانات اساسية",
        "taxpayer", "profile", "registration"
    )

    /** بيدوّر في صفحة البوابة بعد الدخول على لينكات بيانات الممول (أقصى ٦ لينكات). */
    fun findProfileLinks(html: String, baseUrl: String): List<String> {
        val out = LinkedHashSet<String>()
        Regex("<a[^>]+href=\"([^\"]+)\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL).findAll(html).forEach { m ->
            val href = m.groupValues[1]
            val low = href.lowercase()
            if (low.startsWith("#") || low.startsWith("javascript")) return@forEach
            if (low.contains("login") || low.contains("logout") || low.contains("operationfailed")) return@forEach
            val hay = clean(m.groupValues[2]).lowercase() + " " + low
            if (PROFILE_WORDS.any { hay.contains(it) }) out.add(absolute(href))
        }
        return out.take(6)
    }

    /**
     * بيستخرج أزواج (اسم الحقل، قيمته) من صفحة HTML بأكتر من شكل شائع:
     * عنصر class فيه label وبعده عنصر class فيه value، أو صف جدول بخليتين،
     * أو dt/dd، أو label وبعدها input/span/div فيه القيمة.
     */
    fun extractFields(html: String): List<Field> {
        val body = html
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
        val found = LinkedHashMap<String, String>()

        fun add(labelHtml: String, valueHtml: String) {
            val l = clean(labelHtml).trim().trimEnd(':', '\u061B').trim()
            val v = clean(valueHtml).trim()
            if (l.length < 2 || l.length > 60) return
            if (v.isBlank() || v.length > 200) return
            if (l == v) return
            if (found.containsKey(l)) return
            found[l] = v
        }

        // ١) عنصر class فيه label وبعده مباشرةً عنصر class فيه value/data
        val pairPatterns = listOf(
            Regex("<span[^>]*class=\"[^\"]*label[^\"]*\"[^>]*>([\\s\\S]*?)</span>\\s*<span[^>]*class=\"[^\"]*(?:value|data)[^\"]*\"[^>]*>([\\s\\S]*?)</span>"),
            Regex("<(?:div|p|label|td|th)[^>]*class=\"[^\"]*label[^\"]*\"[^>]*>([\\s\\S]*?)</(?:div|p|label|td|th)>\\s*<(?:div|span|p|td)[^>]*class=\"[^\"]*(?:value|data)[^\"]*\"[^>]*>([\\s\\S]*?)</(?:div|span|p|td)>")
        )
        pairPatterns.forEach { re ->
            re.findAll(body).forEach { m -> add(m.groupValues[1], m.groupValues[2]) }
        }

        // ٢) صفوف الجداول: خليتين = اسم الحقل وقيمته
        Regex("<tr[^>]*>([\\s\\S]*?)</tr>").findAll(body).forEach { row ->
            val cells = Regex("<t[dh][^>]*>([\\s\\S]*?)</t[dh]>")
                .findAll(row.groupValues[1]).map { it.groupValues[1] }.toList()
            if (cells.size == 2) add(cells[0], cells[1])
        }

        // ٣) dt/dd
        Regex("<dt[^>]*>([\\s\\S]*?)</dt>\\s*<dd[^>]*>([\\s\\S]*?)</dd>").findAll(body).forEach {
            add(it.groupValues[1], it.groupValues[2])
        }

        // ٤) label وبعدها input بقيمة أو span/div
        Regex("<label[^>]*>([\\s\\S]*?)</label>([\\s\\S]{0,400}?)(<input[^>]*value=\"([^\"]*)\"[^>]*>|<span[^>]*>([\\s\\S]*?)</span>|<div[^>]*>([\\s\\S]*?)</div>)")
            .findAll(body).forEach { m ->
                val v = m.groupValues[4].ifBlank { m.groupValues[5].ifBlank { m.groupValues[6] } }
                add(m.groupValues[1], v)
            }

        return found.map { Field(it.key, it.value) }
    }

    /**
     * المسار الكامل لبيانات الممول بعد الدخول:
     *  ١) بيفتح الصفحة اللي البوابة حوّلت عليها بعد الدخول وبيتأكد إنها مش صفحة دخول
     *     (ده تأكيد إن الجلسة اتفتحت فعلًا، مش مجرد رسالة نجاح).
     *  ٢) بيدوّر في قوائمها على لينكات بيانات الممول.
     *  ٣) بيقرا الحقول من أول صفحة فيها حقول واضحة.
     */
    fun fetchProfile(cookies: String, homeUrl: String): Result<Profile> {
        val home: Page = when (val h = fetchPage(homeUrl.ifBlank { BASE + "/ETax/" }, cookies)) {
            is Result.Ok -> h.value
            is Result.Failed -> return Result.Failed(h.reason)
            Result.NoNetwork -> return Result.NoNetwork
        }
        if (isLoginOrFailure(home.url)) return Result.Failed("session")
        val session = home.cookies.ifBlank { cookies }

        var best: Profile? = null
        findProfileLinks(home.html, home.url).forEach { link ->
            val pg = fetchPage(link, session)
            if (pg is Result.Ok && !isLoginOrFailure(pg.value.url)) {
                val f = extractFields(pg.value.html)
                if (f.isNotEmpty() && (best == null || f.size > best!!.fields.size)) {
                    best = Profile(pg.value.url, f)
                }
            }
        }
        if (best == null) {
            val f = extractFields(home.html)
            if (f.isNotEmpty()) best = Profile(home.url, f)
        }
        return if (best == null) Result.Failed("no-profile") else Result.Ok(best!!)
    }

    /** بيقرا كل كوكيز الرد (بأي شكل لحالة الحروف). لو نفس الاسم اتكرر، الأخير بيفضل. */
    private fun collectCookies(c: HttpURLConnection, into: MutableMap<String, String>) {
        val lines = ArrayList<String>()
        for ((k, v) in c.headerFields) {
            if (k != null && k.equals("Set-Cookie", ignoreCase = true)) lines.addAll(v)
        }
        if (lines.isEmpty()) c.getHeaderField("Set-Cookie")?.let { lines.add(it) }
        lines.forEach { line ->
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
    /** نتيجة جلب الصورة: البايتات + الكوكيز بعد الطلب (البوابة أحيانًا بتحدّثها هنا). */
    data class Captcha(val bytes: ByteArray, val cookies: String)

    fun fetchCaptcha(page: LoginPage): Result<Captcha> = try {
        val c = open(CAPTCHA + "?t=" + URLEncoder.encode(page.captchaId, "UTF-8"), page.cookies)
        // الهيدرين دول مهمين: من غير Referer البوابة بترجّع صورة "مرفوض".
        c.setRequestProperty("Referer", BASE + LOGIN)
        c.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
        val code = c.responseCode
        val type = c.contentType.orEmpty()
        val bytes = if (code in 200..299) readAll(c.inputStream) else ByteArray(0)
        // نضم كوكيز الرد للجلسة عشان الـPOST يمشي بنفس الجلسة اللي اتقرأت منها الصورة
        val merged = LinkedHashMap<String, String>()
        page.cookies.split("; ").forEach { kv ->
            if (kv.contains('=')) merged[kv.substringBefore('=')] = kv.substringAfter('=', "")
        }
        collectCookies(c, merged)
        val session = cookieHeader(merged)
        c.disconnect()
        when {
            code !in 200..299 -> Result.Failed("http-" + code)
            !type.startsWith("image/") -> Result.Failed("not-image")
            !isImage(bytes) -> Result.Failed("not-image")
            bytes.isEmpty() -> Result.Failed("empty")
            else -> Result.Ok(Captcha(bytes, session))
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
        val rejectedPage = location.contains("Login", ignoreCase = true) ||
            location.contains("OperationFailed", ignoreCase = true)
        if (code in 300..399 && !rejectedPage) {
            Login.Success(cookieHeader(cookies), absolute(location))
        } else {
            classifyLoginResponse(html, location.ifBlank { LOGIN })
        }
    } catch (e: Exception) {
        Login.Failed("io")
    }

    /**
     * بيطلّع نص رسالة الخطأ من صفحة البوابة (لو فيه)، عشان الشاشة تقول
     * اللي البوابة قالته بالظبط بدل تخمين.
     */
    fun errorHint(html: String): String {
        val patterns = listOf(
            Regex("<p[^>]*id=\"ErrorRecaptcha\"[^>]*>([\\s\\S]{0,200}?)</p>"),
            Regex("<[^>]*class=\"[^\"]*(?:error|alert|validation)[^\"]*\"[^>]*>([\\s\\S]{0,200}?)</"),
            Regex("<span[^>]*id=\"result[^\"]*\"[^>]*>([\\s\\S]{0,200}?)</span>")
        )
        for (re in patterns) {
            val m = re.find(html) ?: continue
            val t = clean(m.groupValues[1])
            if (t.isNotBlank() && t != "رمز خطا") return t.take(180)
        }
        return ""
    }

    /** بيحوّل HTML بسيط لنص عادي: بيفك الترميز ويشيل الوسوم والمسافات الزايدة. */
    private fun clean(html: String): String {
        val noTags = html.replace(Regex("<[^>]+>"), " ")
        val text = noTags
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        return text.replace(Regex("\\s+"), " ").trim()
    }
}
