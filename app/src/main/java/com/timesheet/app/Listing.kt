package com.timesheet.app

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.time.Instant
import java.time.OffsetDateTime

// Only canonical eBay item links are accepted; short links must be expanded in a browser first.
fun listingUrl(text: String): String? {
    val candidate = Regex("https?://[^\\s<>\\\"]+").find(text)?.value?.trimEnd('.', ',', ')') ?: return null
    val uri = try { Uri.parse(candidate) } catch (_: Exception) { return null }
    val host = uri.host?.lowercase() ?: return null
    if (uri.scheme != "https" || !(host == "ebay.com" || host.endsWith(".ebay.com") || host == "ebay.co.uk" || host.endsWith(".ebay.co.uk") || host == "ebay.ca" || host.endsWith(".ebay.ca") || host == "ebay.com.au" || host.endsWith(".ebay.com.au") || host == "ebay.de" || host.endsWith(".ebay.de"))) return null
    if (!Regex("/itm/(?:[^/]+/)?\\d+").containsMatchIn(uri.path ?: "")) return null
    return candidate
}
data class Preview(val title: String?, val end: Long?)
suspend fun preview(url: String): Preview = withContext(Dispatchers.IO) {
    try {
        val response = Jsoup.connect(url).userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36").timeout(12000).followRedirects(false).execute()
        val doc = response.parse()
        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")?.takeIf { it.isNotBlank() } ?: doc.title().takeIf { it.isNotBlank() }
        val html = doc.html()
        val raw = Regex("\"(?:endDate|endTime|auctionEndTime)\"\\s*:\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
        val end = raw?.let { value -> runCatching { Instant.parse(value).toEpochMilli() }.getOrElse { runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull() } }
        Preview(title, end)
    } catch (_: Exception) { Preview(null, null) }
}
