package com.maamouriyati.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** محرر القوالب: إنشاء من الصفر، خطوات، ترتيب، تعديل، حذف — والـsnapshot محفوظ. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class TemplateEditorTest {

    private lateinit var ctx: Context
    private lateinit var repo: Repo

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.deleteDatabase("maamouriyati.db")
        repo = Repo(ctx)
    }

    @Test
    fun createTemplateFromScratch_withDepartmentAndSteps() {
        val deptId = repo.ensureDepartment("شعبة جديدة للاختبار")
        val id = repo.saveTemplate(
            Template(category = "شعبة جديدة للاختبار", name = "مأمورية من الصفر", entity = "جهة", mode = MODE_ONLINE, departmentId = deptId)
        )
        repo.addTemplateStep(id, "أول خطوة", "بطاقة")
        repo.addTemplateStep(id, "تاني خطوة", "")

        val t = repo.template(id)!!
        assertEquals("مأمورية من الصفر", t.name)
        assertEquals(MODE_ONLINE, t.mode)
        assertEquals(deptId, t.departmentId)
        assertEquals(2, repo.templateSteps(id).size)
        assertTrue(repo.departments().any { it.id == deptId })

        // بتظهر تحت شعبتها
        val grouped = repo.templatesByDepartment()
        assertTrue(grouped.any { it.first.id == deptId && it.second.any { tpl -> tpl.id == id } })
    }

    @Test
    fun reorderSteps_movesUpAndDown_andKeepsSequence() {
        val id = repo.saveTemplate(Template(name = "قالب ترتيب"))
        listOf("أ", "ب", "ج").forEach { repo.addTemplateStep(id, it, "") }
        val steps = repo.templateSteps(id)
        assertEquals(listOf("أ", "ب", "ج"), steps.map { it.title })

        repo.moveTemplateStep(steps[2].id, true) // ج لفوق
        assertEquals(listOf("أ", "ج", "ب"), repo.templateSteps(id).map { it.title })

        val now = repo.templateSteps(id)
        repo.moveTemplateStep(now[0].id, false) // أ لتحت
        assertEquals(listOf("ج", "أ", "ب"), repo.templateSteps(id).map { it.title })

        // الحدود: أول خطوة مش بتطلع فوق، وآخر خطوة مش بتنزل تحت
        val s = repo.templateSteps(id)
        repo.moveTemplateStep(s[0].id, true)
        assertEquals(listOf("ج", "أ", "ب"), repo.templateSteps(id).map { it.title })
        repo.moveTemplateStep(s[2].id, false)
        assertEquals(listOf("ج", "أ", "ب"), repo.templateSteps(id).map { it.title })

        // الترتيب متسلسل من غير تكرار
        val orders = repo.templateSteps(id).map { it.sortOrder }
        assertEquals(listOf(0, 1, 2), orders)
    }

    @Test
    fun editStepAndTemplate_doNotTouchExistingTasks() {
        val clientId = repo.saveClient(Client(name = "عميل"))
        val tplId = repo.saveTemplate(Template(name = "قالب أصلي"))
        repo.addTemplateStep(tplId, "خطوة ١", "")
        repo.addTemplateStep(tplId, "خطوة ٢", "")
        val taskId = repo.createTaskFromTemplate(tplId, clientId, "تاسك من القالب", "2026-12-30")
        assertEquals(listOf("خطوة ١", "خطوة ٢"), repo.steps(taskId).map { it.title })

        // تعديل القالب بعد كده: اسم + خطوة + ترتيب + إضافة
        val tpl = repo.template(tplId)!!
        repo.saveTemplate(tpl.copy(name = "قالب بعد التعديل"))
        val st = repo.templateSteps(tplId)
        repo.updateTemplateStep(st[0].id, "خطوة معدّلة", "مستند")
        repo.moveTemplateStep(st[1].id, true)
        repo.addTemplateStep(tplId, "خطوة ٣", "")

        assertEquals(listOf("خطوة ٢", "خطوة معدّلة", "خطوة ٣"), repo.templateSteps(tplId).map { it.title })
        // التاسك القديم زي ما هو بالحرف
        assertEquals(listOf("خطوة ١", "خطوة ٢"), repo.steps(taskId).map { it.title })
        assertEquals("تاسك من القالب", repo.task(taskId)!!.title)
    }

    @Test
    fun deleteTemplateWithConfirmPath_removesItFromLibraryOnly() {
        val clientId = repo.saveClient(Client(name = "عميل"))
        val tplId = repo.saveTemplate(Template(name = "قالب هيتمسح"))
        repo.addTemplateStep(tplId, "خطوة", "")
        val taskId = repo.createTaskFromTemplate(tplId, clientId, "تاسك", "")

        repo.deleteTemplate(tplId)

        assertNull(repo.template(tplId))
        assertFalse(repo.templates().any { it.id == tplId })
        assertEquals("التاسك بيفضل", 1, repo.steps(taskId).size)
    }
}
