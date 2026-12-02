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
// Modified by ARICOMA in 2026 (changes to the original European Commission code); see README.md for a summary.
package eu.europa.ec.eudi.pidissuer.adapter.out.jose

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.NonEmptySet
import arrow.core.toNonEmptyListOrNull
import com.nimbusds.jose.JOSEObjectType
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.crypto.ECDSASigner
import com.nimbusds.jose.jwk.AsymmetricJWK
import com.nimbusds.jose.jwk.ECKey
import com.nimbusds.jose.jwk.JWK
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier
import com.nimbusds.jose.proc.SecurityContext
import com.nimbusds.jose.proc.SingleKeyJWSKeySelector
import com.nimbusds.jose.util.Base64
import com.nimbusds.jose.util.X509CertChainUtils
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier
import com.nimbusds.jwt.proc.DefaultJWTProcessor
import eu.europa.ec.eudi.pidissuer.adapter.out.util.getOrThrow
import eu.europa.ec.eudi.pidissuer.domain.KeyAttestationJWT
import eu.europa.ec.eudi.pidissuer.domain.KeyAttestationRequirement
import eu.europa.ec.eudi.pidissuer.domain.OpenId4VciSpec
import eu.europa.ec.eudi.pidissuer.port.out.trust.IsTrustedKeyAttestationIssuer
import eu.europa.ec.eudi.pidissuer.port.out.trust.TrustResult
import org.slf4j.LoggerFactory
import java.net.URI
import java.security.cert.X509Certificate
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlin.time.Instant

private val log = LoggerFactory.getLogger(VerifyKeyAttestation::class.java)

internal class VerifyKeyAttestation(
    private val verifyAttestedKey: VerifyAttestedKey? = null,
    private val maxSkew: Duration = 30.seconds,
    private val isTrustedKeyAttestationIssuer: IsTrustedKeyAttestationIssuer,
    private val trustedSelfSignedKeyThumbprints: Set<String> = emptySet(),
) {
    suspend operator fun invoke(
        keyAttestation: KeyAttestationJWT,
        signingAlgorithmsSupported: NonEmptySet<JWSAlgorithm>,
        keyAttestationRequirement: KeyAttestationRequirement.Required,
        expectExpirationClaim: Boolean,
        at: Instant,
    ): Either<Throwable, Pair<NonEmptyList<JWK>, String?>> = Either.catch {
        with(keyAttestation) {
            val algorithm = extractSupportedAlgorithm(signingAlgorithmsSupported)
            val walletProviderSigningKey = extractSigningKey()
            val key = walletProviderSigningKey.key
                .ensureCompatibleWith(algorithm)
                .ensureIsPublicAsymmetricKey()
            verifySignature(key, algorithm, expectExpirationClaim)
            ensureMeetsKeyAttestationRequirements(keyAttestationRequirement, nonce)
            if (walletProviderSigningKey is WalletProviderSigningKey.X5C) {
                walletProviderSigningKey.ensureTrustWalletProvider()
            }
            if (walletProviderSigningKey is WalletProviderSigningKey.SelfSigned) {
                walletProviderSigningKey.ensureTrustSelfSignedKey()
            }

            keyAttestation.attestedKeys to nonce
        }
    }

    private suspend fun WalletProviderSigningKey.X5C.ensureTrustWalletProvider() {
        val result = isTrustedKeyAttestationIssuer(x5c)
        require(result is TrustResult.IsTrusted) {
            "Key attestation is not issued by a trusted wallet provider"
        }
    }

    private fun WalletProviderSigningKey.SelfSigned.ensureTrustSelfSignedKey() {
        val thumbprint = key.computeThumbprint().toString()
        require(thumbprint in trustedSelfSignedKeyThumbprints) {
            "Key attestation is self-signed by an untrusted key (thumbprint=$thumbprint)"
        }
    }

    private fun KeyAttestationJWT.extractSigningKey(): WalletProviderSigningKey {
        val header = jwt.header
        val kid: String? = header.keyID
        val x5c: List<Base64>? = header.x509CertChain
        val jwk: JWK? = header.jwk
        val iss: String? = jwt.jwtClaimsSet.issuer

        return when {
            kid != null && x5c.isNullOrEmpty() -> {
                val didUrl = URI.create(kid)
                val jwk = resolveDidUrl(didUrl).getOrThrow()
                WalletProviderSigningKey.DIDUrl(jwk, didUrl)
            }
            kid == null && !x5c.isNullOrEmpty() -> {
                val chain = X509CertChainUtils.parse(x5c).toNonEmptyListOrNull()
                requireNotNull(chain) { "x5c chain cannot be empty" }
                val jwk = JWK.parse(chain.head)
                WalletProviderSigningKey.X5C(jwk, chain)
            }
            kid == null && x5c.isNullOrEmpty() && jwk != null -> {
                if (iss != null && iss.startsWith("did:jwk:")) {
                    val issJwk = resolveDidUrl(URI.create(iss)).getOrThrow()
                    require(jwk.computeThumbprint() == issJwk.computeThumbprint()) {
                        "Header 'jwk' does not match 'iss' did:jwk"
                    }
                }
                WalletProviderSigningKey.SelfSigned(jwk)
            }
            kid == null && x5c.isNullOrEmpty() && jwk == null && iss?.startsWith("did:jwk:") == true -> {
                val signingJwk = resolveDidUrl(URI.create(iss)).getOrThrow()
                WalletProviderSigningKey.SelfSigned(signingJwk)
            }
            kid != null && !x5c.isNullOrEmpty() -> {
                val chain = X509CertChainUtils.parse(x5c).toNonEmptyListOrNull()
                requireNotNull(chain) { "x5c chain cannot be empty" }
                val jwk = JWK.parse(chain.head)
                WalletProviderSigningKey.X5C(jwk, chain)
            }
            else -> {
                val kidStr = kid?.let { "kid=$it" } ?: "kid=absent"
                val x5cStr = if (!x5c.isNullOrEmpty()) "x5c=present count=${x5c.size}" else "x5c=absent"
                val jwkStr = if (jwk != null) {
                    val thumbprint = runCatching { jwk.computeThumbprint().toString() }.getOrDefault("unknown")
                    "jwk=present thumbprint=$thumbprint"
                } else {
                    "jwk=absent"
                }
                val typStr = "typ=${header.type?.type ?: "absent"}"
                val algStr = "alg=${header.algorithm?.name ?: "absent"}"
                val issStr = iss?.let { "iss=$it" } ?: "iss=absent"

                val message = "Invalid Key attestation: unsupported signing key source ($kidStr, $x5cStr, $jwkStr, $typStr, $algStr, $issStr)"
                log.warn(message)
                error(message)
            }
        }
    }

    private fun KeyAttestationJWT.verifySignature(
        key: AsymmetricJWK,
        algorithm: JWSAlgorithm,
        expectExpirationClaim: Boolean,
    ) {
        val expectedType = JOSEObjectType(OpenId4VciSpec.KEY_ATTESTATION_JWT_TYPE)
        val keySelector = SingleKeyJWSKeySelector<SecurityContext>(algorithm, key.toPublicKey())
        val requiredClaims = if (expectExpirationClaim) {
            setOf("iat", "attested_keys", "exp")
        } else {
            setOf("iat", "attested_keys")
        }
        val processor = DefaultJWTProcessor<SecurityContext>()
            .apply {
                jwsTypeVerifier = DefaultJOSEObjectTypeVerifier(expectedType)
                jwsKeySelector = keySelector
                jwtClaimsSetVerifier =
                    DefaultJWTClaimsVerifier<SecurityContext?>(
                        JWTClaimsSet.Builder().build(),
                        requiredClaims,
                    ).apply {
                        maxClockSkew = maxSkew.toInt(DurationUnit.SECONDS)
                    }
            }
        processor.process(jwt, null)
    }

    private suspend fun KeyAttestationJWT.ensureMeetsKeyAttestationRequirements(
        keyAttestationRequirement: KeyAttestationRequirement.Required,
        nonce: String?,
    ) {
        // if key storage constraints are expected, the passed key attestation must meet these constraints
        keyAttestationRequirement.keyStorage?.let {
            requireNotNull(keyStorage) {
                "Key Attestation expected to contain information about the key storage's attack resistance but does not."
            }
            require(keyAttestationRequirement.keyStorage.containsAll(keyStorage)) {
                "The provided key storage's attack resistance does not match the expected one."
            }
        }
        // if user authentication constraints are expected, the passed key attestation must meet these constraints
        keyAttestationRequirement.userAuthentication?.let {
            requireNotNull(userAuthentication) {
                "Key Attestation expected to contain information about the user authentication's attack resistance but does not."
            }
            require(keyAttestationRequirement.userAuthentication.containsAll(userAuthentication)) {
                "The provided user authentication's attack resistance does not match the expected one."
            }
        }
        verifyAttestedKey?.verify(attestedKeys, keyAttestationRequirement, nonce)
            ?.mapLeft {
                error("${it.size} of the total ${attestedKeys.size} attested keys failed to pass verification")
            }
    }
}

