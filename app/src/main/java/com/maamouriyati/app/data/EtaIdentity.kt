package com.maamouriyati.app.data

import java.util.UUID
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

/**
 * الدخول على بوابة الفاتورة الإلكترونية id.eta.gov.eg.
 *
 * البوابة دي IdentityServer (OIDC) مش ASP.NET زي eservice:
 *  1) GET /connect/authorize?... → بتحوّل على /Account/Login?ReturnUrl=…
 *     صفحة الدخول فيها: ReturnUrl و DeviceId (مخفيين) + Username (إيميل) + Password
 *     + __RequestVerificationToken. مفيش كابتشا.
 *  2) POST /Account/Login بالحقول دي → 302 على /connect/authorize/callback…
 *     → 302 على https://invoicing.eta.gov.eg/login#id_token=…&access_token=…
 *     التوكنز بترجع في الـfragment بعد الـ# (implicit flow).
 *  3) بعد كده البيانات بتتجاب من https://api-portal.invoicing.eta.gov.eg
 *     بالهيدر Authorization: Bearer <access_token>.
 *
 * كل الأرقام والمسارات دي مأخوذة من صفحة البوابة نفسها ومن config.js بتاع
 * الموقع (client_id وscope وapi base)، مش من التخمين.
 */
object EtaIdentity {

    const val AUTHORITY = "https://id.eta.gov.eg"
    const val CLIENT_ID = "9A029E3B-7403-4B25-8850-AB67E1FD92AB"
    const val REDIRECT_URI = "https://invoicing.eta.gov.eg/login"
    const val SCOPE = "openid profile publicportals.bff.api"
    const val API_BASE = "https://api-portal.invoicing.eta.gov.eg"

    private const val LOGIN = "/Account/Login"
    // UA كامل زي كروم أندرويد الحقيقي — البوابة ورا F5 ASM وUA مش متعارف عليه بيتفلتر.
    private const val UA =
        "Mozilla/5.0 (Linux; Android 13; SM-G991B) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0.0.0 Mobile Safari/537.36"

    /**
     * جرة كوكيز خاصة بالكائن ده: بنقرا كل Set-Cookie من كل رد (بما فيهم التحويلات)
     * وبنبعتها في كل طلب. مش معتمدين على CookieHandler العام لأن EtaPortal بينادي
     * setDefault كمان وبيلغي جرة التاني.
     */
    private val jar = java.util.LinkedHashMap<String, String>()

    private fun jarHeader(): String = jar.entries.joinToString("; ") { it.key + "=" + it.value }

    private fun storeCookies(c: HttpURLConnection) {
        try {
            val sets = c.headerFields.entries
                .filter { it.key != null && it.key.equals("Set-Cookie", true) }
                .flatMap { it.value.orEmpty() }
            sets.forEach { raw ->
                val nv = raw.substringBefore(';').trim()
                val name = nv.substringBefore('=', "").trim()
                val value = nv.substringAfter('=', "").trim()
                if (name.isNotEmpty()) jar[name] = value
            }
        } catch (e: Exception) {
            // نتجاهل أي رد مش مفهوم
        }
    }

    /** التوكنز اللي رجعت من البوابة. */
    data class Token(val accessToken: String, val idToken: String, val expiresIn: Int, val tokenType: String)

    /** نتيجة محاولة الدخول. */
    sealed interface Login {
        data class Success(val token: Token) : Login

        /** بيانات الدخول مرفوضة (البوابة رجّعتنا لصفحة الدخول) — ومعه تفاصيل آخر الردود. */
        data class Rejected(val detail: String = "") : Login

        /** البوابة طلبت خطوة زيادة (كود تأكيد/تسجيل جهاز). */
        data class NeedsStep(val url: String) : Login

        /** البوابة طلبت اختيار الممول (الحساب بيمثل أكتر من ممول). */
        data class NeedsTaxpayer(val choice: TaxpayerChoice) : Login

        data class Failed(val reason: String, val body: String = "") : Login
        data object NoNetwork : Login
    }

