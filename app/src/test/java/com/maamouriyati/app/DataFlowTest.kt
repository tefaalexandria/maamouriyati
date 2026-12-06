package com.maamouriyati.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class DataFlowTest {

    private lateinit var ctx: Context
    private lateinit var repo: Repo

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.deleteDatabase("maamouriyati.db")
        repo = Repo(ctx)
    }

    @Test
    fun full_scenario_client_task_step_expense_totals() {
        val clientId = repo.saveClient(Client(name = "أحمد توفيق", phone = "01000000000"))
        assertTrue(clientId > 0)

        val taskId = repo.saveTask(
            Task(
                clientId = clientId,
                title = "فتح ملف ضريبي",
                entity = "مأمورية ضرائب العامرية",
                status = STATUS_ACTIVE,
                dueDate = "2026-12-20"
            )
        )
        assertTrue(taskId > 0)

        val step1 = repo.saveStep(Step(taskId = taskId, title = "التوجه للمأمورية", date = "2026-12-10", time = "09:30"))
        val step2 = repo.saveStep(Step(taskId = taskId, title = "تقديم الورق"))
        assertTrue(step1 > 0 && step2 > 0)

        repo.addAction(step1, ACTION_DONE, "حجز موعد", "2026-12-09", "")
        repo.addAction(step1, ACTION_PENDING, "طباعة المستندات", "2026-12-10", "")

        repo.saveExpense(Expense(taskId = taskId, stepId = step1, name = "تاكسي", category = "انتقالات", amountPiastres = parseMoney("75.50"), paid = true))
        repo.saveExpense(Expense(taskId = taskId, stepId = step2, name = "رسوم", category = "رسوم حكومية", amountPiastres = parseMoney("300"), paid = false))

        assertEquals(parseMoney("375.50"), repo.taskTotal(taskId))
        assertEquals(parseMoney("300"), repo.taskUnpaid(taskId))
        assertEquals(parseMoney("75.50"), repo.stepTotal(step1))

        repo.saveMoney(Money(taskId = taskId, title = "دفعة مقدمة", amountPiastres = parseMoney("500")))
        assertEquals(parseMoney("500"), repo.taskCollected(taskId))

        assertEquals(parseMoney("375.50"), repo.clientTotal(clientId))
        assertEquals(parseMoney("500"), repo.clientCollected(clientId))

        val item = repo.taskItem(taskId)
        assertNotNull(item)
        assertEquals(2, item!!.stepsTotal)
        assertEquals(0, item.stepsDone)
        assertEquals(parseMoney("375.50"), item.totalPiastres)
        assertEquals("أحمد توفيق", item.clientName)

        val stats = repo.stats(Today.value())
        assertEquals(1, stats.totalTasks)
        assertEquals(1, stats.activeTasks)
        assertEquals(2, stats.pendingSteps)
        assertEquals(parseMoney("375.50"), stats.totalExpensesPiastres)
        assertEquals(parseMoney("300"), stats.unpaidExpensesPiastres)

        repo.setStepStatus(step1, STEP_DONE)
        assertEquals(STEP_DONE, repo.step(step1)?.status)
        assertEquals(1, repo.taskItem(taskId)!!.stepsDone)
    }

    @Test
    fun expense_sums_are_exact_with_many_small_amounts() {
        val clientId = repo.saveClient(Client(name = "عميل"))
        val taskId = repo.saveTask(Task(clientId = clientId, title = "تاسك"))
        repeat(10) {
            repo.saveExpense(Expense(taskId = taskId, name = "بند", amountPiastres = parseMoney("0.10")))
        }
        assertEquals(100L, repo.taskTotal(taskId))
    }

    @Test
    fun template_snapshot_is_independent_of_later_template_edits() {
        val tpl = repo.templates().first { it.name == "فتح ملف ضريبي" }
        val templateStepsBefore = repo.templateSteps(tpl.id)
        assertTrue("القالب لازم يكون فيه خطوات", templateStepsBefore.size >= 3)

        val clientId = repo.saveClient(Client(name = "شركة النور"))
        val taskId = repo.createTaskFromTemplate(tpl.id, clientId, "فتح ملف ضريبي للنور", "")

        val taskSteps = repo.steps(taskId)
        assertEquals(templateStepsBefore.size, taskSteps.size)
        assertEquals(templateStepsBefore.first().title, taskSteps.first().title)

        repo.addTemplateStep(tpl.id, "خطوة جديدة في القالب", "مستند جديد")
        assertEquals(templateStepsBefore.size + 1, repo.templateSteps(tpl.id).size)
        assertEquals(templateStepsBefore.size, repo.steps(taskId).size)
        assertEquals(templateStepsBefore.first().title, repo.steps(taskId).first().title)
    }

    @Test
    fun task_can_be_saved_as_template_with_its_current_steps() {
        val clientId = repo.saveClient(Client(name = "عميل"))
        val taskId = repo.saveTask(Task(clientId = clientId, title = "مأمورية مخصصة", entity = "جهة"))
        repo.saveStep(Step(taskId = taskId, title = "خطوة أولى", requiredDocs = "بطاقة"))
        repo.saveStep(Step(taskId = taskId, title = "خطوة تانية"))

        val tplId = repo.saveTaskAsTemplate(taskId, "قالبي الخاص", "قوالب مخصصة")
        assertTrue(tplId > 0)
        val steps = repo.templateSteps(tplId)
        assertEquals(2, steps.size)
        assertEquals("خطوة أولى", steps.first().title)
        assertEquals("بطاقة", steps.first().docs)
    }

    @Test
    fun backup_round_trip_restores_exact_values() {
        val clientId = repo.saveClient(Client(name = "أحمد", phone = "012"))
        val taskId = repo.saveTask(Task(clientId = clientId, title = "تاسك"))
        val stepId = repo.saveStep(Step(taskId = taskId, title = "خطوة"))
        repo.saveExpense(Expense(taskId = taskId, stepId = stepId, name = "مصروف", amountPiastres = parseMoney("19.99")))
        repo.addAction(stepId, ACTION_DONE, "إجراء", "", "")

        val json = repo.exportJson()
        assertTrue(json.contains("maamouriyati"))

        repo.saveClient(Client(name = "عميل مؤقت"))
        assertEquals(2, repo.clients().size)

        assertTrue(repo.importJson(json))
        assertEquals(1, repo.clients().size)
        assertEquals("أحمد", repo.clients().first().name)
        assertEquals(parseMoney("19.99"), repo.taskTotal(taskId))
        assertEquals(1, repo.actions(stepId, ACTION_DONE).size)
        assertEquals(1, repo.steps(taskId).size)
    }

    @Test
    fun import_rejects_foreign_json() {
        assertFalse(repo.importJson("{\"hello\":1}"))
        assertFalse(repo.importJson("not json at all"))
    }

    @Test
    fun soft_deleted_client_disappears_but_keeps_tasks() {
        val clientId = repo.saveClient(Client(name = "مؤقت"))
        val taskId = repo.saveTask(Task(clientId = clientId, title = "تاسك"))
        repo.softDeleteClient(clientId)
        assertEquals(0, repo.clients().size)
        assertNotNull(repo.task(taskId))
    }

    @Test
    fun deleting_task_cascades_to_steps_expenses_and_actions() {
        val clientId = repo.saveClient(Client(name = "عميل"))
        val taskId = repo.saveTask(Task(clientId = clientId, title = "تاسك"))
        val stepId = repo.saveStep(Step(taskId = taskId, title = "خطوة"))
        repo.saveExpense(Expense(taskId = taskId, stepId = stepId, name = "مصروف", amountPiastres = 100))
        repo.addAction(stepId, ACTION_DONE, "إجراء", "", "")

        repo.deleteTask(taskId)
        assertEquals(0, repo.steps(taskId).size)
        assertEquals(0L, repo.taskTotal(taskId))
        assertEquals(0, repo.actions(stepId, ACTION_DONE).size)
    }
}
