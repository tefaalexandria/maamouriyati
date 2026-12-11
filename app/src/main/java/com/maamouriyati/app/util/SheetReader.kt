package com.maamouriyati.app.util

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

/**
 * قراءة شيتات Excel (.xlsx) وملفات CSV من غير أي مكتبة خارجية.
 * بيرجّع صفوف الشيت الأول كنصوص، وكل صف List<String> بنفس ترتيب الأعمدة.
 * الأرقام بتتحوّل لنص من غير كسور زايدة، والنصوص العربية بتتقرأ UTF-8
 * (ولو الملف مش UTF-8 بيجرّب windows-1256 اللي Excel بيحفظ بيه عربي كتير).
 */
object SheetReader {

    data class Result(val rows: List<List<String>>, val sheetName: String, val format: String)

    private const val MAX_ROWS = 50000

    fun read(bytes: ByteArray): Result {
        if (bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) return readXlsx(bytes)
        return readCsv(decodeText(bytes))
    }

    // ---------- CSV ----------

    private fun decodeText(bytes: ByteArray): String {
        var start = 0
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) start = 3
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes, start, bytes.size - start)).toString()
        } catch (e: Exception) {
            try {
                String(bytes, charset("windows-1256"))
            } catch (e2: Exception) {
                String(bytes, Charsets.UTF_8)
            }
        }
    }

    private fun readCsv(text: String): Result {
        val clean = text.removePrefix("\uFEFF")
        val firstLine = clean.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val delim = listOf(',', ';', '\t')
            .maxByOrNull { c -> firstLine.count { it == c } } ?: ','
        val rows = parseCsv(clean, delim).take(MAX_ROWS)
        return Result(rows, "", "csv")
    }

    private fun parseCsv(text: String, delim: Char): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val sb = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else quoted = false
                } else sb.append(c)
            } else {
                when (c) {
                    '"' -> quoted = true
                    delim -> {
                        row.add(sb.toString().trim())
                        sb.setLength(0)
                    }
                    '\r' -> {}
                    '\n' -> {
                        row.add(sb.toString().trim())
                        sb.setLength(0)
                        rows.add(row)
                        row = ArrayList()
                    }
                    else -> sb.append(c)
                }
            }
            i++
        }
        if (sb.isNotEmpty() || row.isNotEmpty()) {
            row.add(sb.toString().trim())
            rows.add(row)
        }
        return rows
    }

    // ---------- XLSX ----------

    private fun readXlsx(bytes: ByteArray): Result {
        val parts = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                if (!e.isDirectory) {
                    val name = (e.name ?: "").replace('\\', '/')
                    if (name.endsWith(".xml") || name.endsWith(".rels")) parts[name] = zis.readBytes()
                }
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        val shared = parts["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val first = firstSheet(parts)
        val sheetBytes = first?.second?.let { parts[it] }
            ?: parts.entries.firstOrNull { it.key.startsWith("xl/worksheets/sheet") }?.value
        if (sheetBytes == null) return Result(emptyList(), "", "xlsx")
        return Result(parseSheet(sheetBytes, shared).take(MAX_ROWS), first?.first.orEmpty(), "xlsx")
    }

    /** اسم الشيت الأول ومسار ملفه من workbook.xml وعلاقاته. */
    private fun firstSheet(parts: Map<String, ByteArray>): Pair<String, String>? {
        val wb = parts["xl/workbook.xml"] ?: return null
        var name = ""
        var rid = ""
        sax(wb, object : DefaultHandler() {
            override fun startElement(uri: String?, localName: String?, qName: String?, attrs: Attributes?) {
                if (name.isNotEmpty()) return
                if (tag(localName, qName) != "sheet") return
                name = attr(attrs, "name")
                rid = attr(attrs, "r:id", "id")
            }
        })
        if (name.isEmpty()) return null
        var target = ""
        parts["xl/_rels/workbook.xml.rels"]?.let { rels ->
            sax(rels, object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String?, attrs: Attributes?) {
                    if (target.isNotEmpty()) return
                    if (tag(localName, qName) != "Relationship") return
                    val id = attr(attrs, "Id")
                    if (rid.isNotEmpty() && id != rid) return
                    target = attr(attrs, "Target")
                }
            })
        }
        if (target.isEmpty()) return name to "xl/worksheets/sheet1.xml"
        val path = when {
            target.startsWith("/") -> target.removePrefix("/")
            target.startsWith("xl/") -> target
            else -> "xl/" + target
        }
        return name to path
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var inSi = false
        var inT = false
        sax(bytes, object : DefaultHandler() {
            override fun startElement(uri: String?, localName: String?, qName: String?, attrs: Attributes?) {
                when (tag(localName, qName)) {
                    "si" -> {
                        inSi = true
                        sb.setLength(0)
                    }
                    "t" -> if (inSi) inT = true
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inSi && inT) sb.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                when (tag(localName, qName)) {
                    "t" -> inT = false
                    "si" -> {
                        out.add(sb.toString())
                        inSi = false
                    }
                }
            }
        })
        return out
    }

    private fun parseSheet(bytes: ByteArray, shared: List<String>): List<List<String>> {
        val rows = ArrayList<MutableList<String>>()
        var current: MutableList<String>? = null
        var colIndex = 0
        var type = ""
        var inValue = false
        var inInline = false
        val sb = StringBuilder()

        sax(bytes, object : DefaultHandler() {
            override fun startElement(uri: String?, localName: String?, qName: String?, attrs: Attributes?) {
                when (tag(localName, qName)) {
                    "row" -> {
                        current = ArrayList()
                        colIndex = 0
                    }
                    "c" -> {
                        val letters = attr(attrs, "r").takeWhile { it.isLetter() }
                        if (letters.isNotEmpty()) colIndex = columnIndex(letters)
                        type = attr(attrs, "t")
                        sb.setLength(0)
                        inValue = false
                        inInline = false
                    }
                    "v" -> {
                        inValue = true
                        sb.setLength(0)
                    }
                    "is" -> inInline = true
                    "t" -> if (inInline) {
                        inValue = true
                        sb.setLength(0)
                    }
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inValue) sb.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                when (tag(localName, qName)) {
                    "v", "t" -> inValue = false
                    "c" -> {
                        val value = when (type) {
                            "s" -> shared.getOrNull(sb.toString().trim().toIntOrNull() ?: -1).orEmpty()
                            "inlineStr", "str" -> sb.toString()
                            "b" -> if (sb.toString().trim() == "1") "1" else "0"
                            else -> numberText(sb.toString())
                        }
                        val row = current
                        if (row != null) {
                            while (row.size < colIndex) row.add("")
                            if (row.size == colIndex) row.add(value.trim())
                            else row[colIndex] = value.trim()
                        }
                        sb.setLength(0)
                        inInline = false
                    }
                    "row" -> {
                        current?.let { rows.add(it) }
                        current = null
                    }
                }
            }
        })
        return rows
    }

    /** الأرقام بتتخزن في xlsx كنص عادي؛ بنشيل الكسر الزايد والترميز العلمي. */
    private fun numberText(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        if (!t.any { it.isDigit() }) return t
        return try {
            BigDecimal(t).stripTrailingZeros().toPlainString()
        } catch (e: Exception) {
            t
        }
    }

    private fun columnIndex(letters: String): Int {
        var n = 0
        for (ch in letters.uppercase()) n = n * 26 + (ch - 'A' + 1)
        return (n - 1).coerceAtLeast(0)
    }

    /** اسم العنصر: بعض المحللات بترجّع localName فاضي في وضع غير الـnamespace. */
    private fun tag(localName: String?, qName: String?): String =
        localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty()

    /** قيمة خاصية بالاسم، سواء المحلل بيرجّع البادئة أو لأ. */
    private fun attr(attrs: Attributes?, vararg names: String): String {
        if (attrs == null) return ""
        for (i in 0 until attrs.length) {
            val n = attrs.getQName(i).ifEmpty { attrs.getLocalName(i) }.orEmpty()
            for (want in names) {
                if (n.equals(want, ignoreCase = true) || n.endsWith(":" + want, ignoreCase = true)) {
                    return attrs.getValue(i).orEmpty()
                }
            }
        }
        return ""
    }

    private fun sax(bytes: ByteArray, handler: DefaultHandler) {
        val factory = SAXParserFactory.newInstance()
        factory.isNamespaceAware = false
        try {
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        } catch (e: Exception) {
            // بعض المحللات مبتدعمش الخاصية دي — بنكمل عادي
        }
        try {
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        } catch (e: Exception) {
        }
        factory.newSAXParser().parse(ByteArrayInputStream(bytes), handler)
    }
}
