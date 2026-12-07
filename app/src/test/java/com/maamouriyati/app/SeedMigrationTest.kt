package com.maamouriyati.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** بيحرس قواعد تحديث القوالب المدمجة: المتلمسش يتحدّث، والمتعدّل/المحذوف يفضل زي ما هو. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class SeedMigrationTest {

    private lateinit var ctx: Context
    private lateinit var repo: Repo

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.deleteDatabase("maamouriyati.db")
        repo = Repo(ctx)
    }

    @Test
    fun builtinTemplates_haveStableKeys_andStepsAreOrdered() {
        val all = repo.templates()
        assertEquals("عدد القوالب المدمجة", Seed.templates.size, all.size)
        assertEquals("مفاتيح الـseed لازم تكون فريدة", Seed.templates.size, Seed.templates.map { it.key }.toSet().size)

        val db = Db(ctx).readableDatabase
        db.rawQuery("SELECT COUNT(*) FROM templates WHERE builtin=1 AND seed_key IS NOT NULL", null).use {
            it.moveToFirst()
            assertEquals(Seed.templates.size, it.getInt(0))
        }
        db.rawQuery("SELECT COUNT(*) FROM templates WHERE builtin=1 AND seed_version=?", arrayOf(Db.SEED_VERSION.toString())).use {
            it.moveToFirst()
            assertEquals(Seed.templates.size, it.getInt(0))
        }
        db.close()

        // خطوات أول قالب بنفس ترتيب الـseed
        val first = all.first()
        val seedFirst = Seed.templates.first { it.name == first.name }
        val steps = repo.templateSteps(first.id)
        assertEquals(seedFirst.steps.size, steps.size)
        seedFirst.steps.forEachIndexed { i, s -> assertEquals(s.first, steps[i].title) }
    }

    @Test
    fun editingBuiltin_marksItTouched_soUpgradeLeavesItAlone() {
        val t = repo.templates().first()
        repo.saveTemplate(t.copy(name = "اسم عدّله المستخدم"))
        val db = Db(ctx).readableDatabase
        db.rawQuery("SELECT edited, builtin FROM templates WHERE id=?", arrayOf(t.id.toString())).use {
            it.moveToFirst()
            assertEquals(1, it.getInt(0))
            assertEquals(1, it.getInt(1))
        }
        db.close()
        assertEquals("اسم عدّله المستخدم", repo.template(t.id)!!.name)
    }

    @Test
    fun deletedBuiltin_isSoftDeleted_andDoesNotComeBack() {
        val t = repo.templates().first()
        repo.deleteTemplate(t.id)
        assertNull("القالب المحذوف مبيظهرش", repo.template(t.id))
        assertFalse(repo.templates().any { it.id == t.id })

        // الصف لسه موجود كعلامة حذف، عشان أي مزامنة جاية متعيدة إضافته
        val db = Db(ctx).readableDatabase
        db.rawQuery("SELECT deleted FROM templates WHERE id=?", arrayOf(t.id.toString())).use {
            it.moveToFirst()
            assertEquals(1, it.getInt(0))
        }
        db.close()

        // إعادة فتح القاعدة (زي ترقية) مش بترجّع المحذوف
        val db2 = Db(ctx).writableDatabase
        db2.close()
        assertNull(repo.template(t.id))
        assertFalse(repo.templates().any { it.id == t.id })
    }

    @Test
    fun userCreatedTemplate_isNotBuiltin() {
        val id = repo.saveTemplate(Template(category = "عام", name = "قالب من الصفر"))
        val db = Db(ctx).readableDatabase
        db.rawQuery("SELECT builtin, seed_key FROM templates WHERE id=?", arrayOf(id.toString())).use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
            assertTrue(it.isNull(1))
        }
        db.close()
    }

    @Test
    fun everyBuiltinTemplate_declaresExecutionMode() {
        val all = repo.templates()
        all.forEach { assertTrue("نوع التنفيذ ناقص: ${it.name}", it.mode in listOf(MODE_ONLINE, MODE_FIELD, MODE_MIXED)) }
        // فلتر أحمد: كل القوالب فيها جزء ميداني — مفيش خدمة أونلاين بالكامل
        assertFalse("قالب أونلاين بالكامل المفروض يتشال", all.any { it.mode == MODE_ONLINE })
        // القالب البحثي للتوقيع/الختم الإلكتروني: ميداني وفيه خطوة التوكن
        val esign = all.first { it.name.contains("توقيع") }
        assertEquals(MODE_FIELD, esign.mode)
        val esignSteps = repo.templateSteps(esign.id).map { it.title }
        assertTrue("خطوة التوكن ناقصة", esignSteps.any { it.contains("التوكن") })
        assertTrue("مسار التجديد ناقص", esignSteps.any { it.contains("مسار التجديد") })
    }

    /**
     * حارس الرسوم: بيمسك المبالغ والأرقام المالية و«تقديري» بس.
     * كلمة «رسوم» لوحدها مسموحة — «سداد الرسوم» خطوة حقيقية مش مبلغ.
     */
    private fun hasMoney(text: String): Boolean {
        val currency = Regex("جنيه|ج\\.م|EGP|ريال", RegexOption.IGNORE_CASE)
        val estimated = text.contains("تقديري")
        val amountWithCurrency = Regex("\\d\\s*(جنيه|ج\\.م|EGP)").containsMatchIn(text)
        val moneyNumber = Regex("\\d{1,3}([,،]\\d{3})+|\\d+[.,]\\d{1,2}").containsMatchIn(text)
        return currency.containsMatchIn(text) || estimated || amountWithCurrency || moneyNumber
    }

    @Test
    fun templatesContainNoFeesOrEstimates() {
        // الحارس نفسه: بيمسك المبلغ، ويسيب اسم الخطوة الإجرائي
        assertTrue("لازم يمسك مبلغ", hasMoney("رسوم 200 جنيه"))
        assertTrue("لازم يمسك مبلغ بفاصلة", hasMoney("1,500 ج.م"))
        assertTrue("لازم يمسك تقديري", hasMoney("رسوم تقديرية"))
        assertFalse("«سداد الرسوم» خطوة مش مبلغ", hasMoney("سداد الرسوم"))
        assertFalse("«تحديد قيمة الرسوم» خطوة مش مبلغ", hasMoney("تحديد قيمة الرسوم"))

        // مفيش أي عمود رسوم في سكيما القوالب
        val db = Db(ctx).readableDatabase
        db.rawQuery("PRAGMA table_info(templates)", null).use { c ->
            while (c.moveToNext()) {
                val col = c.getString(c.getColumnIndexOrThrow("name"))
                assertFalse("عمود رسوم في القوالب: $col", col.contains("fee", true) || col.contains("price", true) || col.contains("amount", true))
            }
        }
        db.rawQuery("PRAGMA table_info(template_steps)", null).use { c ->
            while (c.moveToNext()) {
                val col = c.getString(c.getColumnIndexOrThrow("name"))
                assertFalse("عمود رسوم في خطوات القالب: $col", col.contains("fee", true) || col.contains("price", true) || col.contains("amount", true))
            }
        }
        db.close()

        repo.templates().forEach { t ->
            listOf(t.name, t.entity, t.notes).forEach { txt ->
                assertFalse("مبلغ في نص القالب: $txt", hasMoney(txt))
            }
            repo.templateSteps(t.id).forEach { st ->
                assertFalse("مبلغ في خطوة: ${st.title}", hasMoney(st.title))
                assertFalse("مبلغ في مستندات: ${st.docs}", hasMoney(st.docs))
            }
        }
    }

    /**
     * استرجاع نسخة احتياطية قديمة: القوالب المدمجة بترجع لنسخة التطبيق الحالية،
     * والقالب اللي المستخدم عدّله مبيتلمسش.
     */
    @Test
    fun restoringOldBackup_resyncsBuiltinTemplates() {
        val all = repo.templates()
        val untouched = all.first { it.name.contains("قفل ملف ضريبي") }
        val seedTpl = Seed.templates.first { it.name == untouched.name }
        val edited = all.first { it.name.contains("وثيقة بيانات") }
        repo.saveTemplate(edited.copy(name = "اسم عدّله المستخدم"))

        // نسخة احتياطية "قديمة": قالب مدمج من غير خطواته، وقالب متعدّل باسم المستخدم
        val json = org.json.JSONObject(repo.exportJson())
        val tplArr = json.getJSONArray("templates")
        for (i in 0 until tplArr.length()) {
            val o = tplArr.getJSONObject(i)
            if (o.optLong("id") == untouched.id) {
                o.put("edited", 0)
                o.put("deleted", 0)
                o.put("seed_version", 0)
            }
        }
        val stepsArr = json.getJSONArray("template_steps")
        val kept = org.json.JSONArray()
        for (i in 0 until stepsArr.length()) {
            val o = stepsArr.getJSONObject(i)
            if (o.optLong("template_id") != untouched.id) kept.put(o)
        }
        json.put("template_steps", kept)

        val ok = com.maamouriyati.app.util.Backup.restore(
            ctx, repo, java.io.ByteArrayInputStream(json.toString().toByteArray(Charsets.UTF_8))
        )
        assertTrue("الاسترجاع فشل", ok)

        val steps = repo.templateSteps(untouched.id)
        assertEquals("خطوات القالب المدمج رجعت", seedTpl.steps.size, steps.size)
        assertEquals(seedTpl.steps[0].first, steps[0].title)
        assertEquals("قالب المستخدم متلمسش", "اسم عدّله المستخدم", repo.template(edited.id)!!.name)
    }
}
