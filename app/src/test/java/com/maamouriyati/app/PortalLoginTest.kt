package com.maamouriyati.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.PortalLogin
import com.maamouriyati.app.data.SavedLogin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** «احفظ كلمة المرور» في T TAX: الترميز، النطاق، والحفظ المشفّر والمسح. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class PortalLoginTest {

    private lateinit var app: Application
    private lateinit var dir: File

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        dir = File(app.cacheDir, "portal-login-test").apply {
            deleteRecursively()
            mkdirs()
        }
        PortalLogin.useSoftwareKeyForTests(dir)
        PortalLogin.setRemember(app, false)
    }

    @After
    fun tearDown() {
        PortalLogin.setRemember(app, false)
        PortalLogin.resetForTests()
        dir.deleteRecursively()
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val login = SavedLogin("ebnalexeg@gmail.com", "P@ss w0rd!", "https://id.eta.gov.eg")
        val back = PortalLogin.decode(PortalLogin.encode(login))
        assertEquals(login, back)
    }

    @Test
    fun decodeRejectsEmptyAndBroken() {
        assertNull(PortalLogin.decode(""))
        assertNull(PortalLogin.decode("not json"))
        assertNull(PortalLogin.decode("""{"u":"","p":"x"}"""))
        assertNull(PortalLogin.decode("""{"u":"a@b.c","p":""}"""))
    }

    @Test
    fun hostOfHandlesOriginsAndLinks() {
        assertEquals("id.eta.gov.eg", PortalLogin.hostOf("https://id.eta.gov.eg/login?x=1"))
        assertEquals("invoicing.eta.gov.eg", PortalLogin.hostOf("invoicing.eta.gov.eg/login#access_token=1"))
        assertEquals("eta.gov.eg", PortalLogin.hostOf("https://eta.gov.eg:443/"))
    }

    @Test
    fun onlyTaxAuthorityHostsCount() {
        assertTrue(PortalLogin.isPortalHost("eta.gov.eg"))
        assertTrue(PortalLogin.isPortalHost("id.eta.gov.eg"))
        assertTrue(PortalLogin.isPortalHost("invoicing.eta.gov.eg"))
        assertFalse(PortalLogin.isPortalHost("eta.gov.eg.evil.com"))
        assertFalse(PortalLogin.isPortalHost("noteta.gov.eg"))
        assertFalse(PortalLogin.isPortalHost("google.com"))
        assertFalse(PortalLogin.isPortalHost(""))
    }

    @Test
    fun savesLoadsAndClears() {
        assertNull(PortalLogin.load(app))
        assertTrue(PortalLogin.save(app, SavedLogin("u@x.eg", "secret", "https://id.eta.gov.eg")))
        val saved = PortalLogin.load(app)
        assertEquals("u@x.eg", saved?.username)
        assertEquals("secret", saved?.password)
        assertTrue(PortalLogin.hasSaved(app))

        // الملف مش نص صريح
        val raw = File(dir, "portal_login.enc").readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(raw.contains("secret"))

        PortalLogin.clear(app)
        assertNull(PortalLogin.load(app))
        assertFalse(PortalLogin.hasSaved(app))
    }

    @Test
    fun turningTheBoxOffDeletesTheSavedLogin() {
        PortalLogin.setRemember(app, true)
        assertTrue(PortalLogin.remember(app))
        assertTrue(PortalLogin.save(app, SavedLogin("u@x.eg", "secret", "https://id.eta.gov.eg")))
        assertTrue(PortalLogin.hasSaved(app))

        PortalLogin.setRemember(app, false)
        assertFalse(PortalLogin.remember(app))
        assertFalse(PortalLogin.hasSaved(app))
        assertNull(PortalLogin.load(app))
    }

    @Test
    fun savingBlankNeverWritesAFile() {
        assertFalse(PortalLogin.save(app, SavedLogin("", "secret")))
        assertFalse(PortalLogin.save(app, SavedLogin("u@x.eg", "")))
        assertFalse(File(dir, "portal_login.enc").exists())
    }
}
