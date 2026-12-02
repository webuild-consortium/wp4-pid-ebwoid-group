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
package eu.europa.ec.eudi.pidissuer.adapter.out.pid

import arrow.core.NonEmptyList
import arrow.core.toNonEmptyListOrNull
import eu.europa.ec.eudi.pidissuer.adapter.out.oauth.OidcAssurancePlaceOfBirth
import eu.europa.ec.eudi.pidissuer.port.input.Username
import io.ktor.http.*
import io.ktor.util.decodeBase64Bytes
import kotlinx.datetime.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.awaitBody
import tools.jackson.databind.JsonNode
import java.net.URI
import kotlin.io.encoding.Base64

private val log = LoggerFactory.getLogger(GetPidDataFromAuthenticSource::class.java)

class GetPidDataFromAuthenticSource(
    private val webClient: WebClient,
    private val apiUrl: Url,
    private val apiAuth: Pair<String, String?>? = null
) : GetPidData {

    override suspend fun invoke(username: Username): Pair<Pid, PidMetaData>? {
        log.info("Trying to get PID Data from Authentic Source ...")
        val userInfo = getUserInfo(username).also {
            if (log.isInfoEnabled) log.info(it.toString())
        }
        return userInfo?.let { pid(it) }
    }

    private suspend fun getUserInfo(username: Username): UserInfo? {
        val pidDataJson = try {
            callAuthenticSource(username)
        } catch (e: PidDataFetchingException) {
            log.error("Error fetching PID data from Authentic Source: ${e.message}")
            return null
        }

        if (!pidDataJson.isObject) {
            log.error("Unexpected PID data response for username=\"$username\": expected a JSON object, got nodeType=${pidDataJson.nodeType}")
            return null
        }

        val residentAddress = pidDataJson["current_address"]?.let { addressJson ->
            AddressData(
                street = addressJson["street"]?.asString(),
                country = addressJson["country"]?.asString(),
                postalCode = addressJson["postal_code"]?.asString(),
                formatted = addressJson["address"]?.asString(),
                locality = addressJson["city"]?.asString(),
            )
        }
        val birthPlace = pidDataJson["place_of_birth"]?.let { placeOfBirthJson ->
            OidcAssurancePlaceOfBirth(
                country = placeOfBirthJson["country"]?.asString(),
                region = placeOfBirthJson["region"]?.asString(),
                locality = placeOfBirthJson["locality"]?.asString(),
            )
        }

        if (birthPlace == null || (birthPlace.country == null && birthPlace.region == null && birthPlace.locality == null)) {
            log.error("Missing required attribute 'placeOfBirth' in PID data. At least one of the subfields must be present.")
            return null
        }

        val nationality = pidDataJson["nationality"].asIterable()
            .map { Nationality(it.asString()) }.toNonEmptyListOrNull()

        if (nationality == null) {
            log.error("Nationality is null.")
            return null
        }

        return UserInfo(
            familyName = pidDataJson["family_name"].asString(),
            givenName = pidDataJson["given_name"].asString(),
            birthDate = pidDataJson["birth_date"].asString(),
            placeOfBirth = birthPlace,
            nationality = nationality,
            address = residentAddress,
            personalAdministrativeNumber = pidDataJson["personal_administrative_number"]?.asString(),
            picture = pidDataJson["portrait"]?.asString(),
            birthFamilyName = pidDataJson["family_name_birth"]?.asString(),
            birthGivenName = pidDataJson["given_name_birth"]?.asString(),
            gender = pidDataJson["sex"]?.asInt()?.toUInt(),
            email = pidDataJson["email_address"]?.asString(),
            mobilePhoneNumber = pidDataJson["mobile_phone_number"]?.asString(),
            expiryDate = pidDataJson["expiry_date"].asString(),
            issuingAuthority = pidDataJson["issuing_authority"].asString(),
            issuingCountry = pidDataJson["issuing_country"].asString(),
            documentNumber = pidDataJson["document_number"]?.asString(),
            issuingJurisdiction = pidDataJson["issuing_jurisdiction"]?.asString(),
            issueDate = pidDataJson["issuance_day"]?.asString(),
            trustAnchor = pidDataJson["trust_anchor"]?.asString(),
        )
    }

    private suspend fun callAuthenticSource(username: String): JsonNode {
        val url = URLBuilder()
            .takeFrom(apiUrl)
            .appendPathSegments(username)
            .build()

        val response = webClient.get()
            .uri(url.toURI())
            .accept(MediaType.APPLICATION_JSON)
            .headers { headers ->
                apiAuth?.let { headers[HttpHeaders.AUTHORIZATION] = getBasicAuthApiHeader() }
            }
            .retrieve()
            .onStatus(
                { responseStatus -> responseStatus.isError },
                { responseStatus ->
                    throw PidDataFetchingException(
                        responseStatus.statusCode(),
                        "Failed to fetch PID data for username ${username}: ${responseStatus.statusCode()}"
                    )
                }
            )
            .awaitBody<JsonNode>()

        return response
    }

    private fun getBasicAuthApiHeader(): String {
        if (apiAuth == null) {
            throw IllegalStateException("apiAuth is null, this function cannot be called")
        }
        return "Basic " + Base64.encode(
            "${apiAuth.first}:${apiAuth.second}".encodeToByteArray()
        )
    }

    private fun pid(userInfo: UserInfo): Pair<Pid, PidMetaData> = mapPidData(userInfo) to mapPidMetaData(userInfo)

    private fun mapPidData(userInfo: UserInfo): Pid {
        val birthDate = LocalDate.parse(userInfo.birthDate)

        val birthPlace = userInfo.placeOfBirth.let { placeOfBirth ->
            PlaceOfBirth(
                country = placeOfBirth.country?.let { IsoCountry(it) },
                region = placeOfBirth.region?.let { State(it) },
                locality = placeOfBirth.locality?.let { City(it) },
            )
        }

        return Pid(
            familyName = FamilyName(userInfo.familyName),
            givenName = GivenName(userInfo.givenName),
            birthDate = birthDate,
            placeOfBirth = birthPlace,
            nationalities = userInfo.nationality,
            residentAddress = userInfo.address?.formatted,
            residentCountry = userInfo.address?.country?.let { IsoCountry(it) },
            residentState = userInfo.address?.region?.let { State(it) },
            residentCity = userInfo.address?.locality?.let { City(it) },
            residentPostalCode = userInfo.address?.postalCode?.let { PostalCode(it) },
            residentStreet = userInfo.address?.street?.let { Street(it) },
            residentHouseNumber = userInfo.address?.houseNumber,
            portrait = userInfo.picture?.let { PortraitImage.JPEG(it.decodeBase64Bytes()) },
            familyNameBirth = userInfo.birthFamilyName?.let { FamilyName(it) },
            givenNameBirth = userInfo.birthGivenName?.let { GivenName(it) },
            sex = userInfo.gender?.let { IsoGender(it) },
            emailAddress = userInfo.email,
            mobilePhoneNumber = userInfo.mobilePhoneNumber?.let { PhoneNumber(it) },
        )
    }

    private fun mapPidMetaData(userInfo: UserInfo): PidMetaData = PidMetaData(
        personalAdministrativeNumber = userInfo.personalAdministrativeNumber?.let { AdministrativeNumber(it) },
        expiryDate = LocalDate.parse(userInfo.expiryDate),
        issuingAuthority = IssuingAuthority.AdministrativeAuthority(userInfo.issuingAuthority),
        issuingCountry = IsoCountry(userInfo.issuingCountry),
        documentNumber = userInfo.documentNumber?.let { DocumentNumber(it) },
        issuanceDate = userInfo.issueDate?.let { LocalDate.parse(it) },
        trustAnchor = userInfo.trustAnchor?.let { URI(it) },
        attestationLegalCategory = "PID",
    )
}

private data class UserInfo(
    val familyName: String,
    val givenName: String,
    val birthDate: String,
    val placeOfBirth: OidcAssurancePlaceOfBirth,
    val nationality: NonEmptyList<Nationality>,
    val address: AddressData? = null,
    val personalAdministrativeNumber: String? = null,
    val picture: String? = null,
    val birthFamilyName: String? = null,
    val birthGivenName: String? = null,
    val gender: UInt? = null,
    val email: String? = null,
    val mobilePhoneNumber: String? = null,
    val expiryDate: String,
    val issuingAuthority: String,
    val issuingCountry: String,
    val documentNumber: String? = null,
    val issuingJurisdiction: String? = null,
    val issueDate: String? = null,
    val trustAnchor: String? = null,

)

private data class AddressData(
    val formatted: String? = null,
    val country: String? = null,
    val region: String? = null,
    val locality: String? = null,
    val postalCode: String? = null,
    val street: String? = null,
    val houseNumber: String? = null,
)
