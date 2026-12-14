package com.maamouriyati.app

import com.maamouriyati.app.data.EtaPortal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** قراءة صفحة بيانات الممول: الحقول واللينكات وأشكال الـHTML المختلفة. */
class EtaProfileTest {

    @Test
    fun readsLabelValueSpans() {
        val html = """
            <div class="trn-inquiry-result-card">
              <div class="trn-result-row">
                <span class="trn-result-label">Taxpayer Name:</span>
                <span class="trn-result-value" dir="rtl">ايمن عبدالمحسن شبيه اسماعيل</span>
              </div>
              <div class="trn-result-row">
                <span class="trn-result-label">TRN Status:</span>
                <span class="trn-result-value">الممول عامل</span>
              </div>
            </div>
        """.trimIndent()
        val fields = EtaPortal.extractFields(html)
        assertEquals(2, fields.size)
        assertEquals("Taxpayer Name", fields[0].label)
        assertEquals("ايمن عبدالمحسن شبيه اسماعيل", fields[0].value)
        assertEquals("TRN Status", fields[1].label)
        assertEquals("الممول عامل", fields[1].value)
    }

    @Test
    fun readsTableRowsAndDefinitionLists() {
        val html = """
            <table class="table">
              <tr><th>العنوان</th><td>١٥ شارع سعد زغلول، الإسكندرية</td></tr>
              <tr><th>المأمورية</th><td>مأمورية ضرائب المنتزه أول</td></tr>
            </table>
            <dl>
              <dt>النشاط</dt><dd>تجارة التجزئة</dd>
              <dt>تاريخ التسجيل</dt><dd>2019-07-01</dd>
            </dl>
        """.trimIndent()
        val fields = EtaPortal.extractFields(html)
        val byLabel = fields.associate { it.label to it.value }
        assertEquals("١٥ شارع سعد زغلول، الإسكندرية", byLabel["العنوان"])
        assertEquals("مأمورية ضرائب المنتزه أول", byLabel["المأمورية"])
        assertEquals("تجارة التجزئة", byLabel["النشاط"])
        assertEquals("2019-07-01", byLabel["تاريخ التسجيل"])
    }

    @Test
    fun readsLabelFollowedByInputValue() {
        val html = """
            <div class="form-group">
              <label for="NationalId">الرقم القومي</label>
              <input id="NationalId" type="text" value="28602120101234" />
            </div>
        """.trimIndent()
        val fields = EtaPortal.extractFields(html)
        assertEquals(1, fields.size)
        assertEquals("الرقم القومي", fields[0].label)
        assertEquals("28602120101234", fields[0].value)
    }

    @Test
    fun ignoresScriptsEmptyValuesAndDuplicates() {
        val html = """
            <script>var x = '<span class="label">كلام</span><span class="value">جوه سكريبت</span>';</script>
            <span class="label">العنوان</span><span class="value">الإسكندرية</span>
            <span class="label">العنوان</span><span class="value">حاجة تانية</span>
            <span class="label">فاضي</span><span class="value">   </span>
        """.trimIndent()
        val fields = EtaPortal.extractFields(html)
        assertEquals(1, fields.size)
        assertEquals("العنوان", fields[0].label)
        assertEquals("الإسكندرية", fields[0].value)
    }

    @Test
    fun findsProfileLinksAndSkipsLoginLinks() {
        val html = """
            <a href="/ETax/Account/Login">دخول</a>
            <a href="/ETax/Account/Logout">خروج</a>
            <a href="/ETax/TaxPayer/Profile">بيانات الممول</a>
            <a href="/ETax/Home/Index">الرئيسية</a>
            <a href="/ETax/TaxPayer/Registration">الملف الضريبي</a>
        """.trimIndent()
        val links = EtaPortal.findProfileLinks(html, "https://eservice.incometax.gov.eg/ETax/Home/Index")
        assertEquals(2, links.size)
        assertEquals("https://eservice.incometax.gov.eg/ETax/TaxPayer/Profile", links[0])
        assertEquals("https://eservice.incometax.gov.eg/ETax/TaxPayer/Registration", links[1])
    }

    @Test
    fun recognisesLoginAndFailurePages() {
        assertTrue(EtaPortal.isLoginOrFailure("https://eservice.incometax.gov.eg/ETax/Account/Login?ReturnUrl=%2F"))
        assertTrue(EtaPortal.isLoginOrFailure("https://eservice.incometax.gov.eg/ETax/Home/OperationFailedPage"))
        assertFalse(EtaPortal.isLoginOrFailure("https://eservice.incometax.gov.eg/ETax/TaxPayer/Profile"))
    }
}