    /**
     * صفحة الدخول: التوكن المخفي وقيمة ReturnUrl، وكمان عنوان الإرسال (action)
     * وكل الحقول اللي في الفورم — عشان نبعت الـPOST بنفس شكل المتصفح بالظبط.
     */
    data class LoginPage(
        val requestToken: String,
        val returnUrl: String,
        val action: String = AUTHORITY + LOGIN,
        val fields: List<FormField> = emptyList()
    )

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    /** لينك الـauthorize اللي بيبدأ منه الفلو. */
    fun authorizeUrl(state: String, nonce: String): String =
        AUTHORITY + "/connect/authorize?client_id=" + enc(CLIENT_ID) +
            "&redirect_uri=" + enc(REDIRECT_URI) +
            "&response_type=" + enc("id_token token") +
            "&scope=" + enc(SCOPE) +
            "&state=" + enc(state) +
            "&nonce=" + enc(nonce)

    /** بيقرا توكنز البوابة من لينك الرجوع (fragment أو query). */
    fun parseTokens(location: String): Token? {
        if (location.isBlank()) return null
        val part = when {
            location.contains('#') -> location.substringAfter('#')
            location.contains('?') -> location.substringAfter('?')
            else -> return null
        }
        val map = HashMap<String, String>()
        part.split('&').forEach { kv ->
            if (kv.contains('=')) {
                map[kv.substringBefore('=')] = java.net.URLDecoder.decode(kv.substringAfter('='), "UTF-8")
            }
        }
        val access = map["access_token"].orEmpty()
        if (access.isBlank()) return null
        return Token(
            accessToken = access,
            idToken = map["id_token"].orEmpty(),
            expiresIn = map["expires_in"]?.toIntOrNull() ?: 0,
            tokenType = map["token_type"].orEmpty().ifBlank { "Bearer" }
        )
    }

    /** بيفك ترميز HTML في قيم الحقول (&amp; وخلافه). */
    fun unescape(v: String): String = v
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")

    /**
     * بيلاقي فورم الدخول (action + كل الحقول) وتوكن الـanti-forgery وReturnUrl.
     * مهم: ReturnUrl في الصفحة بييجي فيه &amp; بدل &، ولازم نفك الترميز قبل ما نبعته،
     * وإلا البوابة تشوفه لينك رجوع غلط وترفض الدخول.
     */
    fun parseLoginPage(html: String): LoginPage? = parseLoginPage(html, AUTHORITY + LOGIN)

    fun parseLoginPage(html: String, baseUrl: String): LoginPage? {
        val seg = formSegment(html, "Password") ?: formSegment(html, "Username") ?: html
        val actionRaw = unescape(
            Regex("action=\"([^\"]*)\"").find(seg)?.groupValues?.get(1).orEmpty()
        )
        val action = when {
            actionRaw.isBlank() -> baseUrl
            actionRaw.startsWith("http") -> actionRaw
            actionRaw.startsWith("/") -> AUTHORITY + actionRaw
            else -> AUTHORITY + "/" + actionRaw
        }
        val fields = parseInputs(seg)
        val token = fields.firstOrNull { it.name == "__RequestVerificationToken" }?.value
            ?: Regex("name=\"__RequestVerificationToken\"[^>]*value=\"([^\"]+)\"")
                .find(html)?.groupValues?.get(1)?.let { unescape(it) }
            ?: return null
        val ret = fields.firstOrNull { it.name == "ReturnUrl" }?.value
            ?: Regex("name=\"ReturnUrl\"[^>]*value=\"([^\"]*)\"")
                .find(html)?.groupValues?.get(1)?.let { unescape(it) }.orEmpty()
        return LoginPage(unescape(token), ret, action, fields)
    }

    /** أول <form> في الصفحة اللي فيه حقل بالاسم ده (أو أول فورم خالص). */
    private fun formSegment(html: String, marker: String): String? {
        var at = html.indexOf("<form")
        var first: String? = null
        while (at >= 0) {
            val end = html.indexOf("</form>", at).let { if (it < 0) html.length else it }
            val seg = html.substring(at, end)
            if (first == null) first = seg
            if (seg.contains("name=\"" + marker + "\"", ignoreCase = true)) return seg
            at = html.indexOf("<form", end)
        }
        return first
    }

    /** كل <input> في جزء HTML (اسم + قيمة)، ما عدا أزرار الإرسال. */
    private fun parseInputs(seg: String): List<FormField> =
        Regex("<input[^>]*>").findAll(seg).mapNotNull { m ->
            val tag = m.value
            val name = Regex("name=\"([^\"]+)\"").find(tag)?.groupValues?.get(1)
                ?: return@mapNotNull null
            val type = Regex("type=\"([^\"]*)\"").find(tag)?.groupValues?.get(1).orEmpty()
            if (type.equals("submit", true) || type.equals("button", true)) return@mapNotNull null
            val value = Regex("value=\"([^\"]*)\"").find(tag)?.groupValues?.get(1).orEmpty()
            FormField(name, unescape(value))
        }.toList()

