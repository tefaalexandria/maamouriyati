package com.maamouriyati.app.data

/** القيم المقبولة بالحرف في شيت العملاء. أي قيمة تانية بتتساب فاضية مش بتتخمّن. */
val TAXPAYER_TYPES = listOf("فرد", "شركة")
val DECLARATION_TYPES = listOf("سنوي فقط", "شهري", "شهري مبسط")

/**
 * استيراد بيانات العملاء من شيت Excel.
 * الحقول اللي بنستوردها بس: اسم العميل، اسم الشركة، رقم التسجيل، التليفون، العنوان، المأمورية.
 * الاستيراد بيمشي بالاسم: العميل الموجود بيتكمّل اللي ناقص فيه بس، ومفيش أي كتابة فوق بيانات موجودة.
 */
enum class ImportField(val label: String) {
    NAME("اسم العميل"),
    COMPANY("اسم الشركة"),
    TAX_NO("رقم التسجيل (الرقم الضريبي)"),
    CRN("رقم التسجيل (السجل التجاري)"),
    PHONE("رقم التليفون"),
    ADDRESS("العنوان"),
    MANDATE("المأمورية"),
    TYPE("نوع الممول"),
    DECLARATION("نوع الإقرار");

    /** أول حقل مطلوب في الشيت. */
    val required: Boolean get() = this == NAME
}

/** نتيجة الاستيراد — نفس الأرقام بتتحسب قبل التنفيذ (معاينة) وبعده. */
data class ImportSummary(
    val rows: Int = 0,
    val skipped: Int = 0,
    val newClients: Int = 0,
    val updatedClients: Int = 0,
    val newCompanies: Int = 0,
    val updatedCompanies: Int = 0,
    val regNoWithoutCompany: Int = 0
) {
    val changed: Boolean get() = newClients + updatedClients + newCompanies + updatedCompanies > 0
}

object ClientImport {

    /** بيرجّع القيمة لو مطابقة بالحرف لقيمة من القايمة، وإلا فاضي. */
    fun pick(value: String, allowed: List<String>): String {
        val v = value.trim()
        return if (allowed.contains(v)) v else ""
    }