private fun KeyAttestationJWT.extractSupportedAlgorithm(signingAlgorithmsSupported: NonEmptySet<JWSAlgorithm>): JWSAlgorithm =
    jwt.header.algorithm
        .takeIf(JWSAlgorithm.Family.EC::contains)
        ?.takeIf(signingAlgorithmsSupported::contains)
        ?: error("signing algorithm of key attestation '${jwt.header.algorithm.name}' is not supported")

private fun JWK.ensureCompatibleWith(signingAlgorithm: JWSAlgorithm): JWK {
    val keySupportedAlgorithms =
        when (this) {
            is ECKey -> ECDSASigner.SUPPORTED_ALGORITHMS
            else -> error("unsupported key type '${keyType.value}'")
        }
    require(signingAlgorithm in keySupportedAlgorithms) {
        "key type '${keyType.value}' is not compatible with signing algorithm '${algorithm.name}'"
    }
    return this
}

private fun JWK.ensureIsPublicAsymmetricKey(): AsymmetricJWK {
    require(!isPrivate) {
        "Private key provided in key attestation. Must be a public key."
    }
    require(this is AsymmetricJWK) {
        "Symmetric key provided in key attestation. Must be an asymmetric key."
    }
    return this
}

private sealed interface WalletProviderSigningKey {
    val key: JWK

    data class DIDUrl(override val key: JWK, val didUrl: URI) : WalletProviderSigningKey
    data class X5C(override val key: JWK, val x5c: NonEmptyList<X509Certificate>) : WalletProviderSigningKey
    data class SelfSigned(override val key: JWK) : WalletProviderSigningKey
}
