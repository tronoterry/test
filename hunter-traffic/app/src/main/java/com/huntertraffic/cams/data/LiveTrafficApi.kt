package com.huntertraffic.cams.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * Client for the public Live Traffic NSW (Transport for NSW) web feeds.
 * Data © Transport for NSW, used under the Live Traffic open data licence.
 */
object LiveTrafficApi {
    private const val ALL_FEEDS = "https://www.livetraffic.com/datajson/all-feeds-web.json"
    private const val HAZARDS = "https://www.livetraffic.com/traffic/hazards/"
    private const val USER_AGENT = "HunterTrafficCams/1.0 (Android)"

    private val hazardFeeds = listOf(
        "incident" to EventKind.INCIDENT,
        "roadwork" to EventKind.ROADWORK,
        "flood" to EventKind.FLOOD,
        "fire" to EventKind.FIRE,
        "majorevent" to EventKind.EVENT,
    )

    class NotAnImageException : IOException("Camera image unavailable")

    private fun download(url: String): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Cache-Control", "no-cache")
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code for $url")
            val bytes = conn.inputStream.use { it.readBytes() }
            // The feeds are stored gzipped on S3 and served with Content-Encoding: gzip.
            // HttpURLConnection only auto-inflates when it added Accept-Encoding itself, so check the magic bytes.
            return if (bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
                GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
            } else bytes
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchCameras(): List<Camera> = withContext(Dispatchers.IO) {
        val arr = JSONArray(String(download(ALL_FEEDS)))
        val out = ArrayList<Camera>()
        for (i in 0 until arr.length()) {
            val f = arr.optJSONObject(i) ?: continue
            if (f.optString("eventType") != "liveCams") continue
            val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            val lon = coords.optDouble(0); val lat = coords.optDouble(1)
            if (!HunterArea.contains(lat, lon)) continue
            val p = f.optJSONObject("properties") ?: continue
            val href = p.optString("href")
            if (href.isBlank()) continue
            out += Camera(
                id = f.optString("id"),
                title = p.optString("title").trim(),
                view = p.optString("view").trim(),
                direction = p.optString("direction"),
                imageUrl = href,
                lat = lat, lon = lon,
            )
        }
        out.sortedBy { it.title }
    }

    suspend fun fetchEvents(): List<TrafficEvent> = coroutineScope {
        hazardFeeds.map { (name, kind) ->
            async(Dispatchers.IO) {
                runCatching { parseHazards(JSONObject(String(download("$HAZARDS$name.json"))), kind) }
                    .getOrDefault(emptyList())
            }
        }.awaitAll().flatten().sortedWith(
            compareByDescending<TrafficEvent> { it.kind == EventKind.INCIDENT || it.kind == EventKind.FLOOD || it.kind == EventKind.FIRE }
                .thenByDescending { it.isMajor }
                .thenByDescending { it.lastUpdated }
        )
    }

    private fun parseHazards(root: JSONObject, kind: EventKind): List<TrafficEvent> {
        val features = root.optJSONArray("features") ?: return emptyList()
        val out = ArrayList<TrafficEvent>()
        for (i in 0 until features.length()) {
            val f = features.optJSONObject(i) ?: continue
            val p = f.optJSONObject("properties") ?: continue
            if (p.optBoolean("ended", false)) continue
            val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates")
            val lon = coords?.optDouble(0) ?: Double.NaN
            val lat = coords?.optDouble(1) ?: Double.NaN
            val roads = p.optJSONArray("roads")
            val road0 = roads?.optJSONObject(0)
            var inHunter = HunterArea.contains(lat, lon)
            if (roads != null) for (r in 0 until roads.length()) {
                if (roads.optJSONObject(r)?.optString("region").equals("Hunter", true)) inHunter = true
            }
            if (!inHunter) continue

            val roadText = buildString {
                val main = road0?.cleanString("mainStreet").orEmpty()
                val qual = road0?.cleanString("locationQualifier").orEmpty()
                val cross = road0?.cleanString("crossStreet").orEmpty()
                val second = road0?.cleanString("secondLocation").orEmpty()
                append(main)
                if (cross.isNotEmpty()) append(" ${qual.ifEmpty { "at" }} $cross")
                if (second.isNotEmpty() && qual.equals("between", true)) append(" and $second")
            }
            val advice = listOf("adviceA", "adviceB", "adviceC")
                .map { p.cleanString(it) }.filter { it.isNotBlank() }.joinToString(" · ")
            val headline = p.cleanString("displayName").ifEmpty { p.cleanString("headline") }
                .ifEmpty { p.cleanString("mainCategory") }

            out += TrafficEvent(
                id = "${kind.name}-${f.opt("id")}",
                kind = kind,
                category = p.cleanString("mainCategory").ifEmpty { kind.label.uppercase() },
                headline = headline,
                road = roadText,
                suburb = road0?.cleanString("suburb").orEmpty(),
                advice = advice,
                details = stripHtml(p.cleanString("otherAdvice")),
                isMajor = p.optBoolean("isMajor", false),
                lastUpdated = p.optLong("lastUpdated", p.optLong("created", 0L)),
                lat = lat, lon = lon,
            )
        }
        return out
    }

    private fun JSONObject.cleanString(key: String): String {
        if (isNull(key)) return ""
        val s = optString(key).trim()
        return if (s == "null") "" else s
    }

    private fun stripHtml(html: String): String =
        html.replace(Regex("(?i)<br\\s*/?>|</p>|</li>"), "\n")
            .replace(Regex("(?i)<li>"), "• ")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"")
            .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
            .lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

    /** Downloads a camera JPEG, adding a cache-buster so we always get the latest frame. */
    suspend fun fetchCameraImage(url: String): Bitmap = withContext(Dispatchers.IO) {
        val sep = if (url.contains('?')) '&' else '?'
        val bytes = download("$url${sep}t=${System.currentTimeMillis() / 15_000}")
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw NotAnImageException()
    }
}