    /** توحيد الاسم للمقارنة: مسافات، تشكيل، همزات، وألف/ياء في آخر الاسم. */
    fun norm(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw) {
            when (ch) {
                '\u064B', '\u064C', '\u064D', '\u064E', '\u064F', '\u0650', '\u0651', '\u0652', '\u0640' -> {}
                '\u0623', '\u0625', '\u0622', '\u0671' -> sb.append('\u0627')
                '\u0649' -> sb.append('\u064A')
                '\u0629' -> sb.append('\u0647')
                else -> sb.append(ch)
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim().lowercase()
    }

    private fun has(h: String, vararg keys: String): Boolean {
        val n = norm(h)
        return keys.any { n.contains(norm(it)) }
    }

    /**
     * تخمين ربط الأعمدة بالحقول من عناوين الشيت.
     * الترتيب مهم: «اسم الشركة» قبل «الاسم»، و«السجل التجاري» قبل «رقم التسجيل».
     */
    fun guess(headers: List<String>): Map<ImportField, Int> {
        val out = LinkedHashMap<ImportField, Int>()
        val taken = HashSet<Int>()
        fun assign(field: ImportField, test: (String) -> Boolean) {
            if (out.containsKey(field)) return
            val idx = headers.indices.firstOrNull { !taken.contains(it) && test(headers[it]) } ?: return
            out[field] = idx
            taken.add(idx)
        }
        assign(ImportField.DECLARATION) { has(it, "إقرار", "اقرار", "declaration") }
        assign(ImportField.TYPE) { has(it, "ممول", "taxpayer") }
        assign(ImportField.MANDATE) { has(it, "مأمورية", "مأموريه", "مامورية", "mandate", "tax office") }
        assign(ImportField.COMPANY) { has(it, "شركة", "شركه", "company", "firm") }
        assign(ImportField.CRN) { has(it, "سجل", "crn", "commercial") }
        assign(ImportField.TAX_NO) { has(it, "ضريب", "tax") }
        assign(ImportField.TAX_NO) { has(it, "تسجيل", "registration", "reg no", "reg.") }
        assign(ImportField.PHONE) { has(it, "تليفون", "تليفونات", "هاتف", "موبايل", "جوال", "phone", "mobile", "tel") }
        assign(ImportField.ADDRESS) { has(it, "عنوان", "address") }
        assign(ImportField.NAME) { has(it, "اسم", "عميل", "client", "name") }
        return out
    }

    /** عناوين الأعمدة للعرض في القوائم المنسدلة. */
    fun columnLabels(headers: List<String>, hasHeader: Boolean): List<String> {
        val seen = HashMap<String, Int>()
        return headers.mapIndexed { i, h ->
            val base = if (hasHeader && h.isNotBlank()) h.trim() else "عمود ${i + 1}"
            val n = (seen[base] ?: 0) + 1
            seen[base] = n
            if (n == 1) base else "$base ($n)"
        }
    }

    fun rowsFrom(sheet: List<List<String>>, hasHeader: Boolean, mapping: Map<ImportField, Int>): List<Map<ImportField, String>> {
        val data = if (hasHeader) sheet.drop(1) else sheet
        return data.map { row ->
            val m = LinkedHashMap<ImportField, String>()
            for (f in ImportField.values()) {
                val idx = mapping[f] ?: continue
                m[f] = row.getOrNull(idx)?.trim().orEmpty()
            }
            m
        }
    }

    /**
     * بيمشي على الصفوف ويضيف/يكمّل العملاء والشركات.
     * dryRun = معاينة بس من غير أي كتابة في القاعدة.
     */
    fun run(repo: Repo, rows: List<Map<ImportField, String>>, dryRun: Boolean): ImportSummary {
        var newClients = 0
        var updatedClients = 0
        var newCompanies = 0
        var updatedCompanies = 0
        var skipped = 0
        var regNoOnly = 0

        val clients = HashMap<String, Client>()
        for (c in repo.clients()) clients[norm(c.name)] = c
        val companies = HashMap<String, Company>()
        for (co in repo.allCompanies()) companies[co.clientId.toString() + "|" + norm(co.name)] = co

        var fakeId = -1L

        for (row in rows) {
            val name = row[ImportField.NAME]?.trim().orEmpty()
            if (name.isBlank()) {
                skipped++
                continue
            }
            val phone = row[ImportField.PHONE]?.trim().orEmpty()
            val address = row[ImportField.ADDRESS]?.trim().orEmpty()
            val mandate = row[ImportField.MANDATE]?.trim().orEmpty()
            val taxpayer = pick(row[ImportField.TYPE].orEmpty(), TAXPAYER_TYPES)
            val declaration = pick(row[ImportField.DECLARATION].orEmpty(), DECLARATION_TYPES)
            val key = norm(name)

            val client = clients[key]
            val clientId: Long
            if (client == null) {
                val fresh = Client(
                    name = name, phone = phone, address = address, mandate = mandate,
                    type = taxpayer, declaration = declaration
                )
                clientId = if (dryRun) fakeId-- else repo.saveClient(fresh)
                clients[key] = fresh.copy(id = clientId)
                newClients++
            } else {
                var updated = client
                if (updated.phone.isBlank() && phone.isNotBlank()) updated = updated.copy(phone = phone)
                if (updated.address.isBlank() && address.isNotBlank()) updated = updated.copy(address = address)
                if (updated.mandate.isBlank() && mandate.isNotBlank()) updated = updated.copy(mandate = mandate)
                if (updated.type.isBlank() && taxpayer.isNotBlank()) updated = updated.copy(type = taxpayer)
                if (updated.declaration.isBlank() && declaration.isNotBlank()) updated = updated.copy(declaration = declaration)
                if (updated != client) {
                    if (!dryRun) repo.saveClient(updated)
                    clients[key] = updated
                    updatedClients++
                }
                clientId = client.id
            }

            val companyName = row[ImportField.COMPANY]?.trim().orEmpty()
            val taxNo = row[ImportField.TAX_NO]?.trim().orEmpty()
            val crn = row[ImportField.CRN]?.trim().orEmpty()
            // رقم التسجيل بيتحفظ على العميل نفسه كمان، مش على الشركة بس
            if (taxNo.isNotBlank()) {
                val current = clients[key]
                if (current != null && current.taxNo.isBlank()) {
                    val withTax = current.copy(taxNo = taxNo)
                    if (!dryRun) repo.saveClient(withTax)
                    clients[key] = withTax
                }
            }
            if (companyName.isBlank()) {
                if (taxNo.isNotBlank() || crn.isNotBlank()) regNoOnly++
                continue
            }
            val ckey = clientId.toString() + "|" + norm(companyName)
            val existing = companies[ckey]
            if (existing == null) {
                val fresh = Company(clientId = clientId, name = companyName, taxNo = taxNo, crn = crn)
                val id = if (dryRun) fakeId-- else repo.saveCompany(fresh)
                companies[ckey] = fresh.copy(id = id)
                newCompanies++
            } else {
                var updated = existing
                if (updated.taxNo.isBlank() && taxNo.isNotBlank()) updated = updated.copy(taxNo = taxNo)
                if (updated.crn.isBlank() && crn.isNotBlank()) updated = updated.copy(crn = crn)
                if (updated != existing) {
                    if (!dryRun) repo.saveCompany(updated)
                    companies[ckey] = updated
                    updatedCompanies++
                }
            }
        }

        return ImportSummary(
            rows = rows.size,
            skipped = skipped,
            newClients = newClients,
            updatedClients = updatedClients,
            newCompanies = newCompanies,
            updatedCompanies = updatedCompanies,
            regNoWithoutCompany = regNoOnly
        )
    }
}
