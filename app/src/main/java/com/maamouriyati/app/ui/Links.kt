package com.maamouriyati.app.ui

import com.maamouriyati.app.data.I18n
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maamouriyati.app.util.Files
import java.io.File

/**
 * تحويل أي حقل قابل للضغط لنية تفتح التطبيق المناسب على الجهاز.
 * كل الفتح بيمر من هنا: تنظيف القيمة، ثم ACTION_*، ولو مفيش تطبيق بيستقبل النوع
 * بنمسك الاستثناء ونطلع رسالة بدل ما التطبيق يقع.
 */
object Links {

    /** يحول الأرقام العربية/الفارسية لأرقام إنجليزية ويسيب الباقي زي ما هو. */
    fun latinDigits(s: String): String = buildString {
        for (ch in s) {
            when (ch) {
                in '\u0660'..'\u0669' -> append(('0' + (ch - '\u0660')))
                in '\u06F0'..'\u06F9' -> append(('0' + (ch - '\u06F0')))
                else -> append(ch)
            }
        }
    }

    /** tel: — بيشيل المسافات والشرطات والأقواس ويسيب + في الأول بس. */
    fun telUri(raw: String): String? {
        val d = latinDigits(raw).trim()
        if (d.isBlank()) return null
        val cleaned = buildString {
            d.forEachIndexed { i, ch ->
                when {
                    ch.isDigit() -> append(ch)
                    ch == '+' && i == 0 -> append('+')
                }
            }
        }
        val digits = cleaned.count { it.isDigit() }
        return if (digits in 3..15) "tel:$cleaned" else null
    }

    /** mailto: — بس لو الشكل فعلاً إيميل. */
    fun mailUri(raw: String): String? {
        val e = latinDigits(raw).trim().replace(" ", "")
        val at = e.indexOf('@')
        if (at <= 0) return null
        val domain = e.substring(at + 1)
        if (!domain.contains('.') || domain.startsWith('.') || domain.endsWith('.')) return null
        return "mailto:$e"
    }

    /** geo: — للعنوان أو اسم المكان. */
    fun mapUri(query: String): String? {
        val q = query.trim()
        return if (q.isBlank()) null else "geo:0,0?q=" + Uri.encode(q)
    }

    /** لينك خرائط محفوظ أو أي لينك موقع. */
    fun webUri(raw: String): String? {
        val t = raw.trim()
        if (t.isBlank()) return null
        val withScheme = when {
            t.startsWith("http://", true) || t.startsWith("https://", true) -> t
            else -> "https://" + t
        }
        val host = withScheme.substringAfter("://").substringBefore("/")
        return if (host.contains('.')) withScheme else null
    }

    fun open(ctx: Context, uri: String?) {
        if (uri.isNullOrBlank()) return
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, I18n.t("مفيش تطبيق على الجهاز يفتح النوع ده"), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, I18n.t("مش قادر أفتح ده"), Toast.LENGTH_SHORT).show()
        }
    }

    fun openPhone(ctx: Context, raw: String) {
        val uri = telUri(raw)
        if (uri == null) {
            Toast.makeText(ctx, I18n.t("الرقم مش صالح للاتصال"), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            // ACTION_DIAL بيفتح لوحة الاتصال بالرقم — مش بيتصل لوحده ومحتاجش صلاحية
            ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse(uri)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, I18n.t("مفيش تطبيق تليفون على الجهاز"), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, I18n.t("مش قادر أفتح لوحة الاتصال"), Toast.LENGTH_SHORT).show()
        }
    }

    fun openMail(ctx: Context, raw: String) {
        val uri = mailUri(raw)
        if (uri == null) {
            Toast.makeText(ctx, I18n.t("الإيميل مش صالح"), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse(uri)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, I18n.t("مفيش تطبيق إيميل على الجهاز"), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, I18n.t("مش قادر أفتح تطبيق الإيميل"), Toast.LENGTH_SHORT).show()
        }
    }

    fun openMap(ctx: Context, query: String, savedLink: String = "") {
        val saved = webUri(savedLink)
        if (saved != null) { open(ctx, saved); return }
        val geo = mapUri(query)
        if (geo == null) {
            Toast.makeText(ctx, I18n.t("مفيش مكان محدد"), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(geo)))
        } catch (e: ActivityNotFoundException) {
            // مفيش تطبيق خرائط: نجرّب جوجل مابس في المتصفح
            open(ctx, "https://maps.google.com/?q=" + Uri.encode(query.trim()))
        } catch (e: Exception) {
            Toast.makeText(ctx, I18n.t("مش قادر أفتح الخريطة"), Toast.LENGTH_SHORT).show()
        }
    }

    fun openAttachment(ctx: Context, path: String, mime: String) {
        val f = File(path)
        if (!f.exists()) {
            Toast.makeText(ctx, I18n.t("الملف مش موجود على الجهاز"), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val i = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Files.uriFor(ctx, f), if (mime.isBlank()) "*/*" else mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(i)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, I18n.t("مفيش تطبيق على الجهاز يفتح الملف ده"), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, I18n.t("مش قادر أفتح الملف"), Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * صف معلومات زي InfoRow لكن القيمة فيه لينك ظاهر (تحته خط ولون) وبيفتح تطبيق تاني.
 * لو الـuri مش صالح بيرجع صف عادي من غير ما يبان قابل للضغط.
 */
@Composable
fun LinkRow(
    label: String,
    value: String,
    uri: String?,
    description: String = label,
    onClick: (() -> Unit)? = null
) {
    if (value.isBlank()) return
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            label,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(120.dp)
        )
        if (uri == null && onClick == null) {
            Text(value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
        } else {
            Text(
                value,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .weight(1f)
                    .clickable { if (onClick != null) onClick() else Links.open(ctx, uri) }
                    .semantics { contentDescription = "$description: $value" }
            )
        }
    }
}
