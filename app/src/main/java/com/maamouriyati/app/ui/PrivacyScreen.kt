package com.maamouriyati.app.ui

import com.maamouriyati.app.data.I18n
import com.maamouriyati.app.data.Privacy
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** سياسة الخصوصية كاملة جوه التطبيق. */
@Composable
fun PrivacyScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    Screen(title = I18n.t("سياسة الخصوصية"), onBack = { vm.back() }) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            Text(Privacy.bodyAr(), fontSize = 12.sp)
            Spacer(Modifier.height(14.dp))
            Divider()
            Spacer(Modifier.height(14.dp))
            Text(Privacy.bodyEn(), fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Privacy.POLICY_URL)))
                } catch (e: Exception) {
                    // مفيش متصفح
                }
            }) { Text(Privacy.POLICY_URL, fontSize = 11.sp) }
            Spacer(Modifier.height(24.dp))
        }
    }
}
