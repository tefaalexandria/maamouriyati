package com.maamouriyati.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maamouriyati.app.data.Client
import com.maamouriyati.app.data.Company
import com.maamouriyati.app.data.Repo
import com.maamouriyati.app.data.Secure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * تشفير الحقول الحساسة: الرقم القومي والرقم الضريبي.
 * بيتأكد إن اللي في القاعدة مش نص صريح، وإن القيمة بترجع زي ما هي للمستخدم.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class SecureFieldsTest {

    private lateinit var ctx: Context
    private lateinit var repo: Repo

    @Before
    fun setUp() {
        Secure.useSoftwareKeyForTests()
        ctx = ApplicationProvider.getApplicationContext()
        ctx.deleteDatabase("maamouriyati.db")
        repo = Repo(ctx)
    }

    @Test
    fun nationalIdAndTaxNoAreEncryptedAtRestAndReadableInTheApp() {
        val id = repo.saveClient(
            Client(
                name = "عميل تجريبي",
                nationalId = "29001011201234",
                taxNo = "123-456-789"
            )
        )

        val stored = repo.db.rawQuery(
            "SELECT national_id, tax_no FROM clients WHERE id=?", arrayOf(id.toString())
        ).use { c ->
            assertTrue(c.moveToFirst())
            c.getString(0) to c.getString(1)
        }
        assertTrue("الرقم القومي لازم يكون مشفر", stored.first.startsWith(Secure.PREFIX))
        assertTrue("الرقم الضريبي لازم يكون مشفر", stored.second.startsWith(Secure.PREFIX))
        assertNotEquals("29001011201234", stored.first)

        val back = repo.client(id)!!
        assertEquals("29001011201234", back.nationalId)
        assertEquals("123-456-789", back.taxNo)
    }

    @Test
    fun companyTaxNoIsEncryptedAndSearchStillFindsTheClient() {
        val clientId = repo.saveClient(Client(name = "شركة تجريبية", nationalId = "29901011209999"))
        repo.saveCompany(Company(clientId = clientId, name = "شركة النور", taxNo = "555-111-222"))

        val raw = repo.db.rawQuery(
            "SELECT tax_no FROM companies WHERE client_id=?", arrayOf(clientId.toString())
        ).use { c -> assertTrue(c.moveToFirst()); c.getString(0) }
        assertTrue(raw.startsWith(Secure.PREFIX))

        val hits = repo.search("29901011209999")
        assertTrue("البحث بالرقم القومي لازم يلاقي العميل", hits.any { it.title == "شركة تجريبية" })

        val byTax = repo.search("555-111-222")
        assertTrue("البحث بالرقم الضريبي لازم يلاقي الشركة", byTax.any { it.title == "شركة النور" })
    }

    @Test
    fun emptyValuesStayEmptyAndLegacyPlaintextIsMigrated() {
        val id = repo.saveClient(Client(name = "بدون أرقام"))
        val stored = repo.db.rawQuery(
            "SELECT national_id, tax_no FROM clients WHERE id=?", arrayOf(id.toString())
        ).use { c -> assertTrue(c.moveToFirst()); (c.getString(0) ?: "") to (c.getString(1) ?: "") }
        assertEquals("" to "", stored)

        // صف قديم بنص صريح: لازم يتشفّر عند فتح القاعدة
        repo.db.execSQL(
            "UPDATE clients SET national_id='28801011201111' WHERE id=?", arrayOf<Any>(id)
        )
        repo.db.close()
        val repo2 = Repo(ctx) // فتح جديد = تشغيل الترقية
        val migrated = repo2.db.rawQuery(
            "SELECT national_id FROM clients WHERE id=?", arrayOf(id.toString())
        ).use { c -> assertTrue(c.moveToFirst()); c.getString(0) }
        assertTrue("الصف القديم لازم يتشفّر", migrated.startsWith(Secure.PREFIX))
        assertEquals("28801011201111", repo2.client(id)!!.nationalId)
    }
}
