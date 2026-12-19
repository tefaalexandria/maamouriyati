package com.maamouriyati.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.EtaApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** قراءة بيانات الممول من رد البوابة وتحويلها لكارت عميل كامل. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class EtaCardTest {

    private val json = """
    {
      "taxpayerID": "123456789",
      "registrationNumber": "700123456",
      "namePrimaryLang": "أحمد توفيق محمد",
      "nameSecondaryLang": "Ahmed Tawfik Mohamed",
      "businessTradeName": "مكتب المحاسب القانوني",
      "phoneNumber": "01001234567",
      "taxFileNumber": "987-654-321",
      "taxpayerStatusID": 1,
      "statusNamePrimaryLang": "Active",
      "statusSecondaryLang": "نشط",
      "taxpayerTypeID": 2,
      "typeNamePrimaryLang": "Individual",
      "typeSecondaryLang": "فردي",
      "sectorID": 5,
      "sectorNamePrimaryLang": "Services",
      "sectorNameSecondaryLang": "خدمات",
      "taxDistrict": { "taxDistrictID": 12, "namePrimaryLang": "Alexandria", "nameSecondaryLang": "مأمورية الإسكندرية" },
      "taxPayerBranches": [
        {
          "branchID": 1,
          "isMainBranch": true,
          "branchAddress": {
            "governorateNameSecondaryLang": "الإسكندرية",
            "addressNameSecondaryLang": "١٢ شارع سعد زغلول - محرم بك",
            "streetName2": "سعد زغلول",
            "buildingNumber": "12"
          }
        }
      ],
      "taxpayerActivities": [
        { "activityTypeNamePrimaryLang": "خدمات محاسبية", "activityTypeNameSecondaryLang": "Accounting services" }
      ]
    }
    """.trimIndent()

    @Test
    fun cardCarriesEveryFieldThePortalReturns() {
        val c = EtaApi.card(json)
        assertEquals("أحمد توفيق محمد", c.displayName)
        assertEquals("700123456", c.registrationNumber)
        assertEquals("01001234567", c.phone)
        assertEquals("مأمورية الإسكندرية", c.taxOffice)
        assertEquals("فردي", c.taxpayerType)
        assertEquals("خدمات", c.sector)
        assertEquals("نشط", c.status)
        assertEquals("987-654-321", c.taxFileNumber)
        assertEquals("الإسكندرية", c.governorate)
        assertEquals("١٢ شارع سعد زغلول - محرم بك", c.address)
        assertEquals("خدمات محاسبية", c.activity)
    }

    @Test
    fun missingFieldsStayEmpty() {
        val c = EtaApi.card("""{"registrationNumber":"1","nameSecondaryLang":"Only English"}""")
        assertEquals("Only English", c.displayName)
        assertEquals("", c.taxOffice)
        assertEquals("", c.governorate)
        assertEquals("", c.activity)
        assertEquals("", c.taxFileNumber)
    }

    @Test
    fun brokenJsonNeverThrows() {
        val c = EtaApi.card("not json")
        assertEquals("", c.displayName)
        assertTrue(c.taxOffice.isBlank())
    }

    @Test
    fun englishNamesAreTheFallback() {
        val c = EtaApi.card("""{"namePrimaryLang":"","nameSecondaryLang":"English Name"}""")
        assertEquals("English Name", c.displayName)
    }
}
