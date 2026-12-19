package com.maamouriyati.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * بيانات الممول من API بوابة الفاتورة الإلكترونية.
 * المسار: GET /api/v1/taxpayers/core/{rin} بالتوكن اللي رجع من الدخول.
 *
 * الرد JSON وفيه كل حاجة: الاسم، رقم التسجيل، الحالة، نوع الممول، القطاع،
 * المأمورية (taxDistrict)، الفروع وعناوينها (taxPayerBranches[].branchAddress)،
 * والأنشطة (taxpayerActivities). بنعرض كل حقل رجع — المعروف ليه اسم عربي،
 * وأي حقل تاني بيتعرض باسمه زي ما هو.
 */
object EtaApi {

    /** حقول المستوى الأول. */
    private val LEAF = mapOf(
        "taxpayerID" to "معرف الممول",
        "registrationNumber" to "رقم التسجيل",
        "namePrimaryLang" to "الاسم (عربي)",
        "nameSecondaryLang" to "الاسم (إنجليزي)",
        "phoneNumber" to "التليفون",
        "nationality" to "الجنسية",
        "isVATEnabled" to "مسجل في القيمة المضافة",
        "hasDigitalProfile" to "له ملف رقمي",
        "operationStartDate" to "تاريخ بدء النشاط",
        "operationEndDate" to "تاريخ انتهاء النشاط",
        "taxFileNumber" to "رقم الملف الضريبي",
        "businessTradeName" to "الاسم التجاري",
        "taxpayerStatusID" to "كود الحالة",
        "statusNamePrimaryLang" to "الحالة (إنجليزي)",
        "statusSecondaryLang" to "الحالة",
        "taxpayerTypeID" to "كود نوع الممول",
        "typeNamePrimaryLang" to "نوع الممول (إنجليزي)",
        "typeSecondaryLang" to "نوع الممول",
        "sectorID" to "كود القطاع",
        "sectorNamePrimaryLang" to "القطاع (إنجليزي)",
        "sectorNameSecondaryLang" to "القطاع",
        "isActive" to "نشط",
        "taxDistrict" to "المأمورية",
        "taxPayerBranches" to "فرع",
        "taxpayerActivities" to "نشاط",
        "branchAddress" to "العنوان",
        "branchID" to "كود الفرع",
        "branchNumber" to "رقم الفرع",
        "isMainBranch" to "الفرع الرئيسي",
        "branchStartDate" to "تاريخ بدء الفرع",
        "branchCeaseDate" to "تاريخ إيقاف الفرع",
        "governorateId" to "كود المحافظة",
        "governorateNamePrimaryLang" to "المحافظة (إنجليزي)",
        "governorateNameSecondaryLang" to "المحافظة",
        "countryNameSecondaryLang" to "الدولة",
        "addressId" to "كود العنوان",
        "addressNameSecondaryLang" to "العنوان",
        "buildingNumber" to "رقم المبنى",
        "postalCode" to "الرمز البريدي",
        "flatNo" to "رقم الشقة",
        "floorNo" to "الدور",
        "landmark" to "علامة مميزة",
        "streetName2" to "الشارع",
        "taxpayerActivityId" to "كود نشاط الممول",
        "isPrimeActivity" to "النشاط الأساسي",
        "fromDate" to "من تاريخ",
        "toDate" to "إلى تاريخ",
        "activityTypeID" to "كود نوع النشاط",
        "activityTypeCode" to "كود النشاط",
        "activityTypeNamePrimaryLang" to "النشاط",
        "activityTypeNameSecondaryLang" to "النشاط (إنجليزي)",
        "activityLevel" to "مستوى النشاط",
        "parentActivityType" to "النشاط الأب",
        "taxDistrictID" to "كود المأمورية",
        "namePrimaryLang" to "الاسم (عربي)",
        "nameSecondaryLang" to "الاسم (إنجليزي)"
    )

    /** أسماء الحاويات اللي بنستخدمها كبادئة للحقول اللي جواها. */
    private val CONTAINER = setOf(
        "taxDistrict", "taxPayerBranches", "taxpayerActivities", "branchAddress"
    )

