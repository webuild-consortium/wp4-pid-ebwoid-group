package eu.europa.ec.eudi.pidissuer.adapter.input.web

import org.springframework.context.i18n.LocaleContext
import org.springframework.context.i18n.SimpleLocaleContext
import org.springframework.http.ResponseCookie
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.i18n.LocaleContextResolver
import java.time.Duration
import java.util.Locale

class WebLocaleContextResolver : LocaleContextResolver {

    override fun resolveLocaleContext(exchange: ServerWebExchange): LocaleContext {
        val queryLang = exchange.request.queryParams.getFirst("lang")?.lowercase()
        if (!queryLang.isNullOrBlank()) {
            val locale = if (queryLang == "cs" || queryLang.startsWith("cs")) Locale("cs") else Locale.ENGLISH
            val cookie = ResponseCookie.from("lang", locale.language)
                .path("/")
                .maxAge(Duration.ofDays(365))
                .build()
            exchange.response.addCookie(cookie)
            return SimpleLocaleContext(locale)
        }

        val cookieLang = exchange.request.cookies.getFirst("lang")?.value?.lowercase()
        if (!cookieLang.isNullOrBlank()) {
            val locale = if (cookieLang == "cs" || cookieLang.startsWith("cs")) Locale("cs") else Locale.ENGLISH
            return SimpleLocaleContext(locale)
        }

        val acceptLanguage = exchange.request.headers.acceptLanguage
        val preferred = acceptLanguage.firstOrNull()?.range
        if (preferred != null) {
            val lang = preferred.lowercase()
            val locale = if (lang == "cs" || lang.startsWith("cs")) Locale("cs") else Locale.ENGLISH
            return SimpleLocaleContext(locale)
        }

        return SimpleLocaleContext(Locale.ENGLISH)
    }

    override fun setLocaleContext(exchange: ServerWebExchange, localeContext: LocaleContext?) {
        val locale = localeContext?.locale
        if (locale != null) {
            val cookie = ResponseCookie.from("lang", locale.language)
                .path("/")
                .maxAge(Duration.ofDays(365))
                .build()
            exchange.response.addCookie(cookie)
        } else {
            val cookie = ResponseCookie.from("lang", "")
                .path("/")
                .maxAge(Duration.ZERO)
                .build()
            exchange.response.addCookie(cookie)
        }
    }
}
