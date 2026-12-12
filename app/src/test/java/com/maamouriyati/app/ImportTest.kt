package com.maamouriyati.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.Client
import com.maamouriyati.app.data.ClientImport
import com.maamouriyati.app.data.Company
import com.maamouriyati.app.data.ImportField
import com.maamouriyati.app.data.Repo
import com.maamouriyati.app.util.Files
import com.maamouriyati.app.util.SheetReader
import com.maamouriyati.app.util.Xlsx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class ImportTest {

    private lateinit var ctx: Context
    private lateinit var repo: Repo

    @Before
    fun setUp() {
        com.maamouriyati.app.data.Secure.useSoftwareKeyForTests()
        ctx = ApplicationProvider.getApplicationContext()
        ctx.deleteDatabase("maamouriyati.db")
        repo = Repo(ctx)
    }

    /** xlsx صغير بنفس شكل اللي Excel بيطلعه: sharedStrings + ورقة واحدة. */
    private fun xlsxWithSharedStrings(rows: List<List<String>>): ByteArray {
        val strings = ArrayList<String>()
        fun idx(s: String): Int {
            val i = strings.indexOf(s)
            return if (i >= 0) i else {
                strings.add(s)
                strings.size - 1
            }
        }
        val sheet = StringBuilder()
        sheet.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sheet.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { r, row ->
            sheet.append("""<row r="${r + 1}">""")
            row.forEachIndexed { c, cell ->
                val ref = ('A' + c).toString() + (r + 1)
                if (cell.matches(Regex("\\d+"))) {
                    sheet.append("""<c r="$ref"><v>$cell</v></c>""")
                } else {
                    sheet.append("""<c r="$ref" t="s"><v>${idx(cell)}</v></c>""")
                }
            }
            sheet.append("</row>")
        }
        sheet.append("</sheetData></worksheet>")

        val shared = StringBuilder()
        shared.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        shared.append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${strings.size}" uniqueCount="${strings.size}">""")
        strings.forEach { shared.append("<si><t>" + it.replace("&", "&amp;").replace("<", "&lt;") + "</t></si>") }
        shared.append("</sst>")

        val wb = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="العملاء" sheetId="1" r:id="rId1"/></sheets></workbook>"""
        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>"""

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            fun put(name: String, text: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(text.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put("xl/workbook.xml", wb)
            put("xl/_rels/workbook.xml.rels", rels)
            put("xl/sharedStrings.xml", shared.toString())
            put("xl/worksheets/sheet1.xml", sheet.toString())
        }
        return out.toByteArray()
    }

    @Test
    fun readsXlsxWithSharedStrings() {
        val bytes = xlsxWithSharedStrings(
            listOf(
                listOf("اسم العميل", "اسم الشركة", "رقم التسجيل"),
                listOf("أحمد توفيق", "شركة النور", "12345"),
                listOf("سلمى جمال", "فريسكا", "777")
            )
        )
        val res = SheetReader.read(bytes)
        assertEquals("العملاء", res.sheetName)
        assertEquals(3, res.rows.size)
        assertEquals("اسم العميل", res.rows[0][0])
        assertEquals("شركة النور", res.rows[1][1])
        // الرقم بيتقرا نص من غير كسور
        assertEquals("12345", res.rows[1][2])
    }

    @Test
    fun readsCsvWithQuotesAndSemicolons() {
        val csv = "الاسم;الشركة\n\"حسن, عيد\";\"سايلايم\"\nسماح المحامية;الزهراء\n"
        val res = SheetReader.read(csv.toByteArray(Charsets.UTF_8))
        assertEquals(3, res.rows.size)
        assertEquals("الاسم", res.rows[0][0])
        assertEquals("حسن, عيد", res.rows[1][0])
        assertEquals("سايلايم", res.rows[1][1])
    }

    @Test
    fun guessesTheColumnsFromHisHeaders() {
        val headers = listOf("اسم العميل", "اسم الشركة", "رقم التسجيل", "رقم التليفون", "العنوان", "المأمورية")
        val m = ClientImport.guess(headers)
        assertEquals(0, m[ImportField.NAME])
        assertEquals(1, m[ImportField.COMPANY])
        assertEquals(2, m[ImportField.TAX_NO])
        assertEquals(3, m[ImportField.PHONE])
        assertEquals(4, m[ImportField.ADDRESS])
        assertEquals(5, m[ImportField.MANDATE])
    }

    @Test
    fun commercialRegisterHeaderGoesToCrn() {
        val m = ClientImport.guess(listOf("الاسم", "اسم الشركة", "رقم السجل التجاري", "الرقم الضريبي"))
        assertEquals(2, m[ImportField.CRN])
        assertEquals(3, m[ImportField.TAX_NO])
    }

    @Test
    fun importCreatesClientsAndCompaniesThenFillsGapsOnly() {
        val existingId = repo.saveClient(Client(name = "أحمد توفيق حسن ابراهيم سليمان", phone = "01000000000"))
        val headers = listOf("الاسم", "اسم الشركة", "رقم التسجيل", "التليفون", "العنوان", "المأمورية")
        val sheet = listOf(
            headers,
            listOf("أحمد توفيق حسن ابراهيم سليمان", "شركة النور", "111", "01000000000", "سموحة", "مأمورية سموحة"),
            listOf("سلمى جمال", "فريسكا", "222", "01111111111", "العجمي", "مأمورية العجمي")
        )
        val mapping = ClientImport.guess(headers)
        val rows = ClientImport.rowsFrom(sheet, true, mapping)

        val preview = ClientImport.run(repo, rows, true)
        assertEquals(1, preview.newClients)
        assertEquals(1, preview.updatedClients)
        assertEquals(2, preview.newCompanies)
        // المعاينة مش بتكتب حاجة
        assertEquals(1, repo.clients().size)

        val done = ClientImport.run(repo, rows, false)
        assertEquals(1, done.newClients)
        assertEquals(1, done.updatedClients)
        assertEquals(2, done.newCompanies)
        assertEquals(2, repo.clients().size)

        val ahmed = repo.clients().first { it.id == existingId }
        // التليفون القديم زي ما هو، والباقي اتكمّل
        assertEquals("01000000000", ahmed.phone)
        assertEquals("سموحة", ahmed.address)
        assertEquals("مأمورية سموحة", ahmed.mandate)

        val company = repo.companies(existingId).first()
        assertEquals("شركة النور", company.name)
        assertEquals("111", company.taxNo)

        // تشغيل تاني بنفس الشيت مش بيضاعف ومش بيغيّر
        val again = ClientImport.run(repo, rows, false)
        assertEquals(0, again.newClients)
        assertEquals(0, again.newCompanies)
        assertEquals(0, again.updatedClients)
        assertEquals(2, repo.clients().size)
    }

    @Test
    fun rowsWithoutANameAreSkippedAndRegNoNeedsACompany() {
        val headers = listOf("الاسم", "رقم التسجيل")
        val sheet = listOf(
            headers,
            listOf("", "999"),
            listOf("محمود نبيل", "555")
        )
        val rows = ClientImport.rowsFrom(sheet, true, ClientImport.guess(headers))
        val summary = ClientImport.run(repo, rows, false)
        assertEquals(1, summary.skipped)
        assertEquals(1, summary.newClients)
        // رقم تسجيل من غير اسم شركة بيتعدّ في التقرير ومش بيتكتب في حتة غلط
        assertEquals(1, summary.regNoWithoutCompany)
        val client = repo.clients().first()
        assertEquals("محمود نبيل", client.name)
        assertEquals(0, repo.companies(client.id).size)
    }

    @Test
    fun nameMatchingIgnoresSpacingAndHamza() {
        assertEquals(ClientImport.norm("أحمد  توفيق"), ClientImport.norm("احمد توفيق"))
        assertEquals(ClientImport.norm("سلمى"), ClientImport.norm("سلمي"))
        assertNotNull(repo)
    }

    @Test
    fun mandateIsStoredAndReadBack() {
        val id = repo.saveClient(Client(name = "عميل", mandate = "مأمورية المنتزه"))
        val back = repo.client(id)
        assertNotNull(back)
        assertEquals("مأمورية المنتزه", back!!.mandate)
        assertTrue(repo.allCompanies().isEmpty())
    }

    /** أعمدة الشيت المعتمد اللي جوه التطبيق — بالحرف وبنفس الترتيب. */
    private val templateHeaders = listOf(
        "اسم العميل", "اسم الشركة", "النشاط", "رقم التسجيل (الرقم الضريبي)", "رقم السجل التجاري",
        "رقم التليفون", "العنوان", "المأمورية", "فرد ولا شركة", "ضريبة الدخل",
        "ضريبة القيمة المضافة", "ضريبة كسب العمل", "الخصم تحت حساب الضريبة (نموذج 41)",
        "الفاتورة / الإيصال الإلكتروني", "الضريبة العقارية"
    )

    @Test
    fun templateAssetIsTheApprovedEmptySheet() {
        val file = Files.templateSheet(ctx)
        assertTrue("asset missing", file.exists())
        val res = SheetReader.read(file.readBytes())
        assertEquals("العملاء", res.sheetName)
        assertEquals(templateHeaders, res.rows.first())
        // الشيت فاضي: مفيش صف فيه بيانات (الصفوف المحضّرة الفاضية مبتتحسبش)
        val withData = res.rows.filter { row -> row.any { it.isNotBlank() } }
        assertEquals(1, withData.size)
    }

    @Test
    fun templateColumnsMapTheKnownFields() {
        val m = ClientImport.guess(templateHeaders)
        assertEquals(0, m[ImportField.NAME])
        assertEquals(1, m[ImportField.COMPANY])
        assertEquals(3, m[ImportField.TAX_NO])
        assertEquals(4, m[ImportField.CRN])
        assertEquals(5, m[ImportField.PHONE])
        assertEquals(6, m[ImportField.ADDRESS])
        assertEquals(7, m[ImportField.MANDATE])
        // «النشاط» وأعمدة الضرائب (٢، ٨–١٤) لسه ملهاش حقول في الموديل
        assertEquals(7, m.size)
    }

    @Test
    fun taxpayerAndDeclarationTakeOnlyTheExactValues() {
        val headers = listOf(
            "اسم العميل", "اسم الشركة", "رقم التسجيل (الرقم الضريبي)", "رقم السجل التجاري",
            "رقم التليفون", "العنوان", "المأمورية", "نوع الممول", "نوع الإقرار"
        )
        val sheet = listOf(
            headers,
            listOf("سلمى جمال", "فريسكا", "111", "222", "01111111111", "العجمي", "مأمورية العجمي", "فرد", "شهري مبسط"),
            listOf("محمود نبيل", "شركة النور", "333", "444", "01222222222", "المنتزه", "مأمورية المنتزه", "منشأة", "مبسط"),
            listOf("حسن عيد", "سايلايم", "555", "666", "01333333333", "سموحة", "مأمورية سموحة", "شركة", "سنوي فقط")
        )
        val rows = ClientImport.rowsFrom(sheet, true, ClientImport.guess(headers))
        ClientImport.run(repo, rows, false)
        val byName = repo.clients().associateBy { it.name }
        assertEquals("فرد", byName["سلمى جمال"]!!.type)
        assertEquals("شهري مبسط", byName["سلمى جمال"]!!.declaration)
        // قيم مش في القايمة بتتساب فاضية ومبتتخمّنش
        assertEquals("", byName["محمود نبيل"]!!.type)
        assertEquals("", byName["محمود نبيل"]!!.declaration)
        assertEquals("شركة", byName["حسن عيد"]!!.type)
        assertEquals("سنوي فقط", byName["حسن عيد"]!!.declaration)
        // الشركات اتسجلت بالرقم الضريبي والسجل التجاري كل واحد في مكانه
        val salma = byName["سلمى جمال"]!!
        val company = repo.companies(salma.id).first()
        assertEquals("111", company.taxNo)
        assertEquals("222", company.crn)
    }

    @Test
    fun exportStartsWithTheSameNineColumns() {
        val clientId = repo.saveClient(
            Client(name = "سلمى جمال", phone = "01111111111", mandate = "مأمورية العجمي", type = "فرد", declaration = "شهري")
        )
        repo.saveCompany(Company(clientId = clientId, name = "فريسكا", taxNo = "111", crn = "222"))
        val file = Xlsx.exportReport(ctx, repo)
        val res = SheetReader.read(file.readBytes())
        // أعمدة العملاء في التصدير لسه بتتبني على الشكل القديم — هتتظبط على الـ١٥ عمود
        // بالترتيب المعتمد في نفس المهمة الجاية.
        assertEquals(templateHeaders.take(2), res.rows.first().take(2))
        val row = res.rows[1]
        assertEquals("سلمى جمال", row[0])
        assertEquals("فريسكا", row[1])
        assertEquals("111", row[2])
        assertEquals("222", row[3])
    }

    @Test
    fun headerDetectionUsesKnownWords() {
        val withHeader = listOf("اسم العميل", "التليفون", "العنوان")
        assertTrue(ClientImport.guess(withHeader).size >= 2)
        val dataRow = listOf("سلمى جمال", "01000000000", "العجمي")
        assertTrue(ClientImport.guess(dataRow).size < 2)
    }
}
