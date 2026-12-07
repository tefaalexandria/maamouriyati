package com.maamouriyati.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.*
import com.maamouriyati.app.util.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class XlsxTest {

    private lateinit var ctx: Context
    private lateinit var repo: Repo

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.deleteDatabase("maamouriyati.db")
        repo = Repo(ctx)
    }

    /** يقرأ zip ويرجع map بالاسم -> المحتوى، ويتأكد إن كل XML سليم. */
    private fun readZip(bytes: ByteArray): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        ZipInputStream(bytes.inputStream()).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                val text = zis.readBytes().toString(Charsets.UTF_8)
                if (e.name.endsWith(".xml") || e.name.endsWith(".rels")) {
                    // لازم كل XML يتحلل من غير أخطاء
                    DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
                        .newDocumentBuilder().parse(text.byteInputStream(Charsets.UTF_8))
                }
                out[e.name] = text
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        return out
    }

    @Test
    fun workbook_isValidZipOfXml_withRtlAndRealNumbers() {
        val sheet = XSheet(
            "العملاء",
            listOf("الاسم", "المبلغ (ج.م)", "التاريخ"),
            listOf(20, 16, 14),
            listOf(
                listOf(XText("أحمد & شركاه"), XMoney(123456), XDate(Today.parse("2026-12-06")!!.time)),
                listOf(XText("سارة"), XNum(7.0), XBlank)
            )
        )
        val bos = ByteArrayOutputStream()
        Xlsx.build(listOf(sheet), bos)
        val parts = readZip(bos.toByteArray())

        assertTrue(parts.containsKey("[Content_Types].xml"))
        assertTrue(parts.containsKey("xl/workbook.xml"))
        assertTrue(parts.containsKey("xl/styles.xml"))
        assertTrue(parts.containsKey("xl/worksheets/sheet1.xml"))

        val wb = parts["xl/workbook.xml"]!!
        assertTrue("اسم الشيت العربي لازم يظهر", wb.contains("العملاء"))

        val ws = parts["xl/worksheets/sheet1.xml"]!!
        assertTrue("الشيت لازم يكون من اليمين للشمال", ws.contains("rightToLeft=\"1\""))
        assertTrue("الهيدر العربي", ws.contains("المبلغ (ج.م)"))
        assertTrue("ال& لازم تتهرب", ws.contains("&amp;"))
        assertTrue("المبلغ لازم يكون رقم حقيقي مش نص", ws.contains("<v>1234.56</v>"))
        assertTrue("الخلية الرقمية مش inlineStr", ws.contains("<c r=\"B2\" s=\"2\"><v>1234.56</v></c>"))
        assertTrue("التاريخ لازم يكون رقم مسلسل بتنسيق تاريخ", ws.contains("<c r=\"C2\" s=\"3\"><v>"))
        assertFalse("مفيش خلايا فاضية مكتوبة", ws.contains("<c r=\"C3\""))
    }

    @Test
    fun exportReport_hasAllSevenSheets_andReadsRealData() {
        val cid = repo.saveClient(Client(name = "أحمد توفيق", phone = "01000000000"))
        val coid = repo.saveCompany(Company(clientId = cid, name = "شركة النور", legalForm = "ش.م.م"))
        val tid = repo.saveTask(Task(clientId = cid, companyId = coid, title = "تأسيس شركة", dueDate = "2026-12-20"))
        val sid = repo.saveStep(Step(taskId = tid, title = "عقد التأسيس", date = "2026-12-10", sortOrder = 1))
        repo.addAction(sid, ACTION_DONE, "تحرير العقد", "2026-12-09", "")
        repo.addAction(sid, ACTION_PENDING, "تصديق الشهر العقاري", "", "")
        repo.saveExpense(Expense(taskId = tid, stepId = sid, name = "رسوم", amountPiastres = 25050, date = "2026-12-09"))

        val f = Xlsx.exportReport(ctx, repo)
        assertTrue(f.exists() && f.length() > 0)
        val parts = readZip(f.readBytes())

        val wb = parts["xl/workbook.xml"]!!
        listOf("العملاء", "الشركات", "التاسكات", "الخطوات", "إجراءات الخطوات", "المصروفات", "القوالب").forEach {
            assertTrue("شيت ناقص: $it", wb.contains("name=\"$it\""))
        }

        val clientsSheet = parts["xl/worksheets/sheet1.xml"]!!
        assertTrue(clientsSheet.contains("أحمد توفيق"))

        // ورقة المصروفات (السادسة): 250.50 ج.م كرقم حقيقي
        val expensesSheet = parts["xl/worksheets/sheet6.xml"]!!
        assertTrue("المبلغ بالجنيه مش بالقروش", expensesSheet.contains("<v>250.5</v>"))
        assertTrue(expensesSheet.contains("رسوم"))

        // ورقة الإجراءات (الخامسة): نوع الإجراء بالعربي
        val actionsSheet = parts["xl/worksheets/sheet5.xml"]!!
        assertTrue(actionsSheet.contains("منفذ"))
        assertTrue(actionsSheet.contains("متبقي"))
    }
}
