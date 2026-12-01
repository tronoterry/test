package com.huntertraffic.cams.data

data class Camera(
    val id: String,
    val title: String,
    val view: String,
    val direction: String,
    val imageUrl: String,
    val lat: Double,
    val lon: Double,
) {
    /** Coarse grouping used for the filter chips. */
    val area: String
        get() = when {
            title.contains("Hunter Expressway", true) && !title.startsWith("M1") -> "Hunter Expressway"
            title.startsWith("M1") || title.contains("Pacific Highway (Doyalson)") -> "M1 / South"
            title.contains("Tomago") || title.contains("Williamtown") -> "Port Stephens"
            title.contains("Singleton") -> "Upper Hunter"
            else -> "Newcastle"
        }
}

enum class EventKind(val label: String) {
    INCIDENT("Incident"),
    ROADWORK("Roadwork"),
    FLOOD("Flood"),
    FIRE("Fire"),
    EVENT("Major event"),
}

data class TrafficEvent(
    val id: String,
    val kind: EventKind,
    val category: String,
    val headline: String,
    val road: String,
    val suburb: String,
    val advice: String,
    val details: String,
    val isMajor: Boolean,
    val lastUpdated: Long,
    val lat: Double,
    val lon: Double,
)

/** Rough bounding box for the Hunter region (Lake Macquarie to Upper Hunter, Port Stephens). */
object HunterArea {
    const val MIN_LAT = -33.30
    const val MAX_LAT = -31.50
    const val MIN_LON = 150.20
    const val MAX_LON = 152.70
    const val CENTRE_LAT = -32.85
    const val CENTRE_LON = 151.60

    fun contains(lat: Double, lon: Double) =
        lat in MIN_LAT..MAX_LAT && lon in MIN_LON..MAX_LON
}
