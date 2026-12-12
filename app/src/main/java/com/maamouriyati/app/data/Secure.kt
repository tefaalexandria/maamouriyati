package com.maamouriyati.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * تشفير الحقول الحساسة (الرقم القومي، الرقم الضريبي) بمفتاح AES-256-GCM
 * جوه Android Keystore. المفتاح نفسه مبيخرجش من الجهاز أبدًا.
 *
 * القيمة المتشفرة بتتخزن بالشكل: `e1:` + Base64(IV + ciphertext).
 * أي قيمة من غير البادئة دي بتتعامل على إنها نص صريح قديم (من نسخة أقدم)
 * وبتتشفّر أول ما قاعدة البيانات تفتح — عشان الترقية متضيّعش بيانات.
 *
 * لو الـKeystore مش متاح لأي سبب، التشفير بيرمي استثناء ومش بنكتب نص صريح
 * بدل منه: الأسوأ إن الحفظ يفشل، مش إن البيانات تتخزن مكشوفة.
 */
object Secure {

    private const val ALIAS = "maamouriyati-field-key"
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128
    private const val IV_BYTES = 12
    const val PREFIX = "e1:"

    fun isEncrypted(v: String): Boolean = v.startsWith(PREFIX)

    /**
     * للاختبارات فقط: مفتاح AES في الذاكرة بدل الـKeystore، لأن بيئة اختبار الـJVM
     * مفيهاش AndroidKeyStore. التطبيق نفسه مبيستدعيش الدالة دي أبدًا.
     */
    private var softwareKey: SecretKey? = null

    fun useSoftwareKeyForTests() {
        if (softwareKey == null) {
            val gen = KeyGenerator.getInstance("AES")
            gen.init(256)
            softwareKey = gen.generateKey()
        }
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun key(): SecretKey {
        softwareKey?.let { return it }
        val ks = keyStore()
        val existing = ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return gen.generateKey()
    }

    /** بيشفّر قيمة. النص الفاضي بيفضل فاضي (مفيش داعي نشفّر الفراغ). */
    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        if (isEncrypted(plain)) return plain
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val out = ByteArray(iv.size + ct.size)
        System.arraycopy(iv, 0, out, 0, iv.size)
        System.arraycopy(ct, 0, out, iv.size, ct.size)
        return PREFIX + Base64.encodeToString(out, Base64.NO_WRAP)
    }

    /**
     * بيفك التشفير. لو القيمة مش مشفرة (صف قديم) بترجع زي ما هي،
     * ولو فك التشفير فشل (مفتاح اتغيّر أو بيانات من جهاز تاني) بترجع نص فاضي
     * بدل ما التطبيق يقع.
     */
    fun decrypt(stored: String): String {
        if (stored.isEmpty() || !isEncrypted(stored)) return stored
        return try {
            val raw = Base64.decode(stored.removePrefix(PREFIX), Base64.NO_WRAP)
            if (raw.size <= IV_BYTES) return ""
            val iv = raw.copyOfRange(0, IV_BYTES)
            val ct = raw.copyOfRange(IV_BYTES, raw.size)
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
    }

    /** هل المفتاح موجود على الجهاز؟ (بيتسخدم في الشاشات عشان تحذير الاسترجاع). */
    fun keyAvailable(): Boolean = try {
        if (softwareKey != null) true else keyStore().containsAlias(ALIAS) || key() != null
    } catch (e: Exception) {
        false
    }
}
