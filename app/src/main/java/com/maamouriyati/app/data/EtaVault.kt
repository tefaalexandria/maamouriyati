package com.maamouriyati.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** حساب بوابة مصلحة الضرائب بتاع ممول واحد. */
data class EtaAccount(
    val username: String = "",
    val password: String = "",
    val name: String = ""
) {
    val key: String get() = username.trim().lowercase()
}

/**
 * خزنة حسابات بوابة الضرائب.
 *
 * - التشفير بمفتاح AES-256-GCM جوه Android Keystore؛ المفتاح نفسه مبيخرجش من الـKeystore.
 * - الملف على الجهاز مشفّر بالكامل، ومستثنى من النسخ الاحتياطي بتاع أندرويد ومن نسخة الـzip
 *   ومن قاعدة البيانات اللي بتتزامن مع الدرايف.
 * - لو الـKeystore مش متاح، بنرفض نخزّن — مفيش أي حالة بيتكتب فيها باسورد كنص صريح.
 */
object EtaVault {

    private const val ALIAS = "maamouriyati-eta-vault"
    private const val FILE_NAME = "eta_accounts.enc"
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128
    private const val IV_BYTES = 12

    private fun file(ctx: Context): File = File(File(ctx.filesDir, "secure").apply { mkdirs() }, FILE_NAME)

    // ---------- الترميز (بدون تشفير — بيتختبر لوحده) ----------

    fun encode(accounts: List<EtaAccount>): String {
        val arr = JSONArray()
        for (a in accounts) {
            val o = JSONObject()
            o.put("u", a.username)
            o.put("p", a.password)
            o.put("n", a.name)
            arr.put(o)
        }
        return arr.toString()
    }

    fun decode(json: String): List<EtaAccount> {
        val out = ArrayList<EtaAccount>()
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val u = o.optString("u").trim()
                if (u.isEmpty()) continue
                out.add(EtaAccount(u, o.optString("p"), o.optString("n")))
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return out
    }

    /** بيدمج قائمة جديدة مع الموجودة: نفس اليوزر بيتحدّث، والجديد بيتضاف. */
    fun merge(existing: List<EtaAccount>, incoming: List<EtaAccount>): List<EtaAccount> {
        val map = LinkedHashMap<String, EtaAccount>()
        for (a in existing) map[a.key] = a
        for (a in incoming) {
            if (a.username.isBlank()) continue
            val old = map[a.key]
            map[a.key] = if (old == null) a else old.copy(
                password = a.password.ifBlank { old.password },
                name = a.name.ifBlank { old.name }
            )
        }
        return map.values.toList()
    }

    // ---------- التشفير ----------

    private fun secretKey(): SecretKey {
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

    fun load(ctx: Context): List<EtaAccount> {
        val f = file(ctx)
        if (!f.exists() || f.length() <= IV_BYTES) return emptyList()
        return try {
            val raw = f.readBytes()
            val iv = raw.copyOfRange(0, IV_BYTES)
            val body = raw.copyOfRange(IV_BYTES, raw.size)
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
            decode(String(cipher.doFinal(body), Charsets.UTF_8))
        } catch (e: Exception) {
            // المفتاح اتغيّر أو الملف اتلف: بنرجع فاضي بدل ما نكسر الشاشة
            emptyList()
        }
    }

    fun save(ctx: Context, accounts: List<EtaAccount>) {
        val f = file(ctx)
        if (accounts.isEmpty()) {
            f.delete()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val body = cipher.doFinal(encode(accounts).toByteArray(Charsets.UTF_8))
        f.outputStream().use { out ->
            out.write(cipher.iv)
            out.write(body)
        }
    }

    fun clear(ctx: Context) {
        file(ctx).delete()
    }

    fun count(ctx: Context): Int = load(ctx).size
}
