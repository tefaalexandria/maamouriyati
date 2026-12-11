package com.maamouriyati.app.data

/**
 * قراءة قائمة حسابات بوابة الضرائب من شيت إكسل أو CSV.
 * الأعمدة: اسم المستخدم، كلمة المرور، الاسم (الاسم اختياري).
 * لو العناوين مش واضحة بنمشي بالترتيب: الأول يوزر، التاني باسورد، التالت اسم.
 */
object EtaAccounts {

    data class Result(val accounts: List<EtaAccount>, val skipped: Int, val usedHeader: Boolean)

    private fun has(h: String, vararg keys: String): Boolean {
        val n = h.trim().lowercase()
        return keys.any { n.contains(it) }
    }

    fun parse(rows: List<List<String>>, hasHeader: Boolean): Result {
        val clean = rows.filter { r -> r.any { it.isNotBlank() } }
        if (clean.isEmpty()) return Result(emptyList(), 0, false)

        var userCol = -1
        var passCol = -1
        var nameCol = -1
        var header = hasHeader
        if (hasHeader) {
            val h = clean.first()
            h.forEachIndexed { i, cell ->
                if (userCol < 0 && has(cell, "اسم المستخدم", "المستخدم", "يوزر", "user", "login")) userCol = i
                else if (passCol < 0 && has(cell, "كلمة المرور", "كلمه المرور", "باسورد", "المرور", "pass")) passCol = i
                else if (nameCol < 0 && has(cell, "الاسم", "الممول", "name", "taxpayer")) nameCol = i
            }
            // لو ملقيناش اليوزر والباسورد في العناوين، الشيت غالبًا من غير عناوين
            if (userCol < 0 || passCol < 0) {
                header = false
                userCol = 0
                passCol = 1
                nameCol = 2
            }
        } else {
            userCol = 0
            passCol = 1
            nameCol = 2
        }

        val data = if (header) clean.drop(1) else clean
        val out = ArrayList<EtaAccount>()
        var skipped = 0
        for (r in data) {
            val u = r.getOrNull(userCol)?.trim().orEmpty()
            val p = r.getOrNull(passCol)?.trim().orEmpty()
            val n = if (nameCol >= 0) r.getOrNull(nameCol)?.trim().orEmpty() else ""
            if (u.isBlank() || p.isBlank()) {
                skipped++
                continue
            }
            out.add(EtaAccount(u, p, n))
        }
        return Result(out, skipped, header)
    }
}