    /**
     * البوابة طلبت خطوة زيادة؟ (كود على الإيميل/الموبايل، أو تسجيل جهاز)
     * بنعرفها من العنوان اللي اتحوّلنا عليه.
     */
    fun needsStep(url: String): Boolean {
        val low = url.lowercase()
        return listOf("otp", "verificationcode", "verifydevice", "device", "mfa", "twofactor", "confirm")
            .any { low.contains(it) } && !low.contains("/account/login")
    }

    private fun readAll(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        input.use { it.copyTo(out) }
        return out.toByteArray()
    }

    private fun openUrl(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20000
        c.readTimeout = 30000
        c.instanceFollowRedirects = false
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "ar,en")
        c.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        c.setRequestProperty("Upgrade-Insecure-Requests", "1")
        c.setRequestProperty("sec-ch-ua", "\"Chromium\";v=\"120\", \"Not:A-Brand\";v=\"99\"")
        c.setRequestProperty("sec-ch-ua-mobile", "?1")
        c.setRequestProperty("sec-ch-ua-platform", "\"Android\"")
        c.setRequestProperty("Sec-Fetch-Site", "same-origin")
        c.setRequestProperty("Sec-Fetch-Mode", "navigate")
        c.setRequestProperty("Sec-Fetch-Dest", "document")
        c.setRequestProperty("Sec-Fetch-User", "?1")
        c.setRequestProperty("Cache-Control", "max-age=0")
        val cookies = jarHeader()
        if (cookies.isNotBlank()) c.setRequestProperty("Cookie", cookies)
        return c
    }

    private fun absolute(location: String): String = when {
        location.isBlank() -> ""
        location.startsWith("http") -> location
        location.startsWith("/") -> AUTHORITY + location
        else -> AUTHORITY + "/" + location
    }

    /** بيبدأ الفلو ويجيب صفحة الدخول. */
    fun startFlow(state: String, nonce: String): EtaPortal.Result<LoginPage> {
        var url = authorizeUrl(state, nonce)
        var hops = 0
        while (hops < 8) {
            val c = openUrl(url)
            val code = c.responseCode
            storeCookies(c)
            val loc = c.getHeaderField("Location").orEmpty()
            if (code in 300..399) {
                c.disconnect()
                if (loc.isBlank()) return EtaPortal.Result.Failed("http-" + code)
                url = absolute(loc)
                hops++
                continue
            }
            val html = if (code in 200..299) String(readAll(c.inputStream), Charsets.UTF_8) else ""
            c.disconnect()
            if (code !in 200..299) return EtaPortal.Result.Failed("http-" + code)
            val page = parseLoginPage(html, url) ?: return EtaPortal.Result.Failed("no-form")
            return EtaPortal.Result.Ok(page)
        }
        return EtaPortal.Result.Failed("too-many-redirects")
    }

    /**
     * بيبعت بيانات الدخول بنفس شكل المتصفح: نفس عنوان الفورم، وكل الحقول اللي فيه
     * (المخفية زي ReturnUrl وDeviceId و__RequestVerificationToken) + الإيميل والباسورد،
     * وبنفس الكوكيز اللي اتقرت منها الصفحة. وبيتبع التحويلات ويسجل كل خطوة.
     */
    fun login(page: LoginPage, username: String, password: String): Login {
        return try {
            val src = if (page.fields.isNotEmpty()) page.fields else listOf(
                FormField("ReturnUrl", page.returnUrl),
                FormField("DeviceId", ""),
                FormField("Username", ""),
                FormField("Password", ""),
                FormField("__RequestVerificationToken", page.requestToken)
            )
            val pairs = ArrayList<Pair<String, String>>()
            var sawUser = false
            var sawPass = false
            src.forEach { f ->
                when {
                    f.name.equals("Username", true) || f.name.equals("Email", true) -> {
                        sawUser = true; pairs.add(f.name to username)
                    }
                    f.name.equals("Password", true) -> {
                        sawPass = true; pairs.add(f.name to password)
                    }
                    else -> pairs.add(f.name to f.value)
                }
            }
            if (!sawUser) pairs.add("Username" to username)
            if (!sawPass) pairs.add("Password" to password)
            // المتصفح بيبعت ReturnUrl فاضي (اتأكدنا من جلسة حقيقية على البوابة)،
            // وبعد الدخول بيروح على /Account/SelectTaxpayer. لو بعتنا ReturnUrl
            // بتاع authorize/callback السيرفر بيرجّع access_denied.
            for (i in pairs.indices) {
                if (pairs[i].first.equals("ReturnUrl", true)) pairs[i] = pairs[i].first to ""
            }
            val body = pairs.joinToString("&") { enc(it.first) + "=" + enc(it.second) }

            // المتصفح بيبعت على /Account/Login من غير query string (الـaction في الصفحة فاضي،
            // والصفحة اللي سجلناها كانت من غير ReturnUrl في اللينك)، والحقل المخفي ReturnUrl فاضي.
            // لو بعتنا على اللينك اللي فيه ?ReturnUrl= السيرفر بيرجّع 302 على "/" وبيعتبرها رفض.
            val postUrl = page.action.substringBefore('?')
            val c = openUrl(postUrl)
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.setRequestProperty("Referer", postUrl)
            c.setRequestProperty("Origin", AUTHORITY)
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            storeCookies(c)
            val loc = c.getHeaderField("Location").orEmpty()
            val cookies = cookieNames(c)
            val respBody = if (code in 200..299) String(readAll(c.inputStream), Charsets.UTF_8) else
                c.errorStream?.let { String(readAll(it), Charsets.UTF_8) }.orEmpty()
            c.disconnect()
            val trace = ArrayList<String>()
            trace.add("action=" + short(postUrl))
            // أطوال البيانات بس (مش القيم) — عشان نعرف لو الإدخال فيه حرف زيادة أو حرف غير إنجليزي
            trace.add("cred user=" + username.trim().length + " pass=" + password.length +
                " ascii=" + password.all { it.code in 32..126 })
            trace.add("post " + code + " " + short(loc) + (if (cookies.isNotBlank()) " cookies=" + cookies else ""))
            if (code == 400) return Login.Failed("http-400", validationText(respBody).ifBlank { respBody })
            if (code in 200..299) {
                // البوابة رجّعت الصفحة نفسها مع رسالة خطأ بدل ما تحوّل
                val msg = validationText(respBody)
                return Login.Failed("http-" + code, msg.ifBlank { "no-redirect" })
            }
            if (loc.isBlank()) return Login.Failed("http-" + code, validationText(respBody))

            if (loc == "/" || loc == AUTHORITY + "/") {
                // بنشوف الصفحة الرئيسية بالجلسة الحالية: لو فيها "خروج" يبقى إحنا داخلين فعلاً
                val home = openUrl(AUTHORITY + "/")
                val hCode = home.responseCode
                storeCookies(home)
                val hHtml = if (hCode in 200..299) String(readAll(home.inputStream), Charsets.UTF_8) else ""
                home.disconnect()
                val loggedIn = hHtml.contains("خروج") || hHtml.contains("تسجيل الخروج") ||
                    hHtml.toLowerCase().contains("logout") || hHtml.contains("SelectTaxpayer")
                trace.add("home " + hCode + " len=" + hHtml.length + " loggedIn=" + loggedIn +
                    " cookies=" + cookieJarNames())
            }
            val after = followToToken(absolute(loc), trace)
            if (after is Login.Success || after is Login.NeedsTaxpayer || after is Login.NeedsStep) return after
            // الجلسة بقت مسجّلة دخول — نعيد طلب authorize بتوكن جديد ونشوف التوكنز
            trace.add("cookies=" + cookieJarNames().split(",").count { it.isNotBlank() })
            val retry = reAuthorize()
            if (retry is Login.Success) return retry
            val extra = when (retry) {
                is Login.Failed -> "reauth: " + retry.reason + " " + retry.body
                is Login.Rejected -> "reauth-rejected: " + retry.detail
                is Login.NeedsTaxpayer -> "reauth-taxpayer"
                is Login.NeedsStep -> "reauth-step"
                else -> "reauth: no-token"
            }
            return Login.Failed("login-no-token", extra + " | " + trace.joinToString(" | "))
        } catch (e: UnknownHostException) {
            Login.NoNetwork
        } catch (e: ConnectException) {
            Login.NoNetwork
        } catch (e: SocketTimeoutException) {
            Login.NoNetwork
        } catch (e: Exception) {
            Login.Failed("io")
        }
    }

    /** خطوة واحدة في السلسلة. */
    private data class Hop(val code: Int, val location: String, val body: String)

    /** POST لفورم بحقوله وبيرجع الكود واللوكيشن والجسم. */
    private fun postForm(url: String, fields: List<FormField>): Hop {
        val body = fields.joinToString("&") { enc(it.name) + "=" + enc(it.value) }
        val c = openUrl(url)
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        c.setRequestProperty("Referer", url)
        c.setRequestProperty("Origin", AUTHORITY)
        c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
            storeCookies(c)
        val loc = c.getHeaderField("Location").orEmpty()
        val b = if (code in 200..299) String(readAll(c.inputStream), Charsets.UTF_8) else
            c.errorStream?.let { String(readAll(it), Charsets.UTF_8) }.orEmpty()
        c.disconnect()
        return Hop(code, loc, b)
    }

    /** صفحة موافقة (consent) بتاعة الـidentity server؟ */
    private fun isConsentPage(html: String): Boolean {
        val low = html.lowercase()
        val hasForm = low.contains("<form")
        val marker = low.contains("consent") || low.contains("name=\"button\"") ||
            low.contains("allow access") || low.contains("السماح")
        return hasForm && marker
    }

    /** حقول صفحة الموافقة + زرار الموافقة. */
    private fun consentForm(html: String, baseUrl: String): StepForm? {
        val seg = formSegment(html, "button") ?: formSegment(html, "Consent") ?: return null
        val actionRaw = unescape(Regex("action=\"([^\"]*)\"").find(seg)?.groupValues?.get(1).orEmpty())
        val action = when {
            actionRaw.isBlank() -> baseUrl
            actionRaw.startsWith("http") -> actionRaw
            actionRaw.startsWith("/") -> AUTHORITY + actionRaw
            else -> AUTHORITY + "/" + actionRaw
        }
        val fields = parseInputs(seg).toMutableList()
        if (fields.none { it.name.equals("button", true) }) fields.add(FormField("button", "yes"))
        return StepForm(action, fields)
    }

    /** كل أسماء الكوكيز الموجودة حاليًا في الجلسة (من غير قيم). */
    fun cookieJarNames(): String = jar.keys.joinToString(",")

    /** error_description لو البوابة رجّعتها في اللينك. */
    private fun errorInfo(url: String): String {
        val err = Regex("error=([^&#]+)").find(url)?.groupValues?.get(1).orEmpty()
        val desc = Regex("error_description=([^&#]+)").find(url)?.groupValues?.get(1).orEmpty()
        val out = ArrayList<String>()
        if (err.isNotBlank()) out.add("error=" + err)
        if (desc.isNotBlank()) out.add("desc=" + java.net.URLDecoder.decode(desc, "UTF-8"))
        return out.joinToString(" ")
    }

    /** أسماء الكوكيز اللي رجعت في الرد (من غير القيم — مش محتاجين نعرض أسرار). */
    private fun cookieNames(c: HttpURLConnection): String =
        try {
            c.headerFields.entries
                .filter { it.key != null && it.key.equals("Set-Cookie", true) }
                .flatMap { it.value.orEmpty() }
                .map { it.substringBefore('=').trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(",")
        } catch (e: Exception) {
            ""
        }

    /** لينك قصير للعرض في التشخيص. */
    private fun short(url: String): String =
        if (url.length <= 90) url else url.take(90) + "…"

    /** رسالة الخطأ اللي البوابة بتحطها في الصفحة (validation summary) لو موجودة. */
    fun validationText(html: String): String {
        if (html.isBlank()) return ""
        val li = Regex("<li[^>]*>([^<]{3,200})</li>").findAll(html)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotBlank() && !it.contains("&nbsp;") }
            .toList()
        if (li.isNotEmpty()) return li.joinToString(" / ")
        val danger = Regex("class=\"[^\"]*(?:text-danger|field-validation-error|validation-summary)[^\"]*\"[^>]*>([^<]{3,200})<")
            .find(html)?.groupValues?.get(1)?.trim()
        return danger.orEmpty()
    }

    /** حقل في فورم البوابة (اسم + قيمة). */
    data class FormField(val name: String, val value: String)

    /** فورم خطوة زيادة: عنوان الإرسال + الحقول. */
    data class StepForm(val action: String, val fields: List<FormField>)

    /** بيقرا أول فورم في صفحة خطوة الكود (الحقول المخفية + التوكن). */
    fun readStepForm(html: String, baseUrl: String): StepForm? {
        val at = html.indexOf("<form")
        if (at < 0) return null
        val end = html.indexOf("</form>", at).let { if (it < 0) html.length else it }
        val seg = html.substring(at, end)
        val action = Regex("action=\"([^\"]*)\"").find(seg)?.groupValues?.get(1).orEmpty()
        val fields = Regex("<input[^>]*>").findAll(seg).mapNotNull { m ->
            val tag = m.value
            val name = Regex("name=\"([^\"]+)\"").find(tag)?.groupValues?.get(1) ?: return@mapNotNull null
            val type = Regex("type=\"([^\"]*)\"").find(tag)?.groupValues?.get(1).orEmpty()
            if (type.equals("submit", true) || type.equals("button", true)) return@mapNotNull null
            val value = Regex("value=\"([^\"]*)\"").find(tag)?.groupValues?.get(1).orEmpty()
            FormField(name, unescape(value))
        }.toList()
        if (fields.isEmpty()) return null
        return StepForm(if (action.isBlank()) baseUrl else absolute(action), fields)
    }

    /** اسم الحقل اللي بيتكتب فيه الكود. */
    fun codeFieldName(fields: List<FormField>): String? =
        fields.firstOrNull { f ->
            val n = f.name.lowercase()
            listOf("code", "otp", "pin", "verification", "captcha").any { n.contains(it) } &&
                !n.contains("requestverification")
        }?.name

    /** بيبعت كود التأكيد ويكمّل لحد ما التوكنز تظهر. */
    fun submitStep(form: StepForm, code: String): Login {
        val codeName = codeFieldName(form.fields) ?: return Login.Failed("no-code-field")
        return try {
            val body = form.fields.joinToString("&") { f ->
                val v = if (f.name == codeName) code else f.value
                enc(f.name) + "=" + enc(v)
            }
            val c = openUrl(form.action)
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.setRequestProperty("Referer", form.action)
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            var codeResp = c.responseCode
            var loc = c.getHeaderField("Location").orEmpty()
            c.disconnect()
            var current = absolute(loc)
            var hops = 0
            while (hops < 10) {
                parseTokens(current)?.let { return Login.Success(it) }
                if (current.contains("/Account/Login", ignoreCase = true)) return Login.Rejected()
                if (current.isBlank()) return Login.Failed("http-" + codeResp)
                val next = openUrl(current)
                codeResp = next.responseCode
                loc = next.getHeaderField("Location").orEmpty()
                next.disconnect()
                if (codeResp in 300..399 && loc.isNotBlank()) {
                    current = absolute(loc)
                    hops++
                    continue
                }
                return if (codeResp in 200..299) Login.NeedsStep(current) else Login.Failed("http-" + codeResp)
            }
            Login.Failed("too-many-redirects")
        } catch (e: Exception) {
            Login.Failed("io")
        }
    }

    /** خيار في قائمة اختيار الممول. */
    data class SelectOption(val value: String, val text: String)

    /** صفحة «اختر الممول»: عنوان الإرسال + الحقول + القائمة. */
    data class TaxpayerChoice(
        val action: String,
        val fields: List<FormField>,
        val selectName: String,
        val options: List<SelectOption>
    )

    /** بيقرا صفحة SelectTaxpayer (قائمة الممولين + الحقول المخفية). */
    fun readTaxpayerChoice(html: String, baseUrl: String): TaxpayerChoice? {
        // الصفحة فيها أكتر من فورم (أولهم فورم تغيير اللغة)، فبندوّر على الفورم
        // اللي فيه قائمة اختيار الممولين.
        val forms = Regex("<form[\\s\\S]*?</form>").findAll(html).map { it.value }.toList()
        val seg = forms.firstOrNull { it.contains("<select", ignoreCase = true) } ?: return null
        val action = Regex("action=\"([^\"]*)\"").find(seg)?.groupValues?.get(1).orEmpty()
        val fields = Regex("<input[^>]*>").findAll(seg).mapNotNull { m ->
            val tag = m.value
            val name = Regex("name=\"([^\"]+)\"").find(tag)?.groupValues?.get(1) ?: return@mapNotNull null
            val type = Regex("type=\"([^\"]*)\"").find(tag)?.groupValues?.get(1).orEmpty()
            if (type.equals("submit", true) || type.equals("button", true)) return@mapNotNull null
            val value = Regex("value=\"([^\"]*)\"").find(tag)?.groupValues?.get(1).orEmpty()
            FormField(name, unescape(value))
        }.toList()
        val sel = Regex("<select[^>]*name=\"([^\"]+)\"[^>]*>([\\s\\S]*?)</select>").find(seg) ?: return null
        val selectName = sel.groupValues[1]
        val options = Regex("<option[^>]*value=\"([^\"]*)\"[^>]*>([\\s\\S]*?)</option>")
            .findAll(sel.groupValues[2])
            .map { SelectOption(it.groupValues[1], it.groupValues[2].replace(Regex("<[^>]+>"), "").trim()) }
            .filter { it.value.isNotBlank() }
            .toList()
        if (options.isEmpty()) return null
        return TaxpayerChoice(
            action = if (action.isBlank()) baseUrl else absolute(action),
            fields = fields,
            selectName = selectName,
            options = options
        )
    }

    /** بيختار الممول ويكمّل لحد ما التوكنز تظهر. */
    fun chooseTaxpayer(choice: TaxpayerChoice, value: String): Login {
        return try {
            val body = buildString {
                choice.fields.forEach { f ->
                    if (f.name != choice.selectName) append(enc(f.name)).append("=").append(enc(f.value)).append("&")
                }
                append(enc(choice.selectName)).append("=").append(enc(value))
            }
            val c = openUrl(choice.action)
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.setRequestProperty("Referer", choice.action)
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            storeCookies(c)
            val loc = c.getHeaderField("Location").orEmpty()
            c.disconnect()
            if (code in 300..399 && loc.isNotBlank()) {
                val after = followToToken(absolute(loc))
                if (after is Login.Success) return after
                val retry = reAuthorize()
                return if (retry is Login.Success) retry else after
            } else if (code in 200..299) {
                val retry = reAuthorize()
                return if (retry is Login.Success) retry else Login.Rejected()
            } else Login.Failed("http-" + code)
        } catch (e: UnknownHostException) {
            Login.NoNetwork
        } catch (e: ConnectException) {
            Login.NoNetwork
        } catch (e: SocketTimeoutException) {
            Login.NoNetwork
        } catch (e: Exception) {
            Login.Failed("io")
        }
    }

    /** بيمشي ورا التحويلات لحد التوكنز أو لحد ما البوابة تطلب خطوة. */
    private fun followToToken(startUrl: String, trace: MutableList<String> = ArrayList()): Login {
        var current = startUrl
        var hops = 0
        while (hops < 12) {
            parseTokens(current)?.let { return Login.Success(it) }
            if (current.contains("SelectTaxpayer", ignoreCase = true)) {
                return when (val page = fetchPageHtml(current)) {
                    is EtaPortal.Result.Ok ->
                        readTaxpayerChoice(page.value, current)?.let { Login.NeedsTaxpayer(it) }
                            ?: Login.Failed("no-taxpayer-form")
                    is EtaPortal.Result.Failed -> Login.Failed(page.reason)
                    EtaPortal.Result.NoNetwork -> Login.NoNetwork
                }
            }
            if (current.contains("error=", ignoreCase = true)) {
                trace.add("denied " + errorInfo(current))
                return Login.Failed("access_denied", errorInfo(current) + " | " + trace.joinToString(" | ") +
                    " | cookies=" + cookieJarNames())
            }
            if (current.contains("/Account/Login", ignoreCase = true)) {
                trace.add("login-again " + short(current))
                return Login.Rejected(trace.joinToString(" | ") + " | cookies=" + cookieJarNames())
            }
            // البوابة بترمي بيانات الدخول المرفوضة على الجذر "/" مش على صفحة خطأ
            if (current == AUTHORITY || current == AUTHORITY + "/") {
                trace.add("root")
                return Login.Rejected(trace.joinToString(" | "))
            }
            if (needsStep(current)) return Login.NeedsStep(current)
            if (current.isBlank()) return Login.Failed("no-location")
            val next = openUrl(current)
            val code = next.responseCode
            storeCookies(next)
            val loc = next.getHeaderField("Location").orEmpty()
            val cookies = cookieNames(next)
            val body = if (code in 200..299) String(readAll(next.inputStream), Charsets.UTF_8) else
                next.errorStream?.let { String(readAll(it), Charsets.UTF_8) }.orEmpty()
            next.disconnect()
            trace.add(code.toString() + " " + short(loc) + (if (cookies.isNotBlank()) " cookies=" + cookies else ""))
            if (code in 300..399 && loc.isNotBlank()) {
                current = absolute(loc)
                hops++
                continue
            }
            if (code in 200..299) {
                // صفحة موافقة؟ نبعت الموافقة بنفس الكوكيز ونكمّل.
                if (isConsentPage(body)) {
                    val form = consentForm(body, current)
                    if (form != null) {
                        trace.add("consent-form " + short(form.action) + " fields=" + form.fields.size)
                        val hop = postForm(form.action, form.fields)
                        trace.add("consent-post " + hop.code + " " + short(hop.location) +
                            (if (hop.body.isNotBlank()) " body=" + hop.body.take(120) else ""))
                        if (hop.location.isNotBlank()) {
                            current = absolute(hop.location)
                            hops++
                            continue
                        }
                        val m2 = validationText(hop.body)
                        return Login.Failed("consent-" + hop.code, m2.ifBlank { hop.body.take(200) })
                    }
                }
                val msg = validationText(body)
                return if (msg.isNotBlank()) Login.Failed("form-error", msg)
                else Login.Rejected(trace.joinToString(" | ") + " | cookies=" + cookieJarNames())
            }
            return Login.Failed("http-" + code, validationText(body).ifBlank { body.take(400) })
        }
        return Login.Failed("too-many-redirects")
    }

    /** بعد ما الجلسة تبقى مسجّلة، بنعيد طلب authorize ونمشي وراه لحد التوكنز. */
    private fun reAuthorize(): Login {
        return try {
            val url = authorizeUrl(UUID.randomUUID().toString(), UUID.randomUUID().toString())
            val c = openUrl(url)
            val code = c.responseCode
            storeCookies(c)
            val loc = c.getHeaderField("Location").orEmpty()
            val cookies = cookieNames(c)
            c.disconnect()
            if (code in 300..399 && loc.isNotBlank()) {
                val tr = ArrayList<String>()
                tr.add("authorize " + code + " " + short(loc) + " cookies=" + cookies)
                return followToToken(absolute(loc), tr)
            }
            Login.Failed("reauth-" + code, "cookies=" + cookies + " loc=" + short(loc))
        } catch (e: Exception) {
            Login.Failed("reauth-io")
        }
    }

    /** بيفتح صفحة عادية (زي صفحة خطوة الكود) وبيرجّع HTML بتاعها. */
    fun fetchPageHtml(url: String): EtaPortal.Result<String> {
        return try {
            val c = openUrl(url)
            val code = c.responseCode
            storeCookies(c)
            val html = if (code in 200..299) String(readAll(c.inputStream), Charsets.UTF_8) else ""
            c.disconnect()
            if (code in 200..299) EtaPortal.Result.Ok(html) else EtaPortal.Result.Failed("http-" + code)
        } catch (e: UnknownHostException) {
            EtaPortal.Result.NoNetwork
        } catch (e: ConnectException) {
            EtaPortal.Result.NoNetwork
        } catch (e: SocketTimeoutException) {
            EtaPortal.Result.NoNetwork
        } catch (e: Exception) {
            EtaPortal.Result.Failed("io")
        }
    }

    /** GET على API البوابة بالتوكن. */
    fun apiGet(path: String, token: Token): EtaPortal.Result<String> {
        return try {
            val c = URL(API_BASE + path).openConnection() as HttpURLConnection
            c.connectTimeout = 20000
            c.readTimeout = 30000
            c.requestMethod = "GET"
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept", "application/json, text/plain, */*")
            c.setRequestProperty("Authorization", token.tokenType + " " + token.accessToken)
            val code = c.responseCode
            storeCookies(c)
            val text = (if (code in 200..299) c.inputStream else c.errorStream)
                ?.let { String(readAll(it), Charsets.UTF_8) }.orEmpty()
            c.disconnect()
            if (code in 200..299) EtaPortal.Result.Ok(text) else EtaPortal.Result.Failed("http-" + code)
        } catch (e: UnknownHostException) {
            EtaPortal.Result.NoNetwork
        } catch (e: ConnectException) {
            EtaPortal.Result.NoNetwork
        } catch (e: SocketTimeoutException) {
            EtaPortal.Result.NoNetwork
        } catch (e: Exception) {
            EtaPortal.Result.Failed("io")
        }
    }
}
