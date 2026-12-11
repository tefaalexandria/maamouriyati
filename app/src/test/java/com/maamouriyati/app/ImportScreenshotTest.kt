package com.maamouriyati.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.Client
import com.maamouriyati.app.data.I18n
import com.maamouriyati.app.data.Repo
import com.maamouriyati.app.ui.AppViewModel
import com.maamouriyati.app.ui.ImportClientsScreen
import com.maamouriyati.app.ui.MaamTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** لقطات لشاشة استيراد شيت Excel — من نفس الكود اللي بيتبني في التطبيق. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w411dp-h1800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImportScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sheet = listOf(
        listOf("اسم العميل", "اسم الشركة", "رقم التسجيل", "رقم التليفون", "العنوان", "المأمورية"),
        listOf("أحمد توفيق حسن ابراهيم سليمان", "مكتب أحمد توفيق للمحاسبة", "200123456", "01000000000", "سموحة - الإسكندرية", "مأمورية ضرائب سموحة"),
        listOf("سلمى جمال", "فريسكا", "200987654", "01111111111", "العجمي - الإسكندرية", "مأمورية ضرائب العجمي"),
        listOf("محمود نبيل", "شركة النور للتجارة", "200555444", "01222222222", "المنتزه - الإسكندرية", "مأمورية ضرائب المنتزه")
    )

    @Before
    fun seed() {
        I18n.en = false
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        app.deleteDatabase("maamouriyati.db")
        val repo = Repo(app)
        repo.saveClient(Client(name = "أحمد توفيق حسن ابراهيم سليمان", phone = "01000000000"))
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val w = if (view.width > 0) view.width else 1233
        val h = if (view.height > 0) view.height else 5400
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val out = File("/downloads/ui-" + name + ".png")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("saved " + out.absolutePath + " " + bmp.width + "x" + bmp.height)
    }

    private fun render() {
        compose.setContent {
            val vm: AppViewModel = viewModel()
            MaamTheme {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (I18n.en) LayoutDirection.Ltr else LayoutDirection.Rtl
                ) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        ImportClientsScreen(vm, sheet, "عملاء-2026.xlsx")
                    }
                }
            }
        }
    }

    @Test
    fun arabicImportScreen() {
        render()
        shot("import-ar")
    }
}
