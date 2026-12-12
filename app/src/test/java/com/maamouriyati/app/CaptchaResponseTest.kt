package com.maamouriyati.app

import com.maamouriyati.app.data.EtaPortal
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * فحص نوع رد الكابتشا: البوابة ساعات بترجّع صفحة HTML أو رد فاضي بدل صورة،
 * وده اللي كان بيخلي الشاشة تعرض مربع مكسور من غير أي رسالة.
 */
class CaptchaResponseTest {

    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test
    fun gifPngAndJpegAreAccepted() {
        assertTrue(EtaPortal.isImage(bytes(0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0xC8, 0x00))) // GIF89a
        assertTrue(EtaPortal.isImage(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))) // PNG
        assertTrue(EtaPortal.isImage(bytes(0xFF, 0xD8, 0xFF, 0xE0, 0x00, 0x10, 0x4A, 0x46))) // JPEG
    }

    @Test
    fun htmlAndShortResponsesAreRejected() {
        val html = "<!DOCTYPE html><html><head><title>خطأ</title></head></html>".toByteArray()
        assertFalse(EtaPortal.isImage(html))
        assertFalse(EtaPortal.isImage(ByteArray(0)))
        assertFalse(EtaPortal.isImage(bytes(0x00, 0x01)))
    }
}
