package com.maamouriyati.app.util

import android.content.Context
import com.maamouriyati.app.data.Db
import com.maamouriyati.app.data.Repo
import com.maamouriyati.app.data.Today
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * نسخة احتياطية كملف zip واحد: data.json + مجلد attachments/.
 * كده الصور بتترجع مع البيانات على أي جهاز.
 */
object Backup {

    fun create(ctx: Context, repo: Repo): File {
        val out = File(Files.exportDir(ctx), "maamouriyati-backup-" + Today.value() + ".zip")
        ZipOutputStream(BufferedOutputStream(out.outputStream())).use { zos ->
            zos.putNextEntry(ZipEntry("data.json"))
            zos.write(repo.exportJson().toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            Files.attachmentsDir(ctx).listFiles()?.forEach { f ->
                if (f.isFile) {
                    zos.putNextEntry(ZipEntry("attachments/" + f.name))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
        return out
    }

    /** يسترجع من zip (بيانات + صور) أو من JSON قديم. */
    fun restore(ctx: Context, repo: Repo, raw: InputStream): Boolean {
        val input = BufferedInputStream(raw)
        input.mark(4)
        val b0 = input.read()
        val b1 = input.read()
        input.reset()
        val isZip = b0 == 0x50 && b1 == 0x4B
        val ok = if (isZip) restoreZip(ctx, repo, input) else repo.importJson(input.readBytes().toString(Charsets.UTF_8))
        // النسخة الاحتياطية جواها جداول القوالب زي ما كانت وقت أخذها، ومفيش فيها جدول meta،
        // فبعد الاسترجاع بنعيد مزامنة القوالب المدمجة عشان ترجع لنسخة التطبيق الحالية
        // (من غير ما نلمس قالب عدّله المستخدم أو حذفه).
        if (ok) {
            try {
                Db(ctx).resyncBuiltinTemplates()
            } catch (e: Exception) {
                // لو المزامنة فشلت البيانات المسترجعة زي ما هي — مش بنفشل الاسترجاع نفسه
            }
        }
        return ok
    }

    private fun restoreZip(ctx: Context, repo: Repo, input: InputStream): Boolean {
        var json: String? = null
        val dir = Files.attachmentsDir(ctx)
        ZipInputStream(input).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val name = entry.name ?: ""
                if (!entry.isDirectory) {
                    when {
                        name == "data.json" -> json = zis.readBytes().toString(Charsets.UTF_8)
                        name.startsWith("attachments/") -> {
                            // اسم الملف جوه النسخة الاحتياطية مش موثوق: ممكن يكون مسار مطلق
                            // أو فيه .. يطلّع الكتابة بره مجلد المرفقات (Zip Slip).
                            // بناخد اسم الملف بس ونتأكد إن المسار النهائي جوه المجلد.
                            val f = safeAttachmentFile(dir, name)
                            if (f != null) f.outputStream().use { out -> zis.copyTo(out) }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val data = json ?: return false
        val ok = repo.importJson(data)
        if (ok) repo.normalizeAttachmentPaths(dir.absolutePath)
        return ok
    }

    /**
     * بيرجّع ملف جوه [dir] لاسم بايت في النسخة الاحتياطية، أو null لو الاسم مش آمن:
     * مسار مطلق، أو فيه .. أو .، أو المسار النهائي بعد canonical بره المجلد.
     */
    private fun safeAttachmentFile(dir: File, entryName: String): File? {
        val inner = entryName.removePrefix("attachments/")
        if (inner.isEmpty()) return null
        if (inner.startsWith("/") || inner.startsWith("\\")) return null
        if (File(inner).isAbsolute) return null
        val segments = inner.split('/', '\\')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
        val leaf = segments.last()
        if (leaf.isEmpty() || leaf == "." || leaf == "..") return null
        val base = dir.canonicalFile
        val target = File(base, leaf).canonicalFile
        if (!target.path.startsWith(base.path + File.separator)) return null
        return target
    }
}
