package com.maamouriyati.app.util

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

object Files {

    fun attachmentsDir(ctx: Context): File = File(ctx.filesDir, "attachments").apply { mkdirs() }

    fun newImageFile(ctx: Context): File =
        File(attachmentsDir(ctx), "img_" + System.currentTimeMillis() + ".jpg")

    fun uriFor(ctx: Context, f: File): Uri =
        FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    fun importFromUri(ctx: Context, uri: Uri): File? = try {
        val ext = when {
            uri.toString().contains("png") -> "png"
            uri.toString().contains("webp") -> "webp"
            else -> "jpg"
        }
        val out = File(attachmentsDir(ctx), "img_" + System.currentTimeMillis() + "." + ext)
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        }
        if (out.exists() && out.length() > 0) out else null
    } catch (e: Exception) {
        null
    }

    fun exportDir(ctx: Context): File = File(ctx.cacheDir, "exports").apply { mkdirs() }

    /** اسم الأصل اللي جوه التطبيق لشيت العملاء الفاضي. */
    const val TEMPLATE_ASSET = "clients-sheet.xlsx"

    /** الاسم اللي المستخدم بيشوفه لما ينزّل الشيت الفاضي. */
    const val TEMPLATE_FILE_NAME = "شيت العملاء - فاضي.xlsx"

    /** بينسخ شيت العملاء الفاضي من أصول التطبيق لملف جاهز للحفظ — نفس الملف بالحرف. */
    fun templateSheet(ctx: Context): File {
        val out = File(exportDir(ctx), TEMPLATE_FILE_NAME)
        ctx.assets.open(TEMPLATE_ASSET).use { input -> out.outputStream().use { input.copyTo(it) } }
        return out
    }
}
