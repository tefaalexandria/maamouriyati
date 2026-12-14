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
import com.maamouriyati.app.data.I18n
import com.maamouriyati.app.data.Repo
import com.maamouriyati.app.ui.AppViewModel
import com.maamouriyati.app.ui.MaamTheme
import com.maamouriyati.app.ui.TTaxScreen
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** لقطة لشاشة T TAX بعد ما بقى الدخول على بوابة الفاتورة الإلكترونية. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w411dp-h1600dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TTaxScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        I18n.en = false
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        app.deleteDatabase("maamouriyati.db")
        Repo(app)
    }

    @Test
    fun tTaxShowsPortalLoginAndTaxpayerCard() {
        compose.setContent {
            val vm: AppViewModel = viewModel()
            MaamTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        TTaxScreen(vm)
                    }
                }
            }
        }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val w = if (view.width > 0) view.width else 1233
        val h = if (view.height > 0) view.height else 4800
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val out = File("/downloads/ui-ttax.png")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("saved " + out.absolutePath)
    }
}
