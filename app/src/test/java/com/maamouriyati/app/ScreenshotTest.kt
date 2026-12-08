package com.maamouriyati.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.Client
import com.maamouriyati.app.data.I18n
import com.maamouriyati.app.data.Repo
import com.maamouriyati.app.data.Task
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** يولّد لقطات للواجهة الإنجليزية من نفس الكود المنشور. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun seed() {
        I18n.en = false
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = Repo(app)
        if (repo.clients().isEmpty()) {
            val clientId = repo.saveClient(Client(name = "أحمد محمود", phone = "01001234567", type = "فرد"))
            repo.saveTask(
                Task(
                    clientId = clientId, title = "نقل ملكية سيارة", type = "مرور",
                    entity = "إدارة المرور", priority = "مهم", status = "قيد التنفيذ",
                    startDate = "2026-12-01", dueDate = "2026-12-15"
                )
            )
            repo.saveTask(
                Task(
                    clientId = clientId, title = "قيد سجل تجاري", type = "سجل تجاري",
                    entity = "مكتب السجل التجاري", priority = "عادية", status = "جديد",
                    startDate = "2026-12-05", dueDate = "2026-12-20"
                )
            )
            repo.saveTask(
                Task(
                    clientId = clientId, title = "تجديد بطاقة ضريبية", type = "ضرائب",
                    entity = "مأمورية الضرائب", priority = "مهم جدًا", status = "مكتمل",
                    startDate = "2026-11-20", dueDate = "2026-11-30"
                )
            )
        }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val act = compose.activity
        val view = act.window.decorView
        val w = if (view.width > 0) view.width else 1233
        val h = if (view.height > 0) view.height else 2673
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val out = File("/downloads/ui-" + name + ".png")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("saved " + out.absolutePath + " " + bmp.width + "x" + bmp.height)
    }

    @Test
    fun treeDebug() {
        compose.waitForIdle()
        println("TREE>>>" + compose.onRoot().printToString(maxDepth = 6))
    }

    @Test
    fun homeEnglish() {
        compose.onNodeWithText("EN").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tasks").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Home").performClick()
        shot("home-en")
    }

    @Test
    fun tasksEnglish() {
        compose.onNodeWithText("EN").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tasks").performClick()
        shot("tasks-en")
    }

    @Test
    fun aboutEnglish() {
        compose.onNodeWithText("EN").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Settings").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("About and updates").performScrollTo().performClick()
        compose.waitForIdle()
        shot("about-en")
    }
}
