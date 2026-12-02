package eu.europa.ec.eudi.pidissuer.adapter.out.pid

import org.springframework.http.HttpStatusCode

class PidDataFetchingException(statusCode: HttpStatusCode, message: String): Exception(message) {
}
