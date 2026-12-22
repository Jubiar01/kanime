package eu.kanade.tachiyomi.util

import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

fun Response.asJsoup(html: String? = null): Document = Jsoup.parse(html ?: body.string(), request.url.toString())
fun Element.selectText(css: String, defaultValue: String? = null) = selectFirst(css)?.text() ?: defaultValue
fun Element.selectInt(css: String, defaultValue: Int = 0) = selectFirst(css)?.text()?.toIntOrNull() ?: defaultValue
fun Element.attrOrText(css: String) = if (css == "text") text() else attr(css)
