package com.maamouriyati.app

import com.maamouriyati.app.data.I18n
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * حارس الترجمة: مفيش نص عربي في الواجهة من غير مقابل إنجليزي،
 * وكل نص إنجليزي خالي من العربي.
 */
class I18nTest {

    private val files = listOf(
        "ui/App.kt", "ui/Common.kt", "ui/Dialogs.kt", "ui/Links.kt",
        "ui/Screens1.kt", "ui/Screens2.kt", "ui/Screens3.kt", "ui/About.kt", "ui/ImportClients.kt", "ui/TTax.kt", "data/Updater.kt",
        "notify/Reminders.kt", "util/Xlsx.kt", "MainActivity.kt"
    )

    /** نصوص مقصودة مش بتترجم: قيم مخزّنة أو علامات داخلية. */
    private val intentional = setOf("من غير شعبة", "بدون شركة", "عميل", "مهمة", "مصروف", "قوالب مخصصة", "ع")

    private val arabic = Regex("[\\u0600-\\u06FF]")
    private val literal = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")

    @After
    fun reset() {
        I18n.en = false
    }

    private fun sourceDir(): File {
        val a = File("src/main/java/com/maamouriyati/app")
        return if (a.exists()) a else File("app/src/main/java/com/maamouriyati/app")
    }

    private fun variants(text: String): List<String> {
        val digits = Regex("\\$\\{[^}]*\\}").replace(text, "1")
        val words = Regex("\\$\\{[^}]*\\}").replace(text, "نص")
        return listOf(text, digits, words)
    }

    private fun translatable(text: String): Boolean {
        if (I18n.EN.containsKey(text)) return true
        return variants(text).any { v -> I18n.PATTERNS.any { (re, _) -> re.matches(v) } }
    }

    @Test
    fun everyArabicStringInTheUiHasAnEnglishVersion() {
        val missing = mutableListOf<String>()
        val dir = sourceDir()
        assertTrue("source dir not found", dir.exists())
        files.forEach { rel ->
            val f = File(dir, rel)
            assertTrue("missing file $rel", f.exists())
            f.readLines().forEachIndexed { idx, line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                literal.findAll(line).forEach { m ->
                    val text = m.groupValues[1]
                    if (!arabic.containsMatchIn(text)) return@forEach
                    if (text in intentional) return@forEach
                    val before = line.substring(0, m.range.first)
                    val wrapped = before.endsWith("I18n.t(") || before.endsWith("I18n.td(")
                    if (!wrapped) missing.add("$rel:${idx + 1} غير ملفوف: $text")
                    else if (!translatable(text)) missing.add("$rel:${idx + 1} بدون ترجمة: $text")
                }
            }
        }
        assertTrue("نصوص عربية من غير إنجليزي:\n" + missing.joinToString("\n"), missing.isEmpty())
    }

    @Test
    fun englishValuesAreClean() {
        val bad = I18n.EN.filterKeys { it.isBlank() }.keys.toList() +
            I18n.EN.filterValues { it.isBlank() || arabic.containsMatchIn(it) }.keys.toList()
        assertTrue("قيم إنجليزية فيها عربي أو فاضية: $bad", bad.isEmpty())
    }

    @Test
    fun translatesUiText() {
        I18n.en = true
        assertEquals("Save", I18n.t("حفظ"))
        assertEquals("Settings", I18n.t("الإعدادات"))
        assertEquals("Clients (12)", I18n.t("العملاء (12)"))
        assertEquals("Steps 3/5", I18n.t("خطوات 3/5"))
        assertEquals("Task: نقل ملكية سيارة", I18n.t("المهمة: نقل ملكية سيارة"))
        assertEquals("Unknown text", I18n.t("Unknown text"))
    }

    @Test
    fun translatesStoredValuesButKeepsThemStored() {
        I18n.en = true
        assertEquals("In progress", I18n.td("قيد التنفيذ"))
        assertEquals("Very important", I18n.td("مهم جدًا"))
        assertEquals("Government fees", I18n.td("رسوم حكومية"))
        assertEquals("Cash", I18n.td("نقدي"))
        assertEquals("نقل ملكية سيارة", I18n.td("نقل ملكية سيارة"))
    }

    @Test
    fun arabicStaysArabicWhenEnglishIsOff() {
        I18n.en = false
        assertEquals("حفظ", I18n.t("حفظ"))
        assertEquals("قيد التنفيذ", I18n.td("قيد التنفيذ"))
    }

    @Test
    fun moneyUsesTheUiLanguage() {
        I18n.en = true
        assertEquals("1,234.50 EGP", com.maamouriyati.app.data.money(123450L))
        I18n.en = false
        assertEquals("1,234.50 ج.م", com.maamouriyati.app.data.money(123450L))
    }

    @Test
    fun datesFollowTheUiLanguage() {
        I18n.en = true
        assertEquals("30 Nov 2026", com.maamouriyati.app.data.Today.pretty("2026-11-30"))
        I18n.en = false
        val ar = com.maamouriyati.app.data.Today.pretty("2026-11-30")
        assertTrue("expected Arabic month, got $ar", ar.contains("نوفمبر"))
    }
}
