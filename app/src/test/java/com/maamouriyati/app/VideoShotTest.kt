package com.maamouriyati.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.Client
import com.maamouriyati.app.data.Company
import com.maamouriyati.app.data.Expense
import com.maamouriyati.app.data.I18n
import com.maamouriyati.app.data.Money
import com.maamouriyati.app.data.PRIO_IMPORTANT
import com.maamouriyati.app.data.PRIO_NORMAL
import com.maamouriyati.app.data.PRIO_URGENT
import com.maamouriyati.app.data.Repo
import com.maamouriyati.app.data.STATUS_ACTIVE
import com.maamouriyati.app.data.STATUS_DONE
import com.maamouriyati.app.data.STATUS_NEW
import com.maamouriyati.app.data.STATUS_WAITING
import com.maamouriyati.app.data.STEP_DONE
import com.maamouriyati.app.data.STEP_PENDING
import com.maamouriyati.app.data.Secure
import com.maamouriyati.app.data.Step
import com.maamouriyati.app.data.Task
import com.maamouriyati.app.ui.AboutScreen
import com.maamouriyati.app.ui.AppViewModel
import com.maamouriyati.app.ui.BottomNav
import com.maamouriyati.app.ui.ClientDetailScreen
import com.maamouriyati.app.ui.ClientsScreen
import com.maamouriyati.app.ui.ExpensesScreen
import com.maamouriyati.app.ui.HomeScreen
import com.maamouriyati.app.ui.MaamTheme
import com.maamouriyati.app.ui.SettingsScreen
import com.maamouriyati.app.ui.TTaskScreen
import com.maamouriyati.app.ui.TaskDetailScreen
import com.maamouriyati.app.ui.TasksScreen
import com.maamouriyati.app.ui.TemplatesScreen
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** لقطات شاشة نظيفة للتطبيق ببيانات تجريبية — للفيديو التوضيحي. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VideoShotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var clientId = 0L
    private var taskId = 0L
    private val dir = System.getenv("SHOT_DIR") ?: "/downloads"

    @Before
    fun seed() {
        I18n.en = false
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        app.deleteDatabase("maamouriyati.db")
        Secure.useSoftwareKeyForTests()
        val repo = Repo(app)

        clientId = repo.saveClient(
            Client(
                name = "شركة النور للمقاولات والتوريدات",
                phone = "01000000001",
                address = "١٢ شارع الجيش - المنشية - الإسكندرية",
                email = "info@alnoor.example",
                type = "شركة",
                mandate = "مأمورية ضرائب شرق الإسكندرية",
                declaration = "شهري",
                taxNo = "123-456-789",
                activity = "مقاولات وتوريدات عمومية",
                taxStatus = "نشط",
                taxFileNo = "55-1234-678",
                sector = "مقاولات",
                governorate = "الإسكندرية"
            )
        )
        val c2 = repo.saveClient(
            Client(
                name = "مؤسسة الأمل التجارية",
                phone = "01000000002",
                type = "منشأة",
                mandate = "مأمورية ضرائب المنتزه",
                declaration = "شهري مبسط",
                taxNo = "234-567-891",
                activity = "تجارة تجزئة",
                taxStatus = "نشط",
                governorate = "الإسكندرية"
            )
        )
        val c3 = repo.saveClient(
            Client(
                name = "مكتب دلتا للمحاسبة",
                phone = "01000000003",
                type = "أخرى",
                mandate = "مأمورية ضرائب العجمي",
                activity = "خدمات محاسبية",
                governorate = "الإسكندرية"
            )
        )

        repo.saveCompany(
            Company(
                clientId = clientId,
                name = "شركة النور للمقاولات والتوريدات",
                legalForm = "ذات مسؤولية محدودة",
                activity = "مقاولات",
                crn = "12345",
                taxNo = "123-456-789",
                address = "١٢ شارع الجيش - المنشية - الإسكندرية",
                foundedAt = "2019-04-01",
                contact = "م. حسن عبد الله"
            )
        )

        taskId = repo.saveTask(
            Task(
                clientId = clientId,
                title = "فتح ملف ضريبي",
                type = "ضرائب",
                entity = "مصلحة الضرائب المصرية",
                startDate = "2026-12-10",
                dueDate = "2026-12-24",
                assignee = "أ. محمد سعيد",
                status = STATUS_ACTIVE,
                priority = PRIO_IMPORTANT,
                description = "فتح ملف ضريبي جديد للشركة بعد استخراج السجل التجاري."
            )
        )
        val t2 = repo.saveTask(
            Task(
                clientId = c2,
                title = "تجديد السجل التجاري",
                type = "سجل تجاري",
                entity = "مكتب السجل التجاري",
                startDate = "2026-12-12",
                dueDate = "2026-12-28",
                status = STATUS_NEW,
                priority = PRIO_NORMAL
            )
        )
        val t3 = repo.saveTask(
            Task(
                clientId = clientId,
                title = "تقديم إقرار ضريبة القيمة المضافة",
                type = "ضرائب",
                entity = "مأمورية الضرائب",
                startDate = "2026-12-01",
                dueDate = "2026-12-20",
                status = STATUS_WAITING,
                priority = PRIO_URGENT
            )
        )
        repo.saveTask(
            Task(
                clientId = c3,
                title = "قفل ملف ضريبي",
                type = "ضرائب",
                entity = "مصلحة الضرائب المصرية",
                startDate = "2026-11-15",
                dueDate = "2026-12-05",
                status = STATUS_DONE,
                priority = PRIO_NORMAL
            )
        )

        repo.saveStep(
            Step(
                taskId = taskId,
                title = "تجهيز المستندات",
                status = STEP_DONE,
                date = "2026-12-10",
                requiredDocs = "عقد إيجار + بطاقة الرقم القومي",
                submittedDocs = "تم التسليم"
            )
        )
        repo.saveStep(
            Step(
                taskId = taskId,
                title = "التوجه للمأمورية وتقديم الطلب",
                status = STEP_DONE,
                date = "2026-12-12",
                placeName = "مأمورية شرق الإسكندرية",
                employeeName = "أ. محمد سعيد",
                employeePhone = "01000000009"
            )
        )
        repo.saveStep(
            Step(
                taskId = taskId,
                title = "متابعة الطلب لحد إصدار البطاقة الضريبية",
                status = STEP_PENDING,
                date = "2026-12-18"
            )
        )
        repo.saveStep(
            Step(
                taskId = taskId,
                title = "استلام البطاقة الضريبية",
                status = STEP_PENDING,
                date = "2026-12-24"
            )
        )

        repo.saveExpense(
            Expense(
                taskId = taskId,
                name = "تصوير وطباعة المستندات",
                category = "تصوير وطباعة",
                amountPiastres = 15000,
                date = "2026-12-10",
                method = "نقدي",
                payer = "المكتب"
            )
        )
        repo.saveExpense(
            Expense(
                taskId = taskId,
                name = "رسوم فتح الملف",
                category = "رسوم حكومية",
                amountPiastres = 120000,
                date = "2026-12-12",
                method = "محفظة إلكترونية",
                payer = "العميل"
            )
        )
        repo.saveExpense(
            Expense(
                taskId = taskId,
                name = "انتقالات المأمورية",
                category = "انتقالات",
                amountPiastres = 25000,
                date = "2026-12-12",
                method = "نقدي",
                payer = "المكتب"
            )
        )
        repo.saveExpense(
            Expense(
                taskId = t2,
                name = "رسوم تجديد السجل",
                category = "رسوم حكومية",
                amountPiastres = 65000,
                date = "2026-12-13",
                method = "تحويل بنكي",
                payer = "العميل"
            )
        )
        repo.saveExpense(
            Expense(
                taskId = t3,
                name = "أتعاب مندوب",
                category = "أتعاب مندوب",
                amountPiastres = 30000,
                date = "2026-12-14",
                method = "نقدي",
                payer = "المكتب",
                paid = false
            )
        )

        repo.saveMoney(
            Money(taskId = taskId, title = "دفعة مقدمة", amountPiastres = 200000, date = "2026-12-11")
        )
    }

    private fun shot(name: String, content: @Composable (AppViewModel) -> Unit) {
        compose.setContent {
            val vm: AppViewModel = viewModel()
            MaamTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        content(vm)
                    }
                }
            }
        }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val w = if (view.width > 0) view.width else 1644
        val h = if (view.height > 0) view.height else 3564
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val out = File(dir, name + ".png")
        out.parentFile?.mkdirs()
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("saved " + out.absolutePath + " " + bmp.width + "x" + bmp.height)
    }

    @Test
    fun s01home() = shot("01-home") { vm -> HomeScreen(vm) { BottomNav(vm, 0) } }

    @Test
    fun s02tasks() = shot("02-tasks") { vm -> TasksScreen(vm) { BottomNav(vm, 1) } }

    @Test
    fun s03taskDetail() = shot("03-task-detail") { vm -> TaskDetailScreen(vm, taskId) }

    @Test
    fun s04clients() = shot("04-clients") { vm -> ClientsScreen(vm) { BottomNav(vm, 2) } }

    @Test
    fun s05clientCard() = shot("05-client-card") { vm -> ClientDetailScreen(vm, clientId) }

    @Test
    fun s06expenses() = shot("06-expenses") { vm -> ExpensesScreen(vm) }

    @Test
    fun s07templates() = shot("07-templates") { vm -> TemplatesScreen(vm) { BottomNav(vm, 3) } }

    @Test
    fun s08inquiry() = shot("08-inquiry") { vm -> TTaxScreen(vm) { BottomNav(vm, 5) } }

    @Test
    fun s09settings() = shot("09-settings") { vm -> SettingsScreen(vm) { BottomNav(vm, 4) } }

    @Test
    fun s10about() = shot("10-about") { vm -> AboutScreen(vm) }
}
package com.maamouriyati.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.Client
import com.maamouriyati.app.data.Company
import com.maamouriyati.app.data.Expense
import com.maamouriyati.app.data.I18n
import com.maamouriyati.app.data.Money
import com.maamouriyati.app.data.PRIO_IMPORTANT
import com.maamouriyati.app.data.PRIO_NORMAL
import com.maamouriyati.app.data.PRIO_URGENT
import com.maamouriyati.app.data.Repo
import com.maamouriyati.app.data.STATUS_ACTIVE
import com.maamouriyati.app.data.STATUS_DONE
import com.maamouriyati.app.data.STATUS_NEW
import com.maamouriyati.app.data.STATUS_WAITING
import com.maamouriyati.app.data.STEP_DONE
import com.maamouriyati.app.data.STEP_PENDING
import com.maamouriyati.app.data.Secure
import com.maamouriyati.app.data.Step
import com.maamouriyati.app.data.Task
import com.maamouriyati.app.ui.AboutScreen
import com.maamouriyati.app.ui.AppViewModel
import com.maamouriyati.app.ui.BottomNav
import com.maamouriyati.app.ui.ClientDetailScreen
import com.maamouriyati.app.ui.ClientsScreen
import com.maamouriyati.app.ui.ExpensesScreen
import com.maamouriyati.app.ui.HomeScreen
import com.maamouriyati.app.ui.MaamTheme
import com.maamouriyati.app.ui.SettingsScreen
import com.maamouriyati.app.ui.TTaskScreen
import com.maamouriyati.app.ui.TaskDetailScreen
import com.maamouriyati.app.ui.TasksScreen
import com.maamouriyati.app.ui.TemplatesScreen
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** لقطات شاشة نظيفة للتطبيق ببيانات تجريبية — للفيديو التوضيحي. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VideoShotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var clientId = 0L
    private var taskId = 0L
    private val dir = System.getenv("SHOT_DIR") ?: "/downloads"

    @Before
    fun seed() {
        I18n.en = false
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        app.deleteDatabase("maamouriyati.db")
        Secure.useSoftwareKeyForTests()
        val repo = Repo(app)

        clientId = repo.saveClient(
            Client(
                name = "شركة النور للمقاولات والتوريدات",
                phone = "01000000001",
                address = "١٢ شارع الجيش - المنشية - الإسكندرية",
                email = "info@alnoor.example",
                type = "شركة",
                mandate = "مأمورية ضرائب شرق الإسكندرية",
                declaration = "شهري",
                taxNo = "123-456-789",
                activity = "مقاولات وتوريدات عمومية",
                taxStatus = "نشط",
                taxFileNo = "55-1234-678",
                sector = "مقاولات",
                governorate = "الإسكندرية"
            )
        )
        val c2 = repo.saveClient(
            Client(
                name = "مؤسسة الأمل التجارية",
                phone = "01000000002",
                type = "منشأة",
                mandate = "مأمورية ضرائب المنتزه",
                declaration = "شهري مبسط",
                taxNo = "234-567-891",
                activity = "تجارة تجزئة",
                taxStatus = "نشط",
                governorate = "الإسكندرية"
            )
        )
        val c3 = repo.saveClient(
            Client(
                name = "مكتب دلتا للمحاسبة",
                phone = "01000000003",
                type = "أخرى",
                mandate = "مأمورية ضرائب العجمي",
                activity = "خدمات محاسبية",
                governorate = "الإسكندرية"
            )
        )

        repo.saveCompany(
            Company(
                clientId = clientId,
                name = "شركة النور للمقاولات والتوريدات",
                legalForm = "ذات مسؤولية محدودة",
                activity = "مقاولات",
                crn = "12345",
                taxNo = "123-456-789",
                address = "١٢ شارع الجيش - المنشية - الإسكندرية",
                foundedAt = "2019-04-01",
                contact = "م. حسن عبد الله"
            )
        )

        taskId = repo.saveTask(
            Task(
                clientId = clientId,
                title = "فتح ملف ضريبي",
                type = "ضرائب",
                entity = "مصلحة الضرائب المصرية",
                startDate = "2026-12-10",
                dueDate = "2026-12-24",
                assignee = "أ. محمد سعيد",
                status = STATUS_ACTIVE,
                priority = PRIO_IMPORTANT,
                description = "فتح ملف ضريبي جديد للشركة بعد استخراج السجل التجاري."
            )
        )
        val t2 = repo.saveTask(
            Task(
                clientId = c2,
                title = "تجديد السجل التجاري",
                type = "سجل تجاري",
                entity = "مكتب السجل التجاري",
                startDate = "2026-12-12",
                dueDate = "2026-12-28",
                status = STATUS_NEW,
                priority = PRIO_NORMAL
            )
        )
        val t3 = repo.saveTask(
            Task(
                clientId = clientId,
                title = "تقديم إقرار ضريبة القيمة المضافة",
                type = "ضرائب",
                entity = "مأمورية الضرائب",
                startDate = "2026-12-01",
                dueDate = "2026-12-20",
                status = STATUS_WAITING,
                priority = PRIO_URGENT
            )
        )
        repo.saveTask(
            Task(
                clientId = c3,
                title = "قفل ملف ضريبي",
                type = "ضرائب",
                entity = "مصلحة الضرائب المصرية",
                startDate = "2026-11-15",
                dueDate = "2026-12-05",
                status = STATUS_DONE,
                priority = PRIO_NORMAL
            )
        )

        repo.saveStep(
            Step(
                taskId = taskId,
                title = "تجهيز المستندات",
                status = STEP_DONE,
                date = "2026-12-10",
                requiredDocs = "عقد إيجار + بطاقة الرقم القومي",
                submittedDocs = "تم التسليم"
            )
        )
        repo.saveStep(
            Step(
                taskId = taskId,
                title = "التوجه للمأمورية وتقديم الطلب",
                status = STEP_DONE,
                date = "2026-12-12",
                placeName = "مأمورية شرق الإسكندرية",
                employeeName = "أ. محمد سعيد",
                employeePhone = "01000000009"
            )
        )
        repo.saveStep(
            Step(
                taskId = taskId,
                title = "متابعة الطلب لحد إصدار البطاقة الضريبية",
                status = STEP_PENDING,
                date = "2026-12-18"
            )
        )
        repo.saveStep(
            Step(
                taskId = taskId,
                title = "استلام البطاقة الضريبية",
                status = STEP_PENDING,
                date = "2026-12-24"
            )
        )

        repo.saveExpense(
            Expense(
                taskId = taskId,
                name = "تصوير وطباعة المستندات",
                category = "تصوير وطباعة",
                amountPiastres = 15000,
                date = "2026-12-10",
                method = "نقدي",
                payer = "المكتب"
            )
        )
        repo.saveExpense(
            Expense(
                taskId = taskId,
                name = "رسوم فتح الملف",
                category = "رسوم حكومية",
                amountPiastres = 120000,
                date = "2026-12-12",
                method = "محفظة إلكترونية",
                payer = "العميل"
            )
        )
        repo.saveExpense(
            Expense(
                taskId = taskId,
                name = "انتقالات المأمورية",
                category = "انتقالات",
                amountPiastres = 25000,
                date = "2026-12-12",
                method = "نقدي",
                payer = "المكتب"
            )
        )
        repo.saveExpense(
            Expense(
                taskId = t2,
                name = "رسوم تجديد السجل",
                category = "رسوم حكومية",
                amountPiastres = 65000,
                date = "2026-12-13",
                method = "تحويل بنكي",
                payer = "العميل"
            )
        )
        repo.saveExpense(
            Expense(
                taskId = t3,
                name = "أتعاب مندوب",
                category = "أتعاب مندوب",
                amountPiastres = 30000,
                date = "2026-12-14",
                method = "نقدي",
                payer = "المكتب",
                paid = false
            )
        )

        repo.saveMoney(
            Money(taskId = taskId, title = "دفعة مقدمة", amountPiastres = 200000, date = "2026-12-11")
        )
    }

    private fun shot(name: String, content: @Composable (AppViewModel) -> Unit) {
        compose.setContent {
            val vm: AppViewModel = viewModel()
            MaamTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        content(vm)
                    }
                }
            }
        }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val w = if (view.width > 0) view.width else 1644
        val h = if (view.height > 0) view.height else 3564
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val out = File(dir, name + ".png")
        out.parentFile?.mkdirs()
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("saved " + out.absolutePath + " " + bmp.width + "x" + bmp.height)
    }

    @Test
    fun s01home() = shot("01-home") { vm -> HomeScreen(vm) { BottomNav(vm, 0) } }

    @Test
    fun s02tasks() = shot("02-tasks") { vm -> TasksScreen(vm) { BottomNav(vm, 1) } }

    @Test
    fun s03taskDetail() = shot("03-task-detail") { vm -> TaskDetailScreen(vm, taskId) }

    @Test
    fun s04clients() = shot("04-clients") { vm -> ClientsScreen(vm) { BottomNav(vm, 2) } }

    @Test
    fun s05clientCard() = shot("05-client-card") { vm -> ClientDetailScreen(vm, clientId) }

    @Test
    fun s06expenses() = shot("06-expenses") { vm -> ExpensesScreen(vm) }

    @Test
    fun s07templates() = shot("07-templates") { vm -> TemplatesScreen(vm) { BottomNav(vm, 3) } }

    @Test
    fun s08inquiry() = shot("08-inquiry") { vm -> TTaxScreen(vm) { BottomNav(vm, 5) } }

    @Test
    fun s09settings() = shot("09-settings") { vm -> SettingsScreen(vm) { BottomNav(vm, 4) } }

    @Test
    fun s10about() = shot("10-about") { vm -> AboutScreen(vm) }
}
