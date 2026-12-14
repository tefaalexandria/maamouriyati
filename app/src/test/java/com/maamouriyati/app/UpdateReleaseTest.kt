package com.maamouriyati.app

import com.maamouriyati.app.data.Updater
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قراءة رد جيت هاب للإصدار: اختيار ملف الـAPK، والبصمة (من digest أو من نص الإصدار).
 * لو البصمة اتقريت غلط، التحديث الجوه التطبيق ممكن يقبل ملف مش بتاعنا.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class UpdateReleaseTest {

    private fun release(assets: List<JSONObject>, body: String = ""): String {
        val o = JSONObject()
        o.put("tag_name", "v1.1.0")
        o.put("body", body)
        val arr = JSONArray()
        assets.forEach { arr.put(it) }
        o.put("assets", arr)
        return o.toString()
    }

    private fun asset(name: String, url: String, digest: String? = null): JSONObject {
        val a = JSONObject()
        a.put("name", name)
        a.put("browser_download_url", url)
        if (digest != null) a.put("digest", digest)
        return a
    }

    @Test
    fun picksTheApkAssetAndItsDigest() {
        val hash = "a".repeat(64)
        val json = release(listOf(asset("maamouriyati-1.1.0.apk", "https://e.com/app.apk", "sha256:$hash")))
        val r = Updater.parseRelease(json)
        assertNotNull(r)
        assertEquals("v1.1.0", r!!.tag)
        assertEquals("https://e.com/app.apk", r.apkUrl)
        assertEquals(hash, r.sha256)
    }

    @Test
    fun fallsBackToTheChecksumInTheNotes() {
        val hash = "b".repeat(64)
        val json = release(listOf(asset("app.apk", "https://e.com/app.apk")), "الملف\nSHA-256:\n$hash\n")
        val r = Updater.parseRelease(json)
        assertNotNull(r)
        assertEquals(hash, r!!.sha256)
    }

    @Test
    fun sourceZipOnlyReleaseIsIgnored() {
        val json = release(listOf(asset("Source code (zip)", "https://e.com/src.zip")))
        assertNull(Updater.parseRelease(json))
    }

    @Test
    fun checksumComparisonIsForgivingOnlyWhenMissing() {
        assertTrue(Updater.shaMatches("", "whatever"))
        assertTrue(Updater.shaMatches("ABCDEF", "abcdef"))
        assertFalse(Updater.shaMatches("abcdef", "abcdee"))
    }
}
