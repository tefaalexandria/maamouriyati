package com.maamouriyati.app.util

import com.maamouriyati.app.data.I18n
import android.content.Context
import com.maamouriyati.app.data.*
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** خلية في ملف Excel. */
sealed interface XCell
data class XText(val value: String) : XCell
data class XNum(val value: Double) : XCell
data class XMoney(val piastres: Long) : XCell
data class XDate(val epochMillis: Long) : XCell
object XBlank : XCell

class XSheet(
    val name: String,
    val headers: List<String>,
    val widths: List<Int>,
    val rows: List<List<XCell>>
)

/**
 * كاتب xlsx بسيط من غير أي مكتبة خارجية: ملف xlsx هو zip من XML.
 * بيدعم RTL على مستوى الشيت، نصوص UTF-8، أرقام حقيقية، وتواريخ بتنسيق تاريخ.
 */
object Xlsx {

    fun build(sheets: List<XSheet>, out: OutputStream) {
        ZipOutputStream(BufferedOutputStream(out)).use { zos ->
            entry(zos, "[Content_Types].xml", contentTypes(sheets.size))
            entry(zos, "_rels/.rels", rootRels())
            entry(zos, "xl/workbook.xml", workbook(sheets))
            entry(zos, "xl/_rels/workbook.xml.rels", workbookRels(sheets.size))
            entry(zos, "xl/styles.xml", styles())
            sheets.forEachIndexed { i, s ->
                entry(zos, "xl/worksheets/sheet${i + 1}.xml", sheet(s))
            }
        }
    }

