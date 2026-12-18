package com.maamouriyati.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.maamouriyati.app.data.I18n
import com.maamouriyati.app.data.Privacy
import com.maamouriyati.app.notify.Reminders
import com.maamouriyati.app.ui.AppRoot
import com.maamouriyati.app.ui.AppViewModel
import com.maamouriyati.app.ui.ConsentScreen
import com.maamouriyati.app.ui.MaamTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        I18n.init(this)
        Reminders.ensureChannel(this)
        // الإحصاءات بتفضل مقفولة لحد ما المستخدم يوافق على سياسة الخصوصية
        Privacy.applyAnalytics(this, Privacy.accepted(this) && Privacy.analyticsOn(this))
        setContent {
            val vm: AppViewModel = viewModel()
            MaamTheme {
                CompositionLocalProvider(LocalLayoutDirection provides if (I18n.en) LayoutDirection.Ltr else LayoutDirection.Rtl) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        var answered by remember { mutableStateOf(Privacy.asked(this@MainActivity)) }
                        if (answered) {
                            AppRoot(vm)
                        } else {
                            ConsentScreen { acceptedNow ->
                                Privacy.answer(this@MainActivity, acceptedNow)
                                answered = true
                            }
                        }
                    }
                }
            }
        }
    }
}
