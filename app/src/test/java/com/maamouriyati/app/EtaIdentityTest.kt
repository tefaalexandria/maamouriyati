package com.maamouriyati.app

import com.maamouriyati.app.data.EtaIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** فلو الدخول على id.eta.gov.eg: بناء اللينك، قراءة صفحة الدخول، وقراءة التوكنز. */
class EtaIdentityTest {

    @Test
    fun authorizeUrlCarriesThePortalClientAndScope() {
        val url = EtaIdentity.authorizeUrl("st1", "no1")
        assertTrue(url.startsWith("https://id.eta.gov.eg/connect/authorize?"))
        assertTrue(url.contains("client_id=9A029E3B-7403-4B25-8850-AB67E1FD92AB"))
        assertTrue(url.contains("redirect_uri=https%3A%2F%2Finvoicing.eta.gov.eg%2Flogin"))
        assertTrue(url.contains("response_type=id_token+token"))
        assertTrue(url.contains("scope=openid+profile+publicportals.bff.api"))
        assertTrue(url.contains("state=st1"))
        assertTrue(url.contains("nonce=no1"))
    }

    @Test
    fun readsTokensFromTheRedirectFragment() {
        val loc = "https://invoicing.eta.gov.eg/login#id_token=abc.def.ghi&access_token=xyz123" +
            "&token_type=Bearer&expires_in=3600&scope=openid%20profile&state=st1"
        val t = EtaIdentity.parseTokens(loc)
        assertNotNull(t)
        assertEquals("xyz123", t!!.accessToken)
        assertEquals("abc.def.ghi", t.idToken)
        assertEquals(3600, t.expiresIn)
        assertEquals("Bearer", t.tokenType)
    }

    @Test
    fun rejectsLinksWithoutAccessToken() {
        assertNull(EtaIdentity.parseTokens("https://invoicing.eta.gov.eg/login#id_token=abc&state=st1"))
        assertNull(EtaIdentity.parseTokens(""))
        assertNull(EtaIdentity.parseTokens("https://id.eta.gov.eg/"))
    }

    @Test
    fun readsTheLoginForm() {
        val html = """
            <form class="form" action="" method="post">
              <input name="ReturnUrl" type="hidden" value="/connect/authorize/callback?client_id=X" />
              <input name="DeviceId" type="hidden" value="" />
              <input name="Username" type="email" />
              <input name="Password" type="password" />
              <input name="__RequestVerificationToken" type="hidden" value="CfDJ8-token" />
            </form>
        """.trimIndent()
        val page = EtaIdentity.parseLoginPage(html)
        assertNotNull(page)
        assertEquals("CfDJ8-token", page!!.requestToken)
        assertEquals("/connect/authorize/callback?client_id=X", page.returnUrl)
    }

    @Test
    fun unescapesTheReturnUrlFromTheHtml() {
        val html = """
            <form method="post">
              <input name="ReturnUrl" type="hidden" value="/connect/authorize/callback?client_id=X&amp;redirect_uri=Y&amp;state=st1" />
              <input name="__RequestVerificationToken" type="hidden" value="CfDJ8-token" />
            </form>
        """.trimIndent()
        val page = EtaIdentity.parseLoginPage(html)!!
        assertEquals("/connect/authorize/callback?client_id=X&redirect_uri=Y&state=st1", page.returnUrl)
        assertFalse(page.returnUrl.contains("&amp;"))
    }

    @Test
    fun detectsExtraStepsAndPlainLogin() {
        assertTrue(EtaIdentity.needsStep("https://id.eta.gov.eg/Account/VerifyDevice?x=1"))
        assertTrue(EtaIdentity.needsStep("https://id.eta.gov.eg/Account/Otp"))
        assertFalse(EtaIdentity.needsStep("https://id.eta.gov.eg/Account/Login?ReturnUrl=%2Fconnect"))
        assertFalse(EtaIdentity.needsStep("https://invoicing.eta.gov.eg/login"))
    }
}