    private fun entry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun esc(s: String): String = buildString {
        for (ch in s) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n' -> append("&#10;")
                '\r' -> {}
                else -> if (ch.code >= 32) append(ch)
            }
        }
    }

    private fun col(i: Int): String {
        var n = i + 1
        val sb = StringBuilder()
        while (n > 0) {
            val r = (n - 1) % 26
            sb.insert(0, ('A' + r))
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    private fun contentTypes(count: Int): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        sb.append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        sb.append("""<Default Extension="xml" ContentType="application/xml"/>""")
        sb.append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        sb.append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..count) {
            sb.append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        sb.append("</Types>")
        return sb.toString()
    }

    private fun rootRels(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private fun workbook(sheets: List<XSheet>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        sb.append("""<sheets>""")
        sheets.forEachIndexed { i, s ->
            val name = s.name.take(31).replace(Regex("[\\[\\]:*?/\\\\]"), " ")
            sb.append("""<sheet name="${esc(name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""")
        }
        sb.append("</sheets></workbook>")
        return sb.toString()
    }

    private fun workbookRels(count: Int): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..count) {
            sb.append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        sb.append("""<Relationship Id="rId${count + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        sb.append("</Relationships>")
        return sb.toString()
    }

    private fun styles(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<numFmts count="2">""" +
            """<numFmt numFmtId="164" formatCode="yyyy-mm-dd"/>""" +
            """<numFmt numFmtId="165" formatCode="#,##0.00"/>""" +
            """</numFmts>""" +
            // 0: خط عادي 12  1: خط عريض أبيض 12 (لصف العناوين)
            """<fonts count="2">""" +
            """<font><sz val="12"/><name val="Calibri"/></font>""" +
            """<font><b/><sz val="12"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>""" +
            """</fonts>""" +
            // 0: بدون تعبئة  1: رمادي فاتح (مطلوب)  2: أخضر غامق للعناوين
            """<fills count="3">""" +
            """<fill><patternFill patternType="none"/></fill>""" +
            """<fill><patternFill patternType="gray125"/></fill>""" +
            """<fill><patternFill patternType="solid"><fgColor rgb="FF0B4A2E"/><bgColor indexed="64"/></patternFill></fill>""" +
            """</fills>""" +
            // حدود رفيعة على كل الجهات — بتتطبق على كل خلية عشان الجدول يبان واضح
            """<borders count="2">""" +
            """<border><left/><right/><top/><bottom/><diagonal/></border>""" +
            """<border><left style="thin"><color rgb="FF9AA39B"/></left><right style="thin"><color rgb="FF9AA39B"/></right>""" +
            """<top style="thin"><color rgb="FF9AA39B"/></top><bottom style="thin"><color rgb="FF9AA39B"/></bottom><diagonal/></border>""" +
            """</borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="4">""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>""" +
            """<xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>""" +
            """<xf numFmtId="165" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>""" +
            """<xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>""" +
            """</cellXfs>""" +
            """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
            """</styleSheet>"""

    private fun sheet(s: XSheet): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView rightToLeft="1" workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        sb.append("""<sheetFormatPr defaultRowHeight="15"/>""")
        if (s.widths.isNotEmpty()) {
            sb.append("<cols>")
            s.widths.forEachIndexed { i, w ->
                sb.append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""")
            }
            sb.append("</cols>")
        }
        sb.append("<sheetData>")

        // صف العناوين
        sb.append("""<row r="1" ht="30" customHeight="1">""")
        s.headers.forEachIndexed { i, h ->
            sb.append("""<c r="${col(i)}1" s="1" t="inlineStr"><is><t xml:space="preserve">${esc(h)}</t></is></c>""")
        }
        sb.append("</row>")

        s.rows.forEachIndexed { r, row ->
            val rn = r + 2
            sb.append("""<row r="$rn" ht="22" customHeight="1">""")
            row.forEachIndexed { i, cell ->
                val ref = col(i) + rn
                when (cell) {
                    is XText -> if (cell.value.isNotBlank()) {
                        sb.append("""<c r="$ref" s="0" t="inlineStr"><is><t xml:space="preserve">${esc(cell.value)}</t></is></c>""")
                    }
                    is XNum -> sb.append("""<c r="$ref" s="0"><v>${cell.value}</v></c>""")
                    is XMoney -> sb.append("""<c r="$ref" s="2"><v>${cell.piastres / 100.0}</v></c>""")
                    is XDate -> if (cell.epochMillis > 0) {
                        sb.append("""<c r="$ref" s="3"><v>${serial(cell.epochMillis)}</v></c>""")
                    }
                    XBlank -> {}
                }
            }
            sb.append("</row>")
        }

        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    /** رقم اليوم في نظام Excel (بداية من 1899-12-30). */
    private fun serial(epochMillis: Long): Long {
        val days = (epochMillis - (-2208988800000L)) / 86400000L
        return days
    }

    private fun dateCell(s: String): XCell {
        if (s.isBlank()) return XBlank
        val d = Today.parse(s) ?: return XText(s)
        return XDate(d.time)
    }

    /** يبني ملف Excel كامل من قاعدة البيانات. */
    fun exportReport(ctx: Context, repo: Repo): File {
        val clients = repo.clients()
        val clientName = clients.associate { it.id to it.name }
        val companies = repo.allCompanies()
        val companyName = companies.associate { it.id to it.name }
        val tasks = repo.tasks(null).map { it.task }
        val taskTitle = tasks.associate { it.id to it.title }
        val steps = repo.allSteps()
        val stepTitle = steps.associate { it.id to it.title }
        val stepTask = steps.associate { it.id to it.taskId }
        val actions = repo.allActions()
        val expenses = repo.allExpenses()
        val templates = repo.templates()
        val deptNames = repo.departments().associate { it.id to it.name }

        val sheets = ArrayList<XSheet>()

        // شيت العملاء بنفس أعمدة الشيت الفاضي اللي جوه التطبيق وبنفس ترتيبها،
        // عشان الملف يلف ويرجع للاستيراد من غير أي تعديل. الأعمدة الزيادة بعدهم.
        val companiesByClient = companies.groupBy { it.clientId }
        val clientRows = ArrayList<List<XCell>>()
        for (c in clients) {
            val list = companiesByClient[c.id].orEmpty()
            val rowsOfClient: List<Company?> = if (list.isEmpty()) listOf(null) else list
            for (co in rowsOfClient) {
                clientRows.add(
                    listOf(
                        XText(c.name), XText(co?.name ?: ""), XText(co?.taxNo ?: ""), XText(co?.crn ?: ""),
                        XText(c.phone), XText(c.address), XText(c.mandate), XText(c.type), XText(c.declaration),
                        XText(c.nationalId), XText(c.email), XText(c.notes),
                        XMoney(repo.clientTotal(c.id)), XMoney(repo.clientCollected(c.id))
                    )
                )
            }
        }

        sheets.add(
            XSheet(
                I18n.t("العملاء"),
                listOf(
                    I18n.t("اسم العميل"), I18n.t("اسم الشركة"), I18n.t("رقم التسجيل (الرقم الضريبي)"),
                    I18n.t("رقم التسجيل (السجل التجاري)"), I18n.t("رقم التليفون"), I18n.t("العنوان"),
                    I18n.t("المأمورية"), I18n.t("نوع الممول"), I18n.t("نوع الإقرار"),
                    I18n.t("الرقم القومي"), I18n.t("البريد"), I18n.t("ملاحظات"),
                    I18n.t("إجمالي المصروفات (ج.م)"), I18n.t("إجمالي المحصل (ج.م)")
                ),
                listOf(30, 34, 24, 24, 18, 40, 24, 14, 18, 18, 24, 30, 20, 20),
                clientRows
            )
        )

        sheets.add(
            XSheet(
                I18n.t("الشركات"),
                listOf(I18n.t("رقم"), I18n.t("العميل"), I18n.t("اسم الشركة"), I18n.t("الشكل القانوني"), I18n.t("النشاط"), I18n.t("السجل التجاري"), I18n.t("الرقم الضريبي"), I18n.t("العنوان"), I18n.t("تاريخ التأسيس"), I18n.t("التواصل"), I18n.t("ملاحظات"), I18n.t("إجمالي المصروفات (ج.م)")),
                listOf(6, 24, 28, 20, 24, 16, 16, 30, 14, 20, 28, 20),
                companies.map { co ->
                    listOf(
                        XNum(co.id.toDouble()), XText(clientName[co.clientId] ?: ""), XText(co.name),
                        XText(I18n.td(co.legalForm)), XText(co.activity), XText(co.crn), XText(co.taxNo),
                        XText(co.address), dateCell(co.foundedAt), XText(co.contact), XText(co.notes),
                        XMoney(repo.companyTotal(co.id))
                    )
                }
            )
        )

        sheets.add(
            XSheet(
                I18n.t("المهام"),
                listOf(I18n.t("رقم"), I18n.t("اسم المهمة"), I18n.t("العميل"), I18n.t("الشركة"), I18n.t("النوع"), I18n.t("الجهة"), I18n.t("تاريخ البداية"), I18n.t("الموعد النهائي"), I18n.t("المسؤول"), I18n.t("الحالة"), I18n.t("الأولوية"), I18n.t("الوصف"), I18n.t("ملاحظات"), I18n.t("إجمالي المصروفات (ج.م)"), I18n.t("المحصل (ج.م)")),
                listOf(6, 32, 24, 24, 22, 26, 14, 14, 18, 18, 12, 34, 28, 20, 16),
                tasks.map { t ->
                    listOf(
                        XNum(t.id.toDouble()), XText(t.title), XText(clientName[t.clientId] ?: ""),
                        XText(t.companyId?.let { companyName[it] } ?: ""), XText(t.type), XText(t.entity),
                        dateCell(t.startDate), dateCell(t.dueDate), XText(t.assignee), XText(I18n.td(t.status)),
                        XText(I18n.td(t.priority)), XText(t.description), XText(t.notes),
                        XMoney(repo.taskTotal(t.id)), XMoney(repo.taskCollected(t.id))
                    )
                }
            )
        )

        sheets.add(
            XSheet(
                I18n.t("الخطوات"),
                listOf(I18n.t("رقم"), I18n.t("المهمة"), I18n.t("الترتيب"), I18n.t("عنوان الخطوة"), I18n.t("الوصف"), I18n.t("التاريخ"), I18n.t("الوقت"), I18n.t("الحالة"), I18n.t("المكان"), I18n.t("رابط الخرائط"), I18n.t("الموظف"), I18n.t("تليفون الموظف"), I18n.t("المستندات المطلوبة"), I18n.t("المستندات المقدمة"), I18n.t("ملاحظات"), I18n.t("سبب التخطي"), I18n.t("مصروفات الخطوة (ج.م)")),
                listOf(6, 30, 8, 30, 32, 14, 10, 12, 26, 30, 20, 16, 30, 30, 26, 20, 20),
                steps.map { s ->
                    listOf(
                        XNum(s.id.toDouble()), XText(taskTitle[s.taskId] ?: ""), XNum((s.sortOrder).toDouble()),
                        XText(s.title), XText(s.description), dateCell(s.date), XText(s.time),
                        XText(I18n.td(s.status)), XText(s.placeName), XText(s.mapsUrl), XText(s.employeeName),
                        XText(s.employeePhone), XText(s.requiredDocs), XText(s.submittedDocs),
                        XText(s.notes), XText(s.skipReason), XMoney(repo.stepTotal(s.id))
                    )
                }
            )
        )

        sheets.add(
            XSheet(
                I18n.t("إجراءات الخطوات"),
                listOf(I18n.t("رقم"), I18n.t("المهمة"), I18n.t("الخطوة"), I18n.t("النوع"), I18n.t("العنوان"), I18n.t("التاريخ"), I18n.t("ملاحظات"), I18n.t("منفذ؟")),
                listOf(6, 28, 28, 12, 30, 14, 30, 10),
                actions.map { a ->
                    val stepTaskId = stepTask[a.stepId]
                    listOf(
                        XNum(a.id.toDouble()),
                        XText(stepTaskId?.let { taskTitle[it] } ?: ""),
                        XText(stepTitle[a.stepId] ?: ""),
                        XText(if (a.kind == ACTION_DONE) I18n.t("منفذ") else I18n.t("متبقي")),
                        XText(a.title), dateCell(a.date), XText(a.notes),
                        XText(if (a.done) I18n.t("نعم") else I18n.t("لا"))
                    )
                }
            )
        )

        sheets.add(
            XSheet(
                I18n.t("المصروفات"),
                listOf(I18n.t("رقم"), I18n.t("المهمة"), I18n.t("الخطوة"), I18n.t("اسم المصروف"), I18n.t("التصنيف"), I18n.t("المبلغ (ج.م)"), I18n.t("التاريخ"), I18n.t("طريقة الدفع"), I18n.t("اللي دفع"), I18n.t("مدفوع؟"), I18n.t("ملاحظات")),
                listOf(6, 28, 28, 26, 18, 16, 14, 16, 18, 10, 28),
                expenses.map { e ->
                    listOf(
                        XNum(e.id.toDouble()), XText(taskTitle[e.taskId] ?: ""),
                        XText(e.stepId?.let { stepTitle[it] } ?: ""), XText(e.name), XText(I18n.td(e.category)),
                        XMoney(e.amountPiastres), dateCell(e.date), XText(e.method), XText(e.payer),
                        XText(if (e.paid) I18n.t("نعم") else I18n.t("لا")), XText(e.notes)
                    )
                }
            )
        )

        sheets.add(
            XSheet(
                I18n.t("القوالب"),
                listOf(I18n.t("رقم"), I18n.t("الشعبة/الإدارة"), I18n.t("اسم المأمورية"), I18n.t("نوع التنفيذ"), I18n.t("الجهة"), I18n.t("ملاحظات"), I18n.t("عدد الخطوات")),
                listOf(6, 24, 32, 14, 26, 40, 12),
                templates.map { t ->
                    listOf(
                        XNum(t.id.toDouble()), XText(deptNames[t.departmentId] ?: t.category), XText(t.name), XText(I18n.td(modeLabel(t.mode))),
                        XText(t.entity), XText(t.notes), XNum(repo.templateSteps(t.id).size.toDouble())
                    )
                }
            )
        )

        val out = File(Files.exportDir(ctx), "maamouriyati-report-" + Today.value() + ".xlsx")
        out.outputStream().use { build(sheets, it) }
        return out
    }
}
