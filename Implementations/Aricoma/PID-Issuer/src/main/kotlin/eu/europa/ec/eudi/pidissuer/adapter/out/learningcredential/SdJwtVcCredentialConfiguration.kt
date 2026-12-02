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
package eu.europa.ec.eudi.pidissuer.adapter.out.learningcredential

import arrow.core.NonEmptyList
import arrow.core.NonEmptySet
import arrow.core.nonEmptyListOf
import arrow.core.nonEmptySetOf
import com.nimbusds.jose.JWSAlgorithm
import eu.europa.ec.eudi.pidissuer.domain.*
import java.util.*

object SdJwtVcClaims {
    val IssuingAuthority: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("issuing_authority"),
        mandatory = true,
        display = mapOf(
            Locale.ENGLISH to "Issuing Authority",
            Locale("cs") to "Vydávající Orgán"
        ),
    )
    val IssuingCountry: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("issuing_country"),
        mandatory = true,
        display = mapOf(
            Locale.ENGLISH to "Issuing Country",
            Locale("cs") to "Země Vydání"
        ),
    )
    val DateOfIssuance: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("date_of_issuance"),
        mandatory = true,
        display = mapOf(
            Locale.ENGLISH to "Date of Issuance",
            Locale("cs") to "Datum Vydání"
        ),
    )
    val DateOfExpiry: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("date_of_expiry"),
        mandatory = false,
        display = mapOf(
            Locale.ENGLISH to "Date of Expiry",
            Locale("cs") to "Datum Expirace"
        ),
    )
    val FamilyName: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("family_name"),
        mandatory = true,
        display = mapOf(
            Locale.ENGLISH to "Family Name(s)",
            Locale("cs") to "Příjmení"
        ),
    )
    val GivenName: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("given_name"),
        mandatory = false,
        display = mapOf(
            Locale.ENGLISH to "Given Name(s)",
            Locale("cs") to "Křestní Jméno"
        ),
    )
    val AchievementTitle: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("achievement_title"),
        mandatory = true,
        display = mapOf(
            Locale.ENGLISH to "Achievement Title",
            Locale("cs") to "Titul"
        ),
    )
    val AchievementDescription: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("achievement_description"),
        mandatory = false,
        display = mapOf(
            Locale.ENGLISH to "Achievement Description",
            Locale("cs") to "Popis Titulu"
        ),
    )
    val LearningOutcomes = ClaimDefinition(
        path = ClaimPath.claim("learning_outcomes"),
        mandatory = false,
        display = mapOf(
            Locale.ENGLISH to "Learning Outcomes",
            Locale("cs") to "Výsledky Učení"
        ),
    )
    val AssessmentGrade: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("assessment_grade"),
        mandatory = false,
        display = mapOf(
            Locale.ENGLISH to "Assessment Grade",
            Locale("cs") to "Výsledná Známka"
        ),
    )
    val LanguageOfClasses: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("language_of_classes"),
        mandatory = true,
        display = mapOf(
            Locale.ENGLISH to "Language of classes",
            Locale("cs") to "Jazykové Kurzy"
        ),
    )
    val LearnerIdentification: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("learner_identification"),
        mandatory = true,
        display = mapOf(
            Locale.ENGLISH to "Learner identification",
            Locale("cs") to "Identifikátor Studenta"
        ),
    )
    val ExpectedStudyTime: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("expected_study_time"),
        mandatory = true,
        display = mapOf(
            Locale.ENGLISH to "Expected study time",
            Locale("cs") to "Očekávaná Délka Studia"
        ),
    )
    val LevelOfLearningExperience: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("level_of_learning_experience"),
        mandatory = true,
        display = mapOf(
            Locale.ENGLISH to "Level of learning experience",
            Locale("cs") to "Level Studia" // TODO not sure
        ),
    )
    val TypesOfQualityAssurance: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("types_of_quality_assurance"),
        mandatory = true,
        display = mapOf(
            Locale.ENGLISH to "Types of quality assurance",
            Locale("cs") to "Typy Kontrol Kvality"
        ),
    )
    val PrerequisitesToEnroll: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("prerequisites_to_enroll"),
        mandatory = false,
        display = mapOf(
            Locale.ENGLISH to "Prerequisites to enroll",
            Locale("cs") to "Prerekvizity pro Zápis"
        ),
    )
    val IntegrationStackabilityOptions: ClaimDefinition = ClaimDefinition(
        path = ClaimPath.claim("integration_stackability_options"),
        mandatory = false,
        display = mapOf(
            Locale.ENGLISH to "Integration or Stackability options",
            Locale("cs") to "Integrace nebo " // TODO ???
        ),
    )

    fun all(): NonEmptyList<ClaimDefinition> = nonEmptyListOf(
        IssuingAuthority,
        IssuingCountry,
        DateOfIssuance,
        DateOfExpiry,
        FamilyName,
        GivenName,
        AchievementTitle,
        AchievementDescription,
        LearningOutcomes,
        AssessmentGrade,
        LanguageOfClasses,
        LearnerIdentification,
        ExpectedStudyTime,
        LevelOfLearningExperience,
        TypesOfQualityAssurance,
        PrerequisitesToEnroll,
        IntegrationStackabilityOptions,
    )
}

fun LearningCredential.Companion.sdJwtVcCredentialConfiguration(
    id: CredentialConfigurationId,
    scope: Scope,
    credentialSigningAlgorithm: JWSAlgorithm,
    display: CredentialDisplay,
    proofsSupportedSigningAlgorithms: NonEmptySet<JWSAlgorithm>,
    keyAttestationRequirement: KeyAttestationRequirement,
) = SdJwtVcCredentialConfiguration(
    id,
    SdJwtVcType("urn:eu.europa.ec.eudi:learning:credential:1"),
    scope,
    nonEmptySetOf(CryptographicBindingMethod.Jwk),
    nonEmptySetOf(credentialSigningAlgorithm),
    nonEmptyListOf(display),
    SdJwtVcClaims.all(),
    ProofTypesSupported(
        ProofType.proofTypes(proofsSupportedSigningAlgorithms, keyAttestationRequirement),
    ),
    attestationCategory = AttestationCategory.Eaa,
)
