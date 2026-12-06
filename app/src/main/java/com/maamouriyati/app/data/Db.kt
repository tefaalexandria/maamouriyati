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
        db.execSQL("CREATE TABLE clients(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, phone TEXT, national_id TEXT, address TEXT, email TEXT, type TEXT, notes TEXT, created_at INTEGER, deleted_at INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE companies(id INTEGER PRIMARY KEY AUTOINCREMENT, client_id INTEGER NOT NULL REFERENCES clients(id) ON DELETE CASCADE, name TEXT NOT NULL, legal_form TEXT, activity TEXT, crn TEXT, tax_no TEXT, address TEXT, founded_at TEXT, contact TEXT, notes TEXT)")
        db.execSQL("CREATE TABLE tasks(id INTEGER PRIMARY KEY AUTOINCREMENT, client_id INTEGER NOT NULL REFERENCES clients(id) ON DELETE CASCADE, company_id INTEGER REFERENCES companies(id) ON DELETE SET NULL, title TEXT NOT NULL, type TEXT, entity TEXT, start_date TEXT, due_date TEXT, assignee TEXT, status TEXT, priority TEXT, description TEXT, notes TEXT, created_at INTEGER)")
        db.execSQL("CREATE TABLE steps(id INTEGER PRIMARY KEY AUTOINCREMENT, task_id INTEGER NOT NULL REFERENCES tasks(id) ON DELETE CASCADE, title TEXT NOT NULL, description TEXT, date TEXT, time TEXT, status TEXT, place_name TEXT, lat TEXT, lng TEXT, maps_url TEXT, employee_name TEXT, employee_phone TEXT, required_docs TEXT, submitted_docs TEXT, notes TEXT, sort_order INTEGER, skip_reason TEXT, remind_at INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE step_actions(id INTEGER PRIMARY KEY AUTOINCREMENT, step_id INTEGER NOT NULL REFERENCES steps(id) ON DELETE CASCADE, kind TEXT, title TEXT, date TEXT, notes TEXT, done INTEGER)")
        db.execSQL("CREATE TABLE expenses(id INTEGER PRIMARY KEY AUTOINCREMENT, task_id INTEGER NOT NULL REFERENCES tasks(id) ON DELETE CASCADE, step_id INTEGER REFERENCES steps(id) ON DELETE CASCADE, name TEXT, category TEXT, amount_piastres INTEGER NOT NULL DEFAULT 0, date TEXT, method TEXT, payer TEXT, paid INTEGER NOT NULL DEFAULT 1, notes TEXT)")
        db.execSQL("CREATE TABLE collections(id INTEGER PRIMARY KEY AUTOINCREMENT, task_id INTEGER NOT NULL REFERENCES tasks(id) ON DELETE CASCADE, title TEXT, amount_piastres INTEGER NOT NULL DEFAULT 0, date TEXT, notes TEXT)")
        db.execSQL("CREATE TABLE templates(id INTEGER PRIMARY KEY AUTOINCREMENT, category TEXT, name TEXT, entity TEXT, notes TEXT)")
        db.execSQL("CREATE TABLE template_steps(id INTEGER PRIMARY KEY AUTOINCREMENT, template_id INTEGER NOT NULL REFERENCES templates(id) ON DELETE CASCADE, title TEXT, docs TEXT, sort_order INTEGER)")
        db.execSQL("CREATE TABLE attachments(id INTEGER PRIMARY KEY AUTOINCREMENT, step_id INTEGER NOT NULL REFERENCES steps(id) ON DELETE CASCADE, path TEXT NOT NULL, name TEXT, mime TEXT, created_at INTEGER)")

        db.execSQL("CREATE INDEX idx_companies_client ON companies(client_id)")
        db.execSQL("CREATE INDEX idx_tasks_client ON tasks(client_id)")
        db.execSQL("CREATE INDEX idx_tasks_company ON tasks(company_id)")
        db.execSQL("CREATE INDEX idx_steps_task ON steps(task_id)")
        db.execSQL("CREATE INDEX idx_actions_step ON step_actions(step_id)")
        db.execSQL("CREATE INDEX idx_exp_task ON expenses(task_id)")
        db.execSQL("CREATE INDEX idx_exp_step ON expenses(step_id)")
        db.execSQL("CREATE INDEX idx_col_task ON collections(task_id)")
        db.execSQL("CREATE INDEX idx_tpl_steps ON template_steps(template_id)")
        db.execSQL("CREATE INDEX idx_att_step ON attachments(step_id)")
        db.execSQL("CREATE INDEX idx_steps_remind ON steps(remind_at)")

        seedTemplates(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // ترحيلات تدريجية: كل خطوة ترحيل هنا تُطبّق بالترتيب. لا حذف تدميري.
        var v = oldVersion
        if (v < 1) v = 1
        // مثال مستقبلي:
        // if (v == 1) { db.execSQL("ALTER TABLE ..."); v = 2 }
    }

    private fun seedTemplates(db: SQLiteDatabase) {
        for (t in Seed.templates) {
            val cv = ContentValues()
            cv.put("category", t.category)
            cv.put("name", t.name)
            cv.put("entity", t.entity)
            cv.put("notes", t.notes)
            val tid = db.insert("templates", null, cv)
            t.steps.forEachIndexed { i, s ->
                val sv = ContentValues()
                sv.put("template_id", tid)
                sv.put("title", s.first)
                sv.put("docs", s.second)
                sv.put("sort_order", i)
                db.insert("template_steps", null, sv)
            }
        }
    }

    companion object {
        const val DB_VERSION = 1
    }
}
