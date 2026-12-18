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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * شاشة الموافقة على سياسة الخصوصية، بتظهر مرة واحدة قبل أي استخدام.
 * مفيش أي جمع بيانات قبل الضغط على «موافق»؛ و«مش موافق» بيكمّل من غير إحصاءات.
 */
@Composable
fun ConsentScreen(onAnswer: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                I18n.t("سياسة الخصوصية — مأمورياتي"),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                I18n.t("اقرا السياسة دي الأول. مفيش أي بيانات بتتبعت قبل موافقتك، والإحصاءات بتفضل مقفولة لو رفضت."),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState())
            ) {
                Text(Privacy.bodyAr(), fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                Divider()
                Spacer(Modifier.height(12.dp))
                Text(Privacy.bodyEn(), fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = {
                    try {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Privacy.POLICY_URL)))
                    } catch (e: Exception) {
                        // مفيش متصفح
                    }
                }) { Text(Privacy.POLICY_URL, fontSize = 11.sp) }
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = { onAnswer(true) }, modifier = Modifier.fillMaxWidth()) {
                Text(I18n.t("موافق على السياسة"))
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { onAnswer(false) }, modifier = Modifier.fillMaxWidth()) {
                Text(I18n.t("مش موافق — استخدام من غير إحصاءات"))
            }
        }
    }
}
