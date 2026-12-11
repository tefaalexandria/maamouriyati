package com.maamouriyati.app.data

import org.json.JSONArray
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * استعلام عام عن ممول برقم التسجيل من موقع مصلحة الضرائب المصرية.
 * الخدمة عامة ومفتوحة ومحتاجة نت بس — مفيش أي تسجيل دخول ولا حساب ولا توكن.
 *
 * الطريقة اللي الخدمة نفسها بتستخدمها في صفحتها:
 *  1) GET  /ar/taxpayer-status  → صفحة فيها form_build_id وكوكي جلسة
 *  2) POST /ar/taxpayer-status?ajax_form=1&_wrapper_format=drupal_ajax
 *     بالحقول: trn, op=Inquire, form_id=trn_inquiry_form, form_build_id
 * والرد JSON بتاع Drupal AJAX فيه HTML بسيط: صف «Taxpayer Name» وصف «TRN Status»،
 * أو رسالة خطأ من نوع trn-inquiry-error.
 */
object EtaLookup {

    private const val PAGE = "https://www.eta.gov.eg/ar/taxpayer-status"
    private const val AJAX = "https://www.eta.gov.eg/ar/taxpayer-status?ajax_form=1&_wrapper_format=drupal_ajax"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"

    /** نتيجة الاستعلام. */
    sealed interface Outcome {
        /** اتلقى اسم الممول وحالته زي ما المصلحة رجّعتهم. */
        data class Found(val name: String, val status: String) : Outcome

        /** الخدمة ردّت إن مفيش سجل بالرقم ده. */
        data object NotFound : Outcome

        /** مفيش اتصال بالنت. */
        data object NoNetwork : Outcome

        /** حاجة تانية حصلت (خدمة واقعة، رد غير مفهوم…). */
        data class Failed(val reason: String) : Outcome
    }

    /** بيفضّل أرقام بس (بيشيل المسافات والشرطات اللي بتتكتب في الرقم). */
    fun normalize(trn: String): String {
        val map = mapOf('٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
            '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9')
        return trn.map { map[it] ?: it }.filter { it.isDigit() }.joinToString("")
    }

    /** الاستعلام الكامل. بيتنفّذ على خيط خلفي من الشاشة. */
    fun query(rawTrn: String): Outcome {
        val trn = normalize(rawTrn)
        if (trn.length < 6) return Outcome.Failed("invalid")

        return try {
            val (page, cookies) = httpGet()
            val buildId = formBuildId(page)
                ?: return Outcome.Failed("form")

            val body = "trn=" + enc(trn) +
                "&op=Inquire" +
                "&form_id=trn_inquiry_form" +
                "&form_build_id=" + enc(buildId)
            val json = httpPost(cookies, body)
            parseResponse(json)
        } catch (e: UnknownHostException) {
            Outcome.NoNetwork
        } catch (e: ConnectException) {
            Outcome.NoNetwork
        } catch (e: SocketTimeoutException) {
            Outcome.NoNetwork
        } catch (e: IOException) {
            Outcome.Failed("io")
        } catch (e: Exception) {
            Outcome.Failed("parse")
        }
    }

    private fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")

    private fun httpGet(): Pair<String, String> {
        val c = URL(PAGE).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 20000
        c.requestMethod = "GET"
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "ar,en")
        try {
            val body = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            // الكوكيز اللي الموقع بيدّيها في أول زيارة بترجع مع الطلب اللي بعده
            val cookies = c.headerFields["Set-Cookie"].orEmpty()
                .mapNotNull { it.substringBefore(';').takeIf { s -> s.contains('=') } }
                .joinToString("; ")
            return body to cookies
        } finally {
            c.disconnect()
        }
    }

    private fun httpPost(cookies: String, body: String): String {
        val c = URL(AJAX).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 20000
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        c.setRequestProperty("X-Requested-With", "XMLHttpRequest")
        c.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01")
        c.setRequestProperty("Referer", PAGE)
        c.setRequestProperty("Accept-Language", "ar,en")
        if (cookies.isNotBlank()) c.setRequestProperty("Cookie", cookies)
        try {
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return text
        } finally {
            c.disconnect()
        }
    }

    /** بيدوّر على form_build_id بتاع فورم الاستعلام (فيه أكتر من فورم في نفس الصفحة). */
    fun formBuildId(page: String): String? {
        val at = page.indexOf("trn_inquiry_form")
        if (at < 0) return null
        val before = page.substring(0, at)
        val m = Regex("name=\"form_build_id\"\\s+value=\"([^\"]+)\"").findAll(before).lastOrNull()
        return m?.groupValues?.get(1)
    }

    /**
     * بيقرا رد Drupal AJAX وبيطلّع الاسم والحالة.
     * بيشتغل على الرد زي ما هو من غير أي تخمين لشكل HTML خارج الصفين المعروفين.
     */
    fun parseResponse(json: String): Outcome {
        val data = extractData(json) ?: return Outcome.Failed("shape")
        if (data.contains("trn-inquiry-error")) {
            return Outcome.NotFound
        }
        val values = Regex("<span class=\"trn-result-value\"[^>]*>(.*?)</span>", RegexOption.DOT_MATCHES_ALL)
            .findAll(data)
            .map { clean(it.groupValues[1]) }
            .toList()
        val name = values.getOrNull(0).orEmpty()
        val status = values.getOrNull(1).orEmpty()
        if (name.isBlank()) return Outcome.NotFound
        return Outcome.Found(name, status)
    }

    private fun extractData(rawJson: String): String? {
        // بعض إعدادات الخدمة بترجّع نفس الـJSON ملفوف في <textarea> — بنشيله لو موجود.
        var json = rawJson.trim()
        if (json.startsWith("<textarea")) json = json.substringAfter('>', json)
        json = json.removeSuffix("</textarea>").trim()
        return try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("selector") == ".trn-inquiry-result") return o.optString("data")
            }
            null
        } catch (e: Exception) {
            null
        }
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
