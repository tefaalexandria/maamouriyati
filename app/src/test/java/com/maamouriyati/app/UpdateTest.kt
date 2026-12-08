package com.maamouriyati.app

import com.maamouriyati.app.data.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** حارس مقارنة النسخ ولينكات الفحص. */
class UpdateTest {

    @Test
    fun newerTagIsDetected() {
        assertTrue(Updater.isNewer("v1.0.5", "1.0.4"))
        assertTrue(Updater.isNewer("1.1.0", "1.0.9"))
        assertTrue(Updater.isNewer("1.0.10", "1.0.9"))
        assertTrue(Updater.isNewer("v2", "1.9.9"))
    }

    @Test
    fun sameOrOlderIsNotNewer() {
        assertFalse(Updater.isNewer("v1.0.4", "1.0.4"))
        assertFalse(Updater.isNewer("v1.0.3", "1.0.4"))
        assertFalse(Updater.isNewer("", "1.0.4"))
        assertFalse(Updater.isNewer("v", "1.0.4"))
    }

    @Test
    fun tagsParseToNumbers() {
        assertEquals(listOf(1, 0, 5), Updater.parts("v1.0.5"))
        assertEquals(listOf(1, 0, 0), Updater.parts("1.0.0"))
    }

    @Test
    fun urlsPointAtTheRealRepo() {
        assertEquals(
            "https://api.github.com/repos/tefaalexandria/maamouriyati/releases/latest",
            Updater.API_URL
        )
        assertEquals(
            "https://github.com/tefaalexandria/maamouriyati/releases/latest",
            Updater.RELEASES_URL
        )
    }
}
