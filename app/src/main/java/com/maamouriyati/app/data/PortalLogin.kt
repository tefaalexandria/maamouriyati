package com.maamouriyati.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** كلمة مرور بوابة الفاتورة الإلكترونية اللي المستخدم طلب إن التطبيق يفتكرها. */
data class SavedLogin(
    val username: String = "",
    val password: String = "",
    val origin: String = ""
)

/**
 * «احفظ كلمة المرور» في تاب T TAX.
 *
 * - الحفظ اختياري: بيشتغل بس لما المستخدم يعلّم التشيك بوكس.
 * - التشفير AES-256-GCM بمفتاح جوه Android Keystore (نفس أسلوب [EtaVault])،
 *   والملف في `filesDir/secure/portal_login.enc`.
 * - الملف مستثنى من النسخ الاحتياطي: التطبيق `allowBackup=false`، وقواعد
 *   data_extraction_rules بتستثني كل الملفات من نسخ السحابة والنقل بين الأجهزة.
 * - أي فشل في التشفير أو الكتابة بيرجع false من غير ما يرمي استثناء، عشان
 *   الدخول يفضل شغال عادي.
 */
object PortalLogin {

    private const val ALIAS = "maamouriyati-portal-login"
    private const val FILE_NAME = "portal_login.enc"
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128
    private const val IV_BYTES = 12
    private const val PREFS = "maamouriyati_prefs"
    private const val KEY_REMEMBER = "ttax_remember_password"
    private const val PORTAL_DOMAIN = "eta.gov.eg"

    /** للاختبارات فقط: مفتاح في الذاكرة ومجلد بديل، لأن بيئة الـJVM مفيهاش AndroidKeyStore. */
    private var softwareKey: SecretKey? = null
    private var dirOverride: File? = null

    fun useSoftwareKeyForTests(dir: File) {
        if (softwareKey == null) {
            val gen = KeyGenerator.getInstance("AES")
            gen.init(256)
            softwareKey = gen.generateKey()
        }
        dirOverride = dir
    }

    fun resetForTests() {
        softwareKey = null
        dirOverride = null
    }

    // ---------- الترميز (من غير تشفير — بيتختبر لوحده) ----------

    fun encode(login: SavedLogin): String = JSONObject()
        .put("u", login.username)
        .put("p", login.password)
        .put("o", login.origin)
        .toString()

    fun decode(json: String): SavedLogin? = try {
        val o = JSONObject(json)
        val u = o.optString("u")
        val p = o.optString("p")
        if (u.isBlank() || p.isBlank()) null else SavedLogin(u, p, o.optString("o"))
    } catch (e: Exception) {
        null
    }

    // ---------- النطاق: البوابة بس ----------

    /** اسم المضيف من أصل أو لينك كامل. */
    fun hostOf(origin: String): String {
        var s = origin.trim().lowercase()
        val scheme = s.indexOf("://")
        if (scheme >= 0) s = s.substring(scheme + 3)
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
        if (s.startsWith("[")) return s
        val colon = s.lastIndexOf(':')
        if (colon > 0 && s.indexOf(':') == colon) s = s.substring(0, colon)
        return s.substringAfter('@')
    }

    /** هل ده مضيف تابع لهيئة الضرائب (eta.gov.eg وأي نطاق فرعي منه)؟ */
    fun isPortalHost(host: String): Boolean {
        val h = host.trim().lowercase()
        if (h.isEmpty()) return false
        return h == PORTAL_DOMAIN || h.endsWith("." + PORTAL_DOMAIN)
    }

    // ---------- التفضيل ----------

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun remember(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_REMEMBER, false)

    /** تشغيل أو إلغاء الحفظ. إلغاء التفعيل بيمسح المحفوظ على طول. */
    fun setRemember(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_REMEMBER, on).apply()
        if (!on) clear(ctx)
    }

    // ---------- الملف المشفّر ----------

    private fun dir(ctx: Context): File = dirOverride ?: File(ctx.filesDir, "secure").apply { mkdirs() }

    private fun file(ctx: Context): File = File(dir(ctx), FILE_NAME)

    private fun secretKey(): SecretKey {
        softwareKey?.let { return it }
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    /** بيحفظ الدخول مشفّر. بيرجع false لو أي خطوة فشلت (والدخول بيكمل عادي). */
    fun save(ctx: Context, login: SavedLogin): Boolean = try {
        if (login.username.isBlank() || login.password.isBlank()) {
            false
        } else {
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val body = cipher.doFinal(encode(login).toByteArray(Charsets.UTF_8))
            val f = file(ctx)
            f.outputStream().use { out ->
                out.write(cipher.iv)
                out.write(body)
            }
            f.length() > IV_BYTES
        }
    } catch (e: Throwable) {
        false
    }

    /** بيرجع الدخول المحفوظ، أو null لو مفيش حاجة صالحة (أو المفتاح اتغيّر). */
    fun load(ctx: Context): SavedLogin? = try {
        val f = file(ctx)
        if (!f.exists() || f.length() <= IV_BYTES) {
            null
        } else {
            val raw = f.readBytes()
            val iv = raw.copyOfRange(0, IV_BYTES)
            val body = raw.copyOfRange(IV_BYTES, raw.size)
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
            decode(String(cipher.doFinal(body), Charsets.UTF_8))
        }
    } catch (e: Throwable) {
        null
    }

    fun clear(ctx: Context) {
        try {
            file(ctx).delete()
        } catch (e: Throwable) {
            // مفيش حاجة نعملها: لو المسح فشل، التفضيل نفسه بقى مقفول
        }
    }

    fun hasSaved(ctx: Context): Boolean = load(ctx) != null
}
