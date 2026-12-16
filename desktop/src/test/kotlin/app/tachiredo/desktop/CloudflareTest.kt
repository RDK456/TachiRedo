package app.tachiredo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class CloudflareTest {
    private fun answer(name: String) = """{"id":1,"result":{"cookies":[{"name":"$name","value":"x","domain":".site.com"},{"name":"other","value":"y","domain":"elsewhere.com"}]}}"""

    @Test
    fun onlyThisSitesCookiesAndOnlyOncePassed() {
        assertEquals(listOf("cf_clearance"), BrowserCheck.cookiesFor(answer("cf_clearance"), "www.site.com").map { it.name })
        assertEquals(emptyList(), BrowserCheck.cookiesFor(answer("session"), "site.com"))
    }

    @Test
    fun crashTextHidesTheAccountName() {
        assertFalse("someone" in Crash.clean("at C:\\Users\\someone\\app", "C:\\Users\\someone"))
    }
}