    /** الحقول اللي بتتسمى باسم الحاوية بدل ما نكرر «الاسم / العنوان». */
    private val NAMEY = setOf(
        "namePrimaryLang", "nameSecondaryLang", "addressNamePrimaryLang", "addressNameSecondaryLang",
        "activityTypeNamePrimaryLang", "activityTypeNameSecondaryLang", "governorateNameSecondaryLang",
        "governorateNamePrimaryLang"
    )

    fun label(key: String): String = LEAF[key] ?: key


    /**
     * بيانات الممول اللي بتتحوّل لكارت عميل مباشرة.
     * بنقراها من نفس JSON البوابة بمفاتيحها المعروفة، مش من أسماء الحقول المعروضة
     * (الأسماء دي بتتجمّع وبتتغيّر مع الترجمة، فمكانش ينفع نعتمد عليها في الحفظ).
     */
    data class TaxpayerCard(
        val name: String = "",
        val nameEn: String = "",
        val tradeName: String = "",
        val registrationNumber: String = "",
        val phone: String = "",
        val taxOffice: String = "",
        val taxpayerType: String = "",
        val sector: String = "",
        val status: String = "",
        val taxFileNumber: String = "",
        val governorate: String = "",
        val address: String = "",
        val activity: String = ""
    ) {
        /** الاسم اللي بيتحط في كارت العميل. */
        val displayName: String get() = name.ifBlank { nameEn }
    }

    /** نتيجة الاستعلام كاملة: JSON الخام + الحقول المعروضة. */
    data class Taxpayer(val json: String, val fields: List<EtaPortal.Field>)

    fun taxpayer(rin: String, token: EtaIdentity.Token): EtaPortal.Result<Taxpayer> {
        val path = "/api/v1/taxpayers/core/" + URLEncoder.encode(rin, "UTF-8")
        return when (val res = EtaIdentity.apiGet(path, token)) {
            is EtaPortal.Result.Ok -> {
                val fields = flatten(res.value)
                if (fields.isEmpty()) EtaPortal.Result.Failed("empty")
                else EtaPortal.Result.Ok(Taxpayer(res.value, fields))
            }
            is EtaPortal.Result.Failed -> res
            EtaPortal.Result.NoNetwork -> EtaPortal.Result.NoNetwork
        }
    }

    /** بيحوّل JSON الممول لكارت جاهز للعميل. أي حقل مش موجود بيرجع فاضي. */
    fun card(json: String): TaxpayerCard {
        val o = try {
            JSONObject(json.trim())
        } catch (e: Exception) {
            return TaxpayerCard()
        }
        val branch = firstObject(o.optJSONArray("taxPayerBranches"))
        val addr = branch?.optJSONObject("branchAddress")
        val activity = firstObject(o.optJSONArray("taxpayerActivities"))
        val district = o.opt("taxDistrict")
        return TaxpayerCard(
            name = text(o, "namePrimaryLang"),
            nameEn = text(o, "nameSecondaryLang"),
            tradeName = text(o, "businessTradeName"),
            registrationNumber = text(o, "registrationNumber"),
            phone = text(o, "phoneNumber"),
            taxOffice = when (district) {
                is JSONObject -> pick(district, "nameSecondaryLang", "namePrimaryLang")
                is String -> district.trim()
                else -> ""
            },
            taxpayerType = pick(o, "typeSecondaryLang", "typeNamePrimaryLang"),
            sector = pick(o, "sectorNameSecondaryLang", "sectorNamePrimaryLang"),
            status = pick(o, "statusSecondaryLang", "statusNamePrimaryLang"),
            taxFileNumber = text(o, "taxFileNumber"),
            governorate = pick(addr, "governorateNameSecondaryLang", "governorateNamePrimaryLang"),
            address = addressLine(addr),
            activity = pick(activity, "activityTypeNamePrimaryLang", "activityTypeNameSecondaryLang")
        )
    }

