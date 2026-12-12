package com.maamouriyati.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.ClientImport
import com.maamouriyati.app.data.ImportField
import com.maamouriyati.app.data.Repo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** استيراد شيت كامل زي شيت أحمد: ٥٠ صف، ١٥ عمود، وفيهم اسم مكرر وأفراد من غير شركة. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class ImportEndToEndTest {

    private lateinit var ctx: Context
    private lateinit var repo: Repo

    @Before
    fun setUp() {
        com.maamouriyati.app.data.Secure.useSoftwareKeyForTests()
        ctx = ApplicationProvider.getApplicationContext()
        ctx.deleteDatabase("maamouriyati.db")
        repo = Repo(ctx)
    }

    private val headers = listOf(
        "اسم العميل", "اسم الشركة", "النشاط", "رقم التسجيل (الرقم الضريبي)", "رقم السجل التجاري",
        "رقم التليفون", "العنوان", "المأمورية", "فرد ولا شركة", "ضريبة الدخل",
        "ضريبة القيمة المضافة", "ضريبة كسب العمل", "الخصم تحت حساب الضريبة (نموذج 41)",
        "الفاتورة / الإيصال الإلكتروني", "الضريبة العقارية"
    )

    private fun sheetRows(): List<List<String>> {
        val rows = ArrayList<List<String>>()
        rows.add(headers)
        for (i in 1..50) {
            val name = if (i == 50) "سلمى جمال" else "عميل رقم $i"
            val company = if (i % 10 == 0) "" else "شركة رقم $i"
            rows.add(
                listOf(
                    name, company, "تجارة", "20012345$i", "CRN$i", "0100000000$i",
                    "الإسكندرية $i", "مأمورية سموحة", if (i % 2 == 0) "شركة" else "فرد",
                    "نعم", "لا", "لا", "لا", "لا", "لا"
                )
            )
        }
        return rows
    }

    @Test
    fun previewThenImportWritesEverything() {
        val sheet = sheetRows()
        val mapping = ClientImport.guess(headers)
        assertEquals("لازم يتعرف على اسم العميل", 0, mapping[ImportField.NAME])
        val rows = ClientImport.rowsFrom(sheet, true, mapping)
        assertEquals(50, rows.size)

        val preview = ClientImport.run(repo, rows, true)
        println("preview=" + preview)
        assertEquals(50, preview.rows)
        assertEquals(0, preview.skipped)
        assertTrue("المعاينة لازم تلاقي عملاء جداد", preview.newClients > 0)
        assertEquals("المعاينة مش بتكتب", 0, repo.clients().size)

        val done = ClientImport.run(repo, rows, false)
        println("done=" + done)
        assertEquals("الاستيراد لازم يكتب نفس عدد المعاينة", preview.newClients, done.newClients)
        assertEquals(preview.newCompanies, done.newCompanies)
        assertEquals(preview.newClients, repo.clients().size)
        assertEquals(preview.newCompanies, repo.allCompanies().size)

        // تشغيل تاني على نفس الشيت ميفتحش ولا يضيف
        val again = ClientImport.run(repo, rows, false)
        assertEquals(0, again.newClients)
        assertEquals(0, again.newCompanies)
        assertEquals(preview.newClients, repo.clients().size)
    }
}
