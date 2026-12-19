package com.maamouriyati.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * قاعدة البيانات المحلية. سكيما معيارية بمفاتيح أجنبية وفهارس على كل FK.
 * الترقيات تتم عبر ترحيلات صريحة (onUpgrade) — ممنوع الحذف التدميري.
 */
class Db(context: Context) : SQLiteOpenHelper(context, "maamouriyati.db", null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE clients(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, phone TEXT, national_id TEXT, address TEXT, email TEXT, type TEXT, mandate TEXT, declaration TEXT, tax_no TEXT, activity TEXT, tax_status TEXT, tax_file_no TEXT, sector TEXT, governorate TEXT, notes TEXT, created_at INTEGER, deleted_at INTEGER NOT NULL DEFAULT 0, uid TEXT, updated_at INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE companies(id INTEGER PRIMARY KEY AUTOINCREMENT, client_id INTEGER NOT NULL REFERENCES clients(id) ON DELETE CASCADE, name TEXT NOT NULL, legal_form TEXT, activity TEXT, crn TEXT, tax_no TEXT, address TEXT, founded_at TEXT, contact TEXT, notes TEXT, uid TEXT, updated_at INTEGER NOT NULL DEFAULT 0, deleted INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE tasks(id INTEGER PRIMARY KEY AUTOINCREMENT, client_id INTEGER NOT NULL REFERENCES clients(id) ON DELETE CASCADE, company_id INTEGER REFERENCES companies(id) ON DELETE SET NULL, title TEXT NOT NULL, type TEXT, entity TEXT, start_date TEXT, due_date TEXT, assignee TEXT, status TEXT, priority TEXT, description TEXT, notes TEXT, due_time TEXT, remind_at INTEGER NOT NULL DEFAULT 0, created_at INTEGER, uid TEXT, updated_at INTEGER NOT NULL DEFAULT 0, deleted INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE steps(id INTEGER PRIMARY KEY AUTOINCREMENT, task_id INTEGER NOT NULL REFERENCES tasks(id) ON DELETE CASCADE, title TEXT NOT NULL, description TEXT, date TEXT, time TEXT, status TEXT, place_name TEXT, lat TEXT, lng TEXT, maps_url TEXT, employee_name TEXT, employee_phone TEXT, required_docs TEXT, submitted_docs TEXT, notes TEXT, sort_order INTEGER, skip_reason TEXT, remind_at INTEGER NOT NULL DEFAULT 0, uid TEXT, updated_at INTEGER NOT NULL DEFAULT 0, deleted INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE step_actions(id INTEGER PRIMARY KEY AUTOINCREMENT, step_id INTEGER NOT NULL REFERENCES steps(id) ON DELETE CASCADE, kind TEXT, title TEXT, date TEXT, notes TEXT, done INTEGER, uid TEXT, updated_at INTEGER NOT NULL DEFAULT 0, deleted INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE expenses(id INTEGER PRIMARY KEY AUTOINCREMENT, task_id INTEGER NOT NULL REFERENCES tasks(id) ON DELETE CASCADE, step_id INTEGER REFERENCES steps(id) ON DELETE CASCADE, name TEXT, category TEXT, amount_piastres INTEGER NOT NULL DEFAULT 0, date TEXT, method TEXT, payer TEXT, paid INTEGER NOT NULL DEFAULT 1, notes TEXT, uid TEXT, updated_at INTEGER NOT NULL DEFAULT 0, deleted INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE collections(id INTEGER PRIMARY KEY AUTOINCREMENT, task_id INTEGER NOT NULL REFERENCES tasks(id) ON DELETE CASCADE, title TEXT, amount_piastres INTEGER NOT NULL DEFAULT 0, date TEXT, notes TEXT, uid TEXT, updated_at INTEGER NOT NULL DEFAULT 0, deleted INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE templates(id INTEGER PRIMARY KEY AUTOINCREMENT, category TEXT, name TEXT, entity TEXT, notes TEXT, builtin INTEGER NOT NULL DEFAULT 0, edited INTEGER NOT NULL DEFAULT 0, deleted INTEGER NOT NULL DEFAULT 0, seed_key TEXT, seed_version INTEGER NOT NULL DEFAULT 0, mode TEXT NOT NULL DEFAULT 'mixed', department_id INTEGER REFERENCES departments(id) ON DELETE SET NULL, uid TEXT, updated_at INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
        db.execSQL("CREATE TABLE departments(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE, sort_order INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE template_steps(id INTEGER PRIMARY KEY AUTOINCREMENT, template_id INTEGER NOT NULL REFERENCES templates(id) ON DELETE CASCADE, title TEXT, docs TEXT, sort_order INTEGER, uid TEXT, updated_at INTEGER NOT NULL DEFAULT 0, deleted INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE attachments(id INTEGER PRIMARY KEY AUTOINCREMENT, step_id INTEGER NOT NULL REFERENCES steps(id) ON DELETE CASCADE, path TEXT NOT NULL, name TEXT, mime TEXT, created_at INTEGER, uid TEXT, updated_at INTEGER NOT NULL DEFAULT 0, deleted INTEGER NOT NULL DEFAULT 0)")

        db.execSQL("CREATE INDEX idx_companies_client ON companies(client_id)")
        db.execSQL("CREATE INDEX idx_tasks_client ON tasks(client_id)")
        db.execSQL("CREATE INDEX idx_tasks_company ON tasks(company_id)")
        db.execSQL("CREATE INDEX idx_steps_task ON steps(task_id)")
        db.execSQL("CREATE INDEX idx_actions_step ON step_actions(step_id)")
        db.execSQL("CREATE INDEX idx_exp_task ON expenses(task_id)")
        db.execSQL("CREATE INDEX idx_exp_step ON expenses(step_id)")
        db.execSQL("CREATE INDEX idx_col_task ON collections(task_id)")
        db.execSQL("CREATE INDEX idx_tpl_steps ON template_steps(template_id)")
        db.execSQL("CREATE INDEX idx_tpl_dept ON templates(department_id)")
        db.execSQL("CREATE INDEX idx_att_step ON attachments(step_id)")
        db.execSQL("CREATE INDEX idx_steps_remind ON steps(remind_at)")
        db.execSQL("CREATE INDEX idx_tasks_remind ON tasks(remind_at)")
        for (t in SYNC_TABLES) db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_" + t + "_uid ON " + t + "(uid)")

        syncBuiltinTemplates(db)
    }

    /**
     * لو بيانات القوالب اتغيّرت من غير ما نسخة السكيما تتغيّر، بنزامنها أول ما القاعدة تفتح.
     * القوالب اللي المستخدم عدّلها أو حذفها مبتتلمسش زي ما هي.
     */
    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        val stored = try {
            db.rawQuery("SELECT value FROM meta WHERE key='seed_version'", null).use {
                if (it.moveToFirst()) it.getString(0)?.toIntOrNull() ?: 0 else 0
            }
        } catch (e: Exception) {
            0
        }
        if (stored < SEED_VERSION) syncBuiltinTemplates(db)
        // أي صف دخل من نسخة احتياطية قديمة (مفيهاش الأعمدة الجديدة) بياخد معرّفه هنا.
        fillUids(db)
        // ترقية: أي رقم قومي أو رقم ضريبي لسه مخزّن كنص صريح بيتشفّر هنا مرة واحدة.
        encryptSensitiveFields(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // ترحيلات تدريجية: كل خطوة ترحيل هنا تُطبّق بالترتيب. لا حذف تدميري.
        var v = oldVersion
        if (v < 1) v = 1

        if (v < 2) {
            // v2: علامات القوالب المدمجة + إصدار الـseed.
            db.execSQL("ALTER TABLE templates ADD COLUMN builtin INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE templates ADD COLUMN edited INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE templates ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE templates ADD COLUMN seed_key TEXT")
            db.execSQL("ALTER TABLE templates ADD COLUMN seed_version INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE TABLE IF NOT EXISTS meta(key TEXT PRIMARY KEY, value TEXT)")

            // ربط القوالب المدمجة الموجودة (v1) بالـseed بمطابقة الاسم بس.
            // مفيش أي تخمين بالترتيب: أي قالب مش لاقي مفتاح بالاسم بيتعلّم "اتلمس"
            // وبيفضل بنصه القديم زي ما هو، لحد ما المستخدم يعدّله بنفسه.
            for (t in Seed.templates) {
                val tag = ContentValues().apply {
                    put("builtin", 1)
                    put("seed_key", t.key)
                    put("seed_version", 0) // هيتحدّث في syncBuiltinTemplates
                }
                db.update("templates", tag, "name=? AND builtin=0 AND seed_key IS NULL", arrayOf(t.name))
            }

            // القوالب القديمة اللي ملهاش مفتاح: دي إما مدمجة اتغيّر اسمها أو قوالب
            // أنشأها المستخدم. الاتنين بيتعلّموا "متلمس" ومش هيتكتب فوقهم.
            var maxSeedId = 0L
            db.rawQuery("SELECT id FROM templates ORDER BY id LIMIT 1 OFFSET ?", arrayOf((Seed.templates.size - 1).toString())).use {
                if (it.moveToFirst()) maxSeedId = it.getLong(0)
            }
            if (maxSeedId > 0) {
                db.execSQL(
                    "UPDATE templates SET builtin=1, edited=1, seed_key='legacy-'||id " +
                        "WHERE builtin=0 AND seed_key IS NULL AND id<=?",
                    arrayOf(maxSeedId)
                )
            }
            v = 2
        }

        if (v < 3) {
            // v3: نوع تنفيذ القالب (أونلاين/ميداني/مختلط)
            db.execSQL("ALTER TABLE templates ADD COLUMN mode TEXT NOT NULL DEFAULT 'mixed'")
            v = 3
        }

        if (v < 4) {
            // v4: تصنيف على مستويين — شعبة/إدارة ← مأمورية.
            db.execSQL("CREATE TABLE IF NOT EXISTS departments(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE, sort_order INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("ALTER TABLE templates ADD COLUMN department_id INTEGER REFERENCES departments(id) ON DELETE SET NULL")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_tpl_dept ON templates(department_id)")
            // بنحوّل التصنيف المسطح القديم لشعب، عشان مفيش قالب يفضل من غير شعبة
            db.execSQL("INSERT OR IGNORE INTO departments(name, sort_order) SELECT DISTINCT category, 0 FROM templates WHERE category IS NOT NULL AND TRIM(category) <> ''")
            db.execSQL("UPDATE templates SET department_id = (SELECT d.id FROM departments d WHERE d.name = templates.category) WHERE department_id IS NULL")
            v = 4
        }

        if (v < 5) {
            // v5: وقت للموعد النهائي + تنبيه على مستوى المهمة، والأولوية بقت ٣ درجات بكلام واضح.
            db.execSQL("ALTER TABLE tasks ADD COLUMN due_time TEXT")
            db.execSQL("ALTER TABLE tasks ADD COLUMN remind_at INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_tasks_remind ON tasks(remind_at)")
            db.execSQL("UPDATE tasks SET priority='مهم' WHERE priority IN ('عالية')")
            db.execSQL("UPDATE tasks SET priority='مهم جدًا' WHERE priority IN ('عاجلة')")
            db.execSQL("UPDATE tasks SET priority='عادية' WHERE priority IN ('منخفضة') OR priority IS NULL OR priority=''")
            v = 5
        }

        if (v < 6) {
            // v6: مأمورية الضرائب على العميل — بتيجي من استيراد شيت Excel.
            db.execSQL("ALTER TABLE clients ADD COLUMN mandate TEXT")
            v = 6
        }

        if (v < 7) {
            // v7: نوع الإقرار (سنوي فقط / شهري / شهري مبسط) — من شيت العملاء.
            db.execSQL("ALTER TABLE clients ADD COLUMN declaration TEXT")
            v = 7
        }

        if (v < 8) {
            // v8: تحضير المزامنة — معرّف موحّد ووقت تعديل لكل صف، وعلامة حذف للجداول
            // اللي كانت بتتحذف نهائي. مفيش عمود بيتشال ومفيش معرّف بيتغيّر.
            for (t in SYNC_TABLES) {
                db.execSQL("ALTER TABLE " + t + " ADD COLUMN uid TEXT")
                db.execSQL("ALTER TABLE " + t + " ADD COLUMN updated_at INTEGER NOT NULL DEFAULT 0")
                if (t != "templates" && t != "clients") {
                    db.execSQL("ALTER TABLE " + t + " ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
                }
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_" + t + "_uid ON " + t + "(uid)")
            }
            fillUids(db)
            v = 8
        }

        if (v < 9) {
            // v9: رقم التسجيل الضريبي على العميل نفسه — العميل ممكن يكون فرد من غير شركة.
            db.execSQL("ALTER TABLE clients ADD COLUMN tax_no TEXT")
            v = 9
        }

        if (v < 10) {
            // v10: باقي بيانات الممول اللي بترجع من استعلام البوابة، عشان كارت العميل
            // يبقى فيه النشاط والقطاع والموقف الضريبي ورقم الملف والمحافظة من غير كتابة.
            db.execSQL("ALTER TABLE clients ADD COLUMN activity TEXT")
            db.execSQL("ALTER TABLE clients ADD COLUMN tax_status TEXT")
            db.execSQL("ALTER TABLE clients ADD COLUMN tax_file_no TEXT")
            db.execSQL("ALTER TABLE clients ADD COLUMN sector TEXT")
            db.execSQL("ALTER TABLE clients ADD COLUMN governorate TEXT")
            v = 10
        }

        // مزامنة القوالب المدمجة مع إصدار الـseed الحالي (بتتخطى اللي المستخدم عدّله أو حذفه).
        syncBuiltinTemplates(db)
    }

    /**
     * بيملا المعرّف الموحّد لأي صف لسه من غيره (بيانات قديمة أو مسترجعة من نسخة احتياطية).
     * مفيش صف بيتلمس لو عنده معرّف، فتكرار التشغيل آمن.
     */
    private fun fillUids(db: SQLiteDatabase) {
        for (t in SYNC_TABLES) {
            val missing = ArrayList<Long>()
            try {
                db.rawQuery("SELECT id FROM " + t + " WHERE uid IS NULL OR uid = ''", null).use { c ->
                    while (c.moveToNext()) missing.add(c.getLong(0))
                }
            } catch (e: Exception) {
                continue
            }
            for (id in missing) {
                val cv = ContentValues()
                cv.put("uid", java.util.UUID.randomUUID().toString())
                db.update(t, cv, "id=?", arrayOf(id.toString()))
            }
        }
    }

    /** بيرجّع id الشعبة، وبينشئها لو مش موجودة. */
    private fun ensureDepartment(db: SQLiteDatabase, name: String): Long {
        if (name.isBlank()) return 0L
        db.rawQuery("SELECT id FROM departments WHERE name=?", arrayOf(name)).use {
            if (it.moveToFirst()) return it.getLong(0)
        }
        val order = db.rawQuery("SELECT IFNULL(MAX(sort_order),0)+1 FROM departments", null).use {
            if (it.moveToFirst()) it.getInt(0) else 1
        }
        return db.insert("departments", null, ContentValues().apply {
            put("name", name)
            put("sort_order", order)
        })
    }

    /**
     * مزامنة القوالب المدمجة مع إصدار الـseed الحالي.
     * القواعد: المدمج اللي المستخدم ملمسهوش بيتحدّث (نص + ترتيب)، اللي عدّله أو حذفه بيفضل زي ما هو،
     * والقوالب اللي أنشأها المستخدم من الصفر مبتتلمسش خالص.
     */
    /** إعادة مزامنة القوالب المدمجة بعد استرجاع نسخة احتياطية قديمة. */
    fun resyncBuiltinTemplates() {
        syncBuiltinTemplates(writableDatabase)
    }

    private fun syncBuiltinTemplates(db: SQLiteDatabase) {
        db.beginTransaction()
        try {
            // قوالب قديمة اترحّلت من غير مفتاح (اسمها اتغيّر) — بنحتفظ بعددها عشان
            // منضيفش نسخة مكرّرة من نفس القالب المدمج جنب النسخة القديمة.
            var legacyOrphans = 0
            db.rawQuery("SELECT COUNT(*) FROM templates WHERE seed_key LIKE 'legacy-%'", null).use {
                if (it.moveToFirst()) legacyOrphans = it.getInt(0)
            }

            for (t in Seed.templates) {
                var existingId = 0L
                var touched = false
                db.rawQuery(
                    "SELECT id, edited, deleted FROM templates WHERE seed_key=?",
                    arrayOf(t.key)
                ).use { c ->
                    if (c.moveToFirst()) {
                        existingId = c.getLong(0)
                        touched = c.getInt(1) == 1 || c.getInt(2) == 1
                    }
                }

                if (existingId != 0L && touched) {
                    // المستخدم عدّل أو حذف القالب المدمج ده — منلمسوش ومنرجّعوش.
                    continue
                }

                val deptId = ensureDepartment(db, t.department)

                val cv = ContentValues().apply {
                    put("category", t.category)
                    put("department_id", deptId)
                    put("name", t.name)
                    put("entity", t.entity)
                    put("notes", t.notes)
                    put("builtin", 1)
                    put("seed_key", t.key)
                    put("seed_version", SEED_VERSION)
                    put("mode", t.mode)
                }

                if (existingId == 0L && legacyOrphans > 0) {
                    // في قالب قديم مش متطابق: منضيفش نسخة جديدة، ومنلمسش القديم.
                    legacyOrphans--
                    continue
                }

                val tid = if (existingId != 0L) {
                    db.update("templates", cv, "id=?", arrayOf(existingId.toString()))
                    // خطوات المدمج بتتبدل بنسخة الـseed الجديدة (بترتيبها الصح)
                    db.delete("template_steps", "template_id=?", arrayOf(existingId.toString()))
                    existingId
                } else {
                    db.insert("templates", null, cv)
                }

                t.steps.forEachIndexed { i, st ->
                    db.insert("template_steps", null, ContentValues().apply {
                        put("template_id", tid)
                        put("title", st.first)
                        put("docs", st.second)
                        put("sort_order", i)
                    })
                }
            }
            // القوالب المدمجة القديمة اللي مش في الـseed الجديد: حذف ناعم.
            // تختفي من المكتبة، وبياناتها تفضل محفوظة، ومبتترجعش في أي ترقية جاية.
            val keys = Seed.templates.joinToString(",") { "'" + it.key + "'" }
            db.execSQL(
                "UPDATE templates SET deleted=1 WHERE builtin=1 AND edited=0 AND deleted=0 " +
                    "AND (seed_key IS NULL OR seed_key NOT IN (" + keys + "))"
            )
            db.execSQL("INSERT OR REPLACE INTO meta(key, value) VALUES('seed_version', '" + SEED_VERSION + "')")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        const val DB_VERSION = 10

        /** الجداول اللي بتتزامن: معرّف موحّد ووقت تعديل لكل صف، وعلامة حذف للجداول اللي كانت بتتحذف نهائي. */
        val SYNC_TABLES = listOf(
            "clients", "companies", "tasks", "steps", "step_actions", "expenses",
            "collections", "attachments", "templates", "template_steps"
        )

        /** إصدار بيانات القوالب المدمجة — زوّده كل مرة تتغيّر نصوص أو ترتيب القوالب في Seed.kt. */
        const val SEED_VERSION = 7
    }

    /**
     * تشفير الحقول الحساسة القديمة. بيتنفذ مع كل فتح لقاعدة البيانات، وبيتجاهل
     * أي قيمة متشفرة بالفعل (بادئتها `e1:`)، فلو العملية اتقطعت بتكمل في المرة الجاية.
     */
    private fun encryptSensitiveFields(db: SQLiteDatabase) {
        runCatching {
            db.rawQuery(
                "SELECT id, national_id, tax_no FROM clients WHERE " +
                    "(national_id IS NOT NULL AND national_id<>'' AND national_id NOT LIKE 'e1:%') OR " +
                    "(tax_no IS NOT NULL AND tax_no<>'' AND tax_no NOT LIKE 'e1:%')",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val nid = c.getString(1) ?: ""
                    val tax = c.getString(2) ?: ""
                    val cv = ContentValues().apply {
                        if (nid.isNotEmpty() && !Secure.isEncrypted(nid)) put("national_id", Secure.encrypt(nid))
                        if (tax.isNotEmpty() && !Secure.isEncrypted(tax)) put("tax_no", Secure.encrypt(tax))
                    }
                    if (cv.size() > 0) db.update("clients", cv, "id=?", arrayOf(id.toString()))
                }
            }
            db.rawQuery(
                "SELECT id, tax_no FROM companies WHERE tax_no IS NOT NULL AND tax_no<>'' AND tax_no NOT LIKE 'e1:%'",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val tax = c.getString(1) ?: ""
                    if (tax.isNotEmpty() && !Secure.isEncrypted(tax)) {
                        db.update(
                            "companies",
                            ContentValues().apply { put("tax_no", Secure.encrypt(tax)) },
                            "id=?", arrayOf(id.toString())
                        )
                    }
                }
            }
        }
    }
}
