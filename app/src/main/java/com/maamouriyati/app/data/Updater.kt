package com.maamouriyati.app.data

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * فحص التحديثات من GitHub Releases.
 * الفحص بيقرا آخر tag بس ومقارنه بالنسخة المثبتة.
 * مفيش أي تحميل أو تثبيت تلقائي: الزرار بيفتح صفحة الريلز في المتصفح.
 * لو مفيش شبكة أو الرد مش مفهوم بيرجع null والتطبيق بيسكت.
 */
object Updater {

    /** الريبو المنشور عليه التطبيق. */
    const val REPO = "tefaalexandria/maamouriyati"

    /** آخر إصدار منشور (JSON). */
    const val API_URL = "https://api.github.com/repos/" + REPO + "/releases/latest"

    /** صفحة الريلز اللي بتفتح في المتصفح. */
    const val RELEASES_URL = "https://github.com/" + REPO + "/releases/latest"

    /** "v1.0.5" أو "1.0.5" => [1, 0, 5]. */
    fun parts(v: String): List<Int> {
        val cleaned = v.trim().removePrefix("v").removePrefix("V")
        return cleaned.split('.', '-', '+', '_')
            .mapNotNull { p -> p.takeWhile { it.isDigit() }.toIntOrNull() }
    }

    /** هل latest أحدث من current؟ المقارنة رقم برقم مش نص. */
    fun isNewer(latest: String, current: String): Boolean {
        val a = parts(latest)
        val b = parts(current)
        if (a.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** رقم النسخة المثبتة على الجهاز. */
    fun installedVersion(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    /** آخر tag على جيت هاب، أو null لو مفيش شبكة أو حصلت مشكلة. بتحجب الخيط اللي بتنادي عليها. */
    fun latestTag(timeoutMs: Int = 8000): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(API_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "maamouriyati-app")
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val tag = JSONObject(body).optString("tag_name").trim()
            if (tag.isBlank()) null else tag
        } catch (e: Exception) {
            null
        } finally {
            try {
                conn?.disconnect()
            } catch (e: Exception) {
                // مفيش حاجة نعملها
            }
        }
    }
}
