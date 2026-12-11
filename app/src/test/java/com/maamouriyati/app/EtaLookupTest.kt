package com.maamouriyati.app

import com.maamouriyati.app.data.EtaLookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import androidx.test.ext.junit.runners.AndroidJUnit4

/**
 * قراءة رد خدمة الاستعلام العامة بتاعة مصلحة الضرائب.
 * الردود هنا منقولة بالحرف من ردود حقيقية اتسجلت من الخدمة نفسها.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class EtaLookupTest {

    private val foundJson = """[{"command":"update_build_id","old":"form-E0xkbkVGBbtglNdw_lpa0wjD82c6QwOJQux8OlQr1mg","new":"form-dB2zDyXwAEKvZnv2Y738wzCuLj9xmTnKDtqOTUtTAs0"},{"command":"insert","method":"html","selector":".trn-inquiry-result","data":"\u003Cdiv class=\u0022trn-inquiry-result-card\u0022\u003E\u003Cdiv class=\u0022trn-result-row\u0022\u003E\u003Cspan class=\u0022trn-result-label\u0022\u003ETaxpayer Name:\u003C\/span\u003E\u003Cspan class=\u0022trn-result-value\u0022 dir=\u0022rtl\u0022\u003E\u0633\u0644\u0645\u064a \u062c\u0645\u0627\u0644 \u064a\u062d\u064a\u064a \u0645\u062d\u0645\u062f \u0645\u0637\u0631\u003C\/span\u003E\u003C\/div\u003E\u003Cdiv class=\u0022trn-result-row\u0022\u003E\u003Cspan class=\u0022trn-result-label\u0022\u003ETRN Status:\u003C\/span\u003E\u003Cspan class=\u0022trn-result-value\u0022\u003E\u0627\u0644\u0645\u0645\u0648\u0644 \u0639\u0627\u0645\u0644\u003C\/span\u003E\u003C\/div\u003E\u003C\/div\u003E","settings":null}]"""

    private val emptyRecordJson = """[{"command":"update_build_id","old":"form-OelokUU_RnlOlSFXM2riN0e7DC5gbMWZ5_BvoKF0OcE","new":"form-9FD3BffVV-pqWcc1H01kT3warnJBJ4E48gnxiJ2wWXA"},{"command":"insert","method":"html","selector":".trn-inquiry-result","data":"\u003Cdiv class=\u0022trn-inquiry-result-card\u0022\u003E\u003Cdiv class=\u0022trn-result-row\u0022\u003E\u003Cspan class=\u0022trn-result-label\u0022\u003ETaxpayer Name:\u003C\/span\u003E\u003Cspan class=\u0022trn-result-value\u0022 dir=\u0022rtl\u0022\u003E \u003C\/span\u003E\u003C\/div\u003E\u003Cdiv class=\u0022trn-result-row\u0022\u003E\u003Cspan class=\u0022trn-result-label\u0022\u003ETRN Status:\u003C\/span\u003E\u003Cspan class=\u0022trn-result-value\u0022\u003E\u0627\u0644\u0645\u0645\u0648\u0644 \u063a\u064a\u0631 \u0639\u0627\u0645\u0644\u003C\/span\u003E\u003C\/div\u003E\u003C\/div\u003E","settings":null}]"""

    private val missingJson = """[{"command":"update_build_id","old":"form-9FD3BffVV-pqWcc1H01kT3warnJBJ4E48gnxiJ2wWXA","new":"form-rGkFQy0zHg5zapikcD_W7zWcE-8GWsDe52sqQwC2MP0"},{"command":"insert","method":"html","selector":".trn-inquiry-result","data":"\u003Cdiv class=\u0022trn-inquiry-error\u0022\u003ENo record found for TRN 999999999.\u003C\/div\u003E","settings":null}]"""

    @Test
    fun readsNameAndStatus() {
        val r = EtaLookup.parseResponse(foundJson)
        assertTrue(r is EtaLookup.Outcome.Found)
        val f = r as EtaLookup.Outcome.Found
        assertEquals("سلمي جمال يحيي محمد مطر", f.name)
        assertEquals("الممول عامل", f.status)
    }

    @Test
    fun emptyNameMeansNotFound() {
        assertEquals(EtaLookup.Outcome.NotFound, EtaLookup.parseResponse(emptyRecordJson))
    }

    @Test
    fun errorBlockMeansNotFound() {
        assertEquals(EtaLookup.Outcome.NotFound, EtaLookup.parseResponse(missingJson))
    }

    @Test
    fun garbageIsAFailureNotANotFound() {
        assertTrue(EtaLookup.parseResponse("not json") is EtaLookup.Outcome.Failed)
        assertTrue(EtaLookup.parseResponse("[]") is EtaLookup.Outcome.Failed)
    }

    @Test
    fun picksTheBuildIdOfTheInquiryForm() {
        val page = """<form id="trn-inquiry-form"><input name="form_build_id" value="form-FIRSTFORM" /></form>
<form id="trn-inquiry-form-2"><div><input name="trn" /></div><input name="form_build_id" value="form-INQUIRY" /><input name="form_id" value="trn_inquiry_form" /></form>"""
        assertEquals("form-INQUIRY", EtaLookup.formBuildId(page))
    }

    @Test
    fun normalizesArabicDigitsAndSeparators() {
        assertEquals("579924076", EtaLookup.normalize("٥٧٩٩٢٤٠٧٦"))
        assertEquals("579924076", EtaLookup.normalize(" 579-924 076 "))
        assertEquals("", EtaLookup.normalize("abc"))
    }
}
