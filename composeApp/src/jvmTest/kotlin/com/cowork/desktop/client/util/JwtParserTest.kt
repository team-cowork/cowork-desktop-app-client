package com.cowork.desktop.client.util

import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals

class JwtParserTest {
    private fun jwt(payload: String) =
        "h." + Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray()) + ".s"

    @Test
    fun readsGsmRoleClaim() {
        val claims = parseJwtClaims(jwt("""{"sub":"42","email":"a@gsm.hs.kr","gsm_role":"STUDENT"}"""))
        assertEquals(JwtClaims(accountId = 42, email = "a@gsm.hs.kr", role = "STUDENT"), claims)
    }

    @Test
    fun fallsBackToLegacyRoleClaim() {
        assertEquals("ADMIN", parseJwtClaims(jwt("""{"sub":"1","role":"ADMIN"}""")).role)
    }

    @Test
    fun keepsEmptyGsmRoleForAccountsWithoutStudentInfo() {
        assertEquals("", parseJwtClaims(jwt("""{"sub":"1","gsm_role":"","role":"ADMIN"}""")).role)
    }
}
