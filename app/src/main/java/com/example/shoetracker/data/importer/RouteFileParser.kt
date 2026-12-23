package com.example.shoetracker.data.importer

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.OffsetDateTime
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

data class ParsedActivity(
    val sourceKey: String,
    val sourceType: String,
    val title: String,
    val timestampMs: Long,
    val distanceKm: Double,
    val steps: Long,
    val stepsEstimated: Boolean,
    val pointCount: Int,
    val activityLabel: String
)

object RouteFileParser {

    const val SOURCE_GPX = "GPX"
    const val SOURCE_TCX = "TCX"
    const val SOURCE_KML = "KML"
    const val SOURCE_HEALTH_CONNECT = "Health Connect"

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun parse(
        bytes: ByteArray,
        fileName: String,
        strideLengthMeters: Float
    ): Result<ParsedActivity> {
        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected file is empty."))
        }
        val doc = try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                isExpandEntityReferences = false
                runCatching { setFeature("http://javax.xml.XMLConstants/feature/secure-processing", true) }
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("Could not read XML route file: ${e.message}"))
        }

        val rootName = doc.documentElement?.tagName?.substringAfter(':')?.lowercase().orEmpty()
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val sourceKey = "file:${sha256Hex(bytes)}"
        val fallbackTitle = fileName.substringBeforeLast('.').ifBlank { "Imported Route" }

        return when {
            rootName == "gpx" || (rootName.isEmpty() && ext == "gpx") ->
                parseGpx(doc, sourceKey, fallbackTitle, strideLengthMeters)
            rootName == "trainingcenterdatabase" || (rootName.isEmpty() && ext == "tcx") ->
                parseTcx(doc, sourceKey, fallbackTitle, strideLengthMeters)
            rootName == "kml" || (rootName.isEmpty() && ext == "kml") ->
                parseKml(doc, sourceKey, fallbackTitle, strideLengthMeters)
            ext == "gpx" -> parseGpx(doc, sourceKey, fallbackTitle, strideLengthMeters)
            ext == "tcx" -> parseTcx(doc, sourceKey, fallbackTitle, strideLengthMeters)
            ext == "kml" -> parseKml(doc, sourceKey, fallbackTitle, strideLengthMeters)
            else -> Result.failure(IllegalArgumentException("Unsupported format. Please select a GPX, TCX, or KML file."))
        }
    }

    private fun parseGpx(
        doc: Document,
        sourceKey: String,
        fallbackTitle: String,
        strideLengthMeters: Float
    ): Result<ParsedActivity> {
        var totalMeters = 0.0
        var totalPoints = 0
        var firstTimeMs: Long? = null

        val segments = doc.getElementsByTagName("trkseg")
        if (segments.length > 0) {
            for (i in 0 until segments.length) {
                val seg = segments.item(i) as? Element ?: continue
                val pts = seg.getElementsByTagName("trkpt")
                val (dist, count, time) = sumLatLonElements(pts)
                totalMeters += dist
                totalPoints += count
                if (firstTimeMs == null) firstTimeMs = time
            }
        }

        if (totalPoints == 0) {
            val trkpts = doc.getElementsByTagName("trkpt")
            if (trkpts.length > 0) {
                val (dist, count, time) = sumLatLonElements(trkpts)
                totalMeters += dist
                totalPoints += count
                if (firstTimeMs == null) firstTimeMs = time
            }
        }

        if (totalPoints == 0) {
            val rtepts = doc.getElementsByTagName("rtept")
            if (rtepts.length > 0) {
                val (dist, count, time) = sumLatLonElements(rtepts)
                totalMeters += dist
                totalPoints += count
                if (firstTimeMs == null) firstTimeMs = time
            }
        }

        if (totalPoints < 2) {
            return Result.failure(IllegalArgumentException("GPX file does not contain enough track points."))
        }

        val title = firstText(doc, "name").orEmpty().ifBlank { fallbackTitle }
        val activityLabel = firstText(doc, "type").orEmpty().ifBlank { "Route" }
        val timeMs = firstTimeMs ?: firstText(doc, "time")?.let(::parseIsoTimeMs) ?: System.currentTimeMillis()
        val distanceKm = totalMeters / 1000.0
        val steps = estimateSteps(distanceKm, strideLengthMeters)

        return Result.success(
            ParsedActivity(sourceKey, SOURCE_GPX, title, timeMs, distanceKm, steps, true, totalPoints, activityLabel)
        )
    }

    private fun parseTcx(
        doc: Document,
        sourceKey: String,
        fallbackTitle: String,
        strideLengthMeters: Float
    ): Result<ParsedActivity> {
        val activities = doc.getElementsByTagName("Activity")
        val firstSport = if (activities.length > 0) {
            (activities.item(0) as? Element)?.getAttribute("Sport")?.takeIf { it.isNotBlank() }
        } else null

        var totalMeters = 0.0
        var totalPoints = 0
        var firstTimeMs: Long? = null

        val tracks = doc.getElementsByTagName("Track")
        for (t in 0 until tracks.length) {
            val track = tracks.item(t) as? Element ?: continue
            val tps = track.getElementsByTagName("Trackpoint")
            var prevLat: Double? = null
            var prevLon: Double? = null
            var prevDistAttr: Double? = null
            var haversineMeters = 0.0
            var reportedDistDelta = 0.0
            var trackMaxDist = 0.0

            for (i in 0 until tps.length) {
                val tp = tps.item(i) as? Element ?: continue
                totalPoints++
                if (firstTimeMs == null) {
                    firstTimeMs = firstText(tp, "Time")?.let(::parseIsoTimeMs)
                }
                val distVal = firstText(tp, "DistanceMeters")?.toDoubleOrNull()
                if (distVal != null && distVal >= 0.0) {
                    if (prevDistAttr != null && distVal >= prevDistAttr) {
                        reportedDistDelta += (distVal - prevDistAttr)
                    }
                    if (distVal > trackMaxDist) trackMaxDist = distVal
                    prevDistAttr = distVal
                }
                val pos = tp.getElementsByTagName("Position").item(0) as? Element
                val lat = pos?.let { firstText(it, "LatitudeDegrees")?.toDoubleOrNull() }
                val lon = pos?.let { firstText(it, "LongitudeDegrees")?.toDoubleOrNull() }
                if (lat != null && lon != null) {
                    if (prevLat != null && prevLon != null) {
                        haversineMeters += haversineMeters(prevLat, prevLon, lat, lon)
                    }
                    prevLat = lat
                    prevLon = lon
                }
            }
            totalMeters += when {
                reportedDistDelta > 0.0 -> reportedDistDelta
                trackMaxDist > 0.0 -> trackMaxDist
                else -> haversineMeters
            }
        }

        if (totalPoints < 2 && totalMeters <= 0.0) {
            return Result.failure(IllegalArgumentException("TCX file does not contain enough track points."))
        }

        val idText = firstText(doc, "Id")
        val timeMs = firstTimeMs ?: idText?.let(::parseIsoTimeMs) ?: System.currentTimeMillis()
        val label = firstSport ?: "Workout"
        val title = firstText(doc, "Notes")?.takeIf { it.isNotBlank() && it.length <= 60 } ?: "$label • $fallbackTitle"
        val distanceKm = totalMeters / 1000.0
        val steps = estimateSteps(distanceKm, strideLengthMeters)

        return Result.success(
            ParsedActivity(sourceKey, SOURCE_TCX, title, timeMs, distanceKm, steps, true, totalPoints, label)
        )
    }

    private fun parseKml(
        doc: Document,
        sourceKey: String,
        fallbackTitle: String,
        strideLengthMeters: Float
    ): Result<ParsedActivity> {
        var totalMeters = 0.0
        var totalPoints = 0
        val lineStrings = doc.getElementsByTagName("LineString")
        for (i in 0 until lineStrings.length) {
            val ls = lineStrings.item(i) as? Element ?: continue
            val coordsText = firstText(ls, "coordinates") ?: continue
            val tokens = coordsText.trim().split(Regex("\\s+"))
            var prevLat: Double? = null
            var prevLon: Double? = null
            for (token in tokens) {
                if (token.isBlank()) continue
                val parts = token.split(",")
                if (parts.size < 2) continue
                // KML coordinate order is longitude,latitude[,altitude]
                val lon = parts[0].toDoubleOrNull() ?: continue
                val lat = parts[1].toDoubleOrNull() ?: continue
                totalPoints++
                if (prevLat != null && prevLon != null) {
                    totalMeters += haversineMeters(prevLat, prevLon, lat, lon)
                }
                prevLat = lat
                prevLon = lon
            }
        }

        // Fallback for Google Earth / Maps Timeline KML (<gx:Track> with <gx:coord> "lon lat [alt]")
        if (totalPoints < 2) {
            val allElements = doc.getElementsByTagName("*")
            var prevLat: Double? = null
            var prevLon: Double? = null
            for (i in 0 until allElements.length) {
                val el = allElements.item(i) as? Element ?: continue
                val localTag = el.tagName.substringAfter(':').lowercase()
                if (localTag != "coord") continue
                val parts = el.textContent.trim().split(Regex("\\s+"))
                if (parts.size < 2) continue
                val lon = parts[0].toDoubleOrNull() ?: continue
                val lat = parts[1].toDoubleOrNull() ?: continue
                totalPoints++
                if (prevLat != null && prevLon != null) {
                    totalMeters += haversineMeters(prevLat, prevLon, lat, lon)
                }
                prevLat = lat
                prevLon = lon
            }
        }

        if (totalPoints < 2) {
            return Result.failure(IllegalArgumentException("KML file does not contain enough LineString coordinates."))
        }

        val title = firstText(doc, "name").orEmpty().ifBlank { fallbackTitle }
        val timeMs = firstText(doc, "when")?.let(::parseIsoTimeMs) ?: System.currentTimeMillis()
        val distanceKm = totalMeters / 1000.0
        val steps = estimateSteps(distanceKm, strideLengthMeters)

        return Result.success(
            ParsedActivity(sourceKey, SOURCE_KML, title, timeMs, distanceKm, steps, true, totalPoints, "Route")
        )
    }

    private fun sumLatLonElements(nodes: NodeList): Triple<Double, Int, Long?> {
        var prevLat: Double? = null
        var prevLon: Double? = null
        var meters = 0.0
        var count = 0
        var firstTimeMs: Long? = null

        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element ?: continue
            val lat = el.getAttribute("lat").toDoubleOrNull() ?: continue
            val lon = el.getAttribute("lon").toDoubleOrNull() ?: continue
            count++
            if (firstTimeMs == null) {
                firstTimeMs = firstText(el, "time")?.let(::parseIsoTimeMs)
            }
            if (prevLat != null && prevLon != null) {
                meters += haversineMeters(prevLat, prevLon, lat, lon)
            }
            prevLat = lat
            prevLon = lon
        }
        return Triple(meters, count, firstTimeMs)
    }

    private fun firstText(doc: Document, tag: String): String? {
        val list = doc.getElementsByTagName(tag)
        return if (list.length > 0) list.item(0)?.textContent?.trim() else null
    }

    private fun firstText(el: Element, tag: String): String? {
        val list = el.getElementsByTagName(tag)
        return if (list.length > 0) list.item(0)?.textContent?.trim() else null
    }

    private fun parseIsoTimeMs(raw: String): Long? {
        return try {
            Instant.parse(raw).toEpochMilli()
        } catch (_: Exception) {
            try {
                OffsetDateTime.parse(raw).toInstant().toEpochMilli()
            } catch (_: Exception) {
                null
            }
        }
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_METERS * c
    }

    fun estimateSteps(distanceKm: Double, strideLengthMeters: Float): Long {
        if (distanceKm <= 0.0 || strideLengthMeters <= 0f) return 0L
        return ((distanceKm * 1000.0) / strideLengthMeters.toDouble()).roundToLong()
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