    private fun firstObject(arr: JSONArray?): JSONObject? =
        if (arr != null && arr.length() > 0) arr.optJSONObject(0) else null

    private fun text(o: JSONObject?, key: String): String {
        if (o == null) return ""
        val raw = o.opt(key) ?: return ""
        val s = raw.toString().trim()
        return if (s == "null") "" else s
    }

    private fun pick(o: JSONObject?, vararg keys: String): String {
        for (k in keys) {
            val v = text(o, k)
            if (v.isNotBlank()) return v
        }
        return ""
    }

    private fun addressLine(addr: JSONObject?): String {
        val full = pick(addr, "addressNameSecondaryLang", "addressNamePrimaryLang")
        if (full.isNotBlank()) return full
        return listOf(text(addr, "streetName2"), text(addr, "buildingNumber"))
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" - ")
    }

    /** بيجيب بيانات الممول بالرقم من API البوابة. */
    fun taxpayerFields(rin: String, token: EtaIdentity.Token): EtaPortal.Result<List<EtaPortal.Field>> {
        val path = "/api/v1/taxpayers/core/" + URLEncoder.encode(rin, "UTF-8")
        return when (val res = EtaIdentity.apiGet(path, token)) {
            is EtaPortal.Result.Ok -> {
                val fields = flatten(res.value)
                if (fields.isEmpty()) EtaPortal.Result.Failed("empty") else EtaPortal.Result.Ok(fields)
            }
            is EtaPortal.Result.Failed -> res
            EtaPortal.Result.NoNetwork -> EtaPortal.Result.NoNetwork
        }
    }

    /** بيحوّل أي JSON لأزواج (اسم الحقل، قيمته) — بيمشي جوه الكائنات والمصفوفات. */
    fun flatten(json: String): List<EtaPortal.Field> {
        val out = ArrayList<EtaPortal.Field>()
        val trimmed = json.trim()
        when {
            trimmed.startsWith("{") -> walkObject(JSONObject(trimmed), out, "")
            trimmed.startsWith("[") -> walkArray(JSONArray(trimmed), out, "")
            else -> return emptyList()
        }
        return out
    }

    private fun walkObject(obj: JSONObject, out: MutableList<EtaPortal.Field>, prefix: String) {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            when (val v = obj.opt(k)) {
                is JSONObject -> {
                    val p = if (k in CONTAINER) prefix + label(k) + " / " else prefix
                    walkObject(v, out, p)
                }
                is JSONArray -> {
                    val p = if (k in CONTAINER) prefix + label(k) + " " else prefix
                    walkArray(v, out, p)
                }
                else -> addScalar(out, prefix, k, v)
            }
        }
    }

    private fun walkArray(arr: JSONArray, out: MutableList<EtaPortal.Field>, prefix: String) {
        for (i in 0 until arr.length()) {
            when (val v = arr.opt(i)) {
                is JSONObject -> walkObject(v, out, prefix)
                is JSONArray -> walkArray(v, out, prefix)
                else -> addScalar(out, prefix, "", v)
            }
        }
    }

    private fun addScalar(out: MutableList<EtaPortal.Field>, prefix: String, key: String, v: Any?) {
        if (v == null || v == JSONObject.NULL) return
        val text = when (v) {
            is Boolean -> if (v) "نعم" else "لا"
            is Double -> if (v == Math.floor(v) && !v.isInfinite()) v.toLong().toString() else v.toString()
            else -> v.toString()
        }.trim()
        if (text.isBlank() || text == "null") return
        val cleanPrefix = prefix.trim().trimEnd('/').trim()
        val name = when {
            key.isBlank() -> cleanPrefix
            cleanPrefix.isNotBlank() && key in NAMEY && cleanPrefix.isNotBlank() -> cleanPrefix
            cleanPrefix.isNotBlank() -> cleanPrefix + " / " + label(key)
            else -> label(key)
        }.trim()
        if (name.isBlank()) return
        if (out.any { it.label == name && it.value == text }) return
        out.add(EtaPortal.Field(name, text))
    }
}
