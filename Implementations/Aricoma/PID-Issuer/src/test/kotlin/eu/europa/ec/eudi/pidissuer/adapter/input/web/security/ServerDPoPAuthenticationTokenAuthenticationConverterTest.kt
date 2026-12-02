/*
 * Copyright (c) 2023-2026 European Commission
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package eu.europa.ec.eudi.pidissuer.adapter.input.web.security

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.ECDSASigner
import com.nimbusds.jose.jwk.Curve
import com.nimbusds.jose.jwk.gen.ECKeyGenerator
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import com.nimbusds.oauth2.sdk.token.AccessTokenType
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

internal class ServerDPoPAuthenticationTokenAuthenticationConverterTest {

    private val converter = ServerDPoPAuthenticationTokenAuthenticationConverter()

    @Test
    fun `returns null when required headers are missing`() {
        val exchange = exchange()

        val authentication = converter.convert(exchange).block()

        assertNull(authentication)
    }

    @Test
    fun `converts request when DPoP and DPoP authorization headers are present`() {
        val exchange = exchange(
            dpopHeader = dpopProof(),
            authorizationHeader = "DPoP access-token",
        )

        val authentication = converter.convert(exchange).block()

        val dpopAuthentication = assertIs<DPoPTokenAuthentication>(authentication)
        assertFalse(dpopAuthentication.isAuthenticated)
        assertEquals(HttpMethod.POST, dpopAuthentication.method)
        assertEquals("access-token", dpopAuthentication.accessToken.value)
    }

    @Test
    fun `fails when authorization header uses bearer scheme`() {
        val exchange = exchange(
            dpopHeader = dpopProof(),
            authorizationHeader = "Bearer access-token",
        )

        val exception = assertFailsWith<OAuth2AuthenticationException> {
            converter.convert(exchange).block()
        }

        assertEquals("invalid_request", exception.error.errorCode)
        assertNotNull(exception.error.description)
        assertTrue(exception.error.description!!.contains("Authorization"))
    }

    private fun exchange(
        dpopHeader: String? = null,
        authorizationHeader: String? = null,
    ): MockServerWebExchange {
        val request = MockServerHttpRequest
            .method(HttpMethod.POST, "https://issuer.example.test/wallet/credential")
            .apply {
                dpopHeader?.let { header(AccessTokenType.DPOP.value, it) }
                authorizationHeader?.let { header(HttpHeaders.AUTHORIZATION, it) }
            }
            .build()
        return MockServerWebExchange.from(request)
    }

    private fun dpopProof(): String {
        val key = ECKeyGenerator(Curve.P_256).generate()
        val claims = JWTClaimsSet.Builder()
            .subject("wallet-client")
            .build()
        val jwt = SignedJWT(JWSHeader.Builder(JWSAlgorithm.ES256).keyID(key.keyID).build(), claims)
        jwt.sign(ECDSASigner(key.toECPrivateKey()))
        return jwt.serialize()
    }
}
