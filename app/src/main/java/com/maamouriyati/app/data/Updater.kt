package com.maamouriyati.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.maamouriyati.app.BuildConfig
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * فحص التحديثات من GitHub Releases + تنزيل الـAPK جوه التطبيق وتثبيته.
 *
 * - الفحص بيقرا آخر إصدار منشور (tag + asset الـAPK + بصمة الملف).
 * - التنزيل بيحصل في مجلد الكاش الخاص بالتطبيق، وبعد التحقق من SHA-256
 *   بيتفتح مثبّت أندرويد العادي (مش المتصفح).
 * - أي مشكلة (مفيش نت، الرد مش مفهوم، البصمة مش مطابقة) بترجع رسالة واضحة
 *   ومبتعطلش التطبيق.
 */
object Updater {

    /** الريبو المنشور عليه التطبيق. */
    const val REPO = "tefaalexandria/maamouriyati"

    /** آخر إصدار منشور (JSON). */
    const val API_URL = "https://api.github.com/repos/" + REPO + "/releases/latest"

    /** صفحة الريلز — بتفتح في المتصفح من شاشة «عن التطبيق». */
    const val RELEASES_URL = "https://github.com/" + REPO + "/releases/latest"

    /** أقل مدة بين فحصين: نص ساعة. */
    private const val CHECK_EVERY_MS = 30L * 60L * 1000L
    private const val PREFS = "update"
    private const val KEY_LAST_CHECK = "last_check"

    /** إصدار منشور جاهز للتنزيل. */
    data class Release(
        val tag: String,
        val apkUrl: String,
        val apkName: String,
        val sha256: String,
        val notes: String
    )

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

    /**
     * قراءة رد جيت هاب. بنختار أول asset يكون ملف APK، وبناخد البصمة من
     * حقل digest لو موجود، وإلا من نص الإصدار (الـnotes فيها الـSHA-256).
     * دالة خالصة عشان تتختبر من غير شبكة.
     */
    fun parseRelease(json: String): Release? {
        return try {
        val o = JSONObject(json)
        val tag = o.optString("tag_name").trim()
        val notes = o.optString("body").orEmpty()
        val assets = o.optJSONArray("assets")
        var apkUrl = ""
        var apkName = ""
        var digest = ""
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                apkUrl = a.optString("browser_download_url")
                apkName = name
                digest = a.optString("digest").orEmpty()
                break
            }
        }
        if (tag.isBlank() || apkUrl.isBlank()) return null
        val sha = when {
            digest.startsWith("sha256:", ignoreCase = true) -> digest.substringAfter(":").trim().lowercase()
            else -> Regex("(?i)\\b([a-f0-9]{64})\\b").find(notes)?.groupValues?.get(1)?.lowercase().orEmpty()
        }
        Release(tag, apkUrl, apkName, sha, notes)
        } catch (e: Exception) {
            null
        }
    }

    /** هل البصمة المتوقعة مطابقة للملف؟ لو المتوقع فاضي بنعتبره غير متاح مش خطأ. */
    fun shaMatches(expected: String, actual: String): Boolean =
        expected.isBlank() || expected.equals(actual, ignoreCase = true)

    fun sha256(file: File): String = try {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        ""
    }

    /** هل يحين وقت الفحص؟ (مرة كل نص ساعة بالكتير). */
    fun shouldCheckNow(ctx: Context): Boolean {
        val last = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST_CHECK, 0L)
        return System.currentTimeMillis() - last >= CHECK_EVERY_MS
    }

    fun markChecked(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
    }

    /** آخر إصدار منشور، أو null لو مفيش شبكة أو حصلت مشكلة. بتحجب الخيط اللي بتنادي عليها. */
    fun latestRelease(timeoutMs: Int = 8000): Release? {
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
            parseRelease(body)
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

    /** آخر tag بس (للشاشات اللي بتعرض «فيه نسخة أحدث»). */
    fun latestTag(timeoutMs: Int = 8000): String? = latestRelease(timeoutMs)?.tag

    /** مجلد تنزيل التحديثات جوه كاش التطبيق (مش مساحة مشتركة). */
    fun updateDir(ctx: Context): File = File(ctx.cacheDir, "updates").apply { mkdirs() }

    /**
     * بينزّل الـAPK. بيرجع الملف لو التنزيل كمل، أو null لو حصلت مشكلة.
     * onProgress بتتبعت بنسبة 0..100 (أو -1 لو الحجم مش معروف).
     */
    fun download(ctx: Context, release: Release, onProgress: (Int) -> Unit): File? {
        var conn: HttpURLConnection? = null
        val out = File(updateDir(ctx), release.apkName.ifBlank { "update.apk" })
        return try {
            conn = URL(release.apkUrl).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "maamouriyati-app")
            if (conn.responseCode !in 200..299) return null
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var lastPct = -2
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        done += n
                        val pct = if (total > 0) ((done * 100) / total).toInt() else -1
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
            }
            if (out.length() <= 0) null else out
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

    /**
     * هل التطبيق متثبت من متجر تطبيقات؟
     * نسخة المتجر مبتعملش فحص تحديث ومبتعرضش شريط تحديث: المتجر هو اللي بيحدّث.
     */
    fun isStoreInstall(ctx: Context): Boolean {
        // نسخة المتجر المبنية بـ -Pstore: المحدّث مقفول في الكود نفسه،
        // حتى لو الـAPK اتثبت باليد ومش جاي من المتجر.
        if (BuildConfig.STORE_BUILD) return true
        return try {
            val installer = if (Build.VERSION.SDK_INT >= 30) {
                ctx.packageManager.getInstallSourceInfo(ctx.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                ctx.packageManager.getInstallerPackageName(ctx.packageName)
            }
            installer != null && STORE_INSTALLERS.any { it.equals(installer, ignoreCase = true) }
        } catch (e: Exception) {
            false
        }
    }

    /** حزم المتاجر المعروفة. */
    private val STORE_INSTALLERS = listOf(
        "com.huawei.appmarket",
        "com.android.vending",
        "com.xiaomi.market",
        "com.sec.android.app.samsungapps",
        "com.amazon.venezia"
    )

    /** هل مسموح للتطبيق يفتح مثبّت الحزم؟ */
    fun canInstall(ctx: Context): Boolean = try {
        if (Build.VERSION.SDK_INT >= 26) ctx.packageManager.canRequestPackageInstalls() else true
    } catch (e: Exception) {
        true
    }

    /** شاشة السماح بالتثبيت من التطبيق ده. */
    fun openInstallPermission(ctx: Context): Boolean = try {
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
        true
    } catch (e: Exception) {
        false
    }

    /** بيفتح مثبّت أندرويد على الملف. */
    fun installApk(ctx: Context, file: File): Boolean = try {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i = Intent(Intent.ACTION_VIEW)
        i.setDataAndType(uri, "application/vnd.android.package-archive")
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
        true
    } catch (e: Exception) {
        false
    }

    /** بيمسح ملفات التحديث القديمة من الكاش. */
    fun clearDownloads(ctx: Context) {
        runCatching { updateDir(ctx).listFiles()?.forEach { it.delete() } }
    }
}
