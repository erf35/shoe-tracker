package com.example.shoetracker.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteFileParserTest {

    @Test
    fun `parse GPX multi-segment track does not bridge gaps between segments`() {
        val gpx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1">
              <trk>
                <name>Morning Park Walk</name>
                <type>walking</type>
                <trkseg>
                  <trkpt lat="50.0000" lon="14.0000"><time>2026-12-01T08:00:00Z</time></trkpt>
                  <trkpt lat="50.0090" lon="14.0000"><time>2026-12-01T08:15:00Z</time></trkpt>
                </trkseg>
                <trkseg>
                  <trkpt lat="50.0500" lon="14.0000"><time>2026-12-01T09:00:00Z</time></trkpt>
                  <trkpt lat="50.0590" lon="14.0000"><time>2026-12-01T09:15:00Z</time></trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val result = RouteFileParser.parse(gpx.toByteArray(), "park.gpx", 0.76f)
        assertTrue(result.isSuccess)
        val activity = result.getOrThrow()
        assertEquals(RouteFileParser.SOURCE_GPX, activity.sourceType)
        assertEquals("Morning Park Walk", activity.title)
        assertEquals(4, activity.pointCount)
        // Two ~1.00 km segments (gap of ~4.5 km must NOT be counted)
        assertEquals(2.0, activity.distanceKm, 0.05)
        assertTrue(activity.stepsEstimated)
        assertTrue(activity.steps in 2500L..2750L)
    }

    @Test
    fun `parse GPX falls back to rtept when no trkpt present`() {
        val gpx = """
            <gpx version="1.1">
              <rte>
                <name>Planned Route</name>
                <rtept lat="50.0000" lon="14.0000" />
                <rtept lat="50.0090" lon="14.0000" />
              </rte>
            </gpx>
        """.trimIndent()

        val activity = RouteFileParser.parse(gpx.toByteArray(), "route.gpx", 0.80f).getOrThrow()
        assertEquals("Planned Route", activity.title)
        assertEquals(2, activity.pointCount)
        assertEquals(1.0, activity.distanceKm, 0.03)
    }

    @Test
    fun `parse TCX prefers DistanceMeters and extracts sport label`() {
        val tcx = """
            <TrainingCenterDatabase>
              <Activities>
                <Activity Sport="Running">
                  <Id>2026-12-10T07:00:00Z</Id>
                  <Lap>
                    <Track>
                      <Trackpoint>
                        <Time>2026-12-10T07:00:00Z</Time>
                        <DistanceMeters>0.0</DistanceMeters>
                      </Trackpoint>
                      <Trackpoint>
                        <Time>2026-12-10T07:25:00Z</Time>
                        <DistanceMeters>5200.0</DistanceMeters>
                      </Trackpoint>
                    </Track>
                  </Lap>
                </Activity>
              </Activities>
            </TrainingCenterDatabase>
        """.trimIndent()

        val activity = RouteFileParser.parse(tcx.toByteArray(), "tempo.tcx", 1.04f).getOrThrow()
        assertEquals(RouteFileParser.SOURCE_TCX, activity.sourceType)
        assertEquals("Running", activity.activityLabel)
        assertEquals(5.2, activity.distanceKm, 0.001)
        assertEquals(5000L, activity.steps)
    }

    @Test
    fun `parse TCX falls back to trackpoint coordinates when DistanceMeters absent`() {
        val tcx = """
            <TrainingCenterDatabase>
              <Activities>
                <Activity Sport="Walking">
                  <Id>2026-12-11T10:00:00Z</Id>
                  <Lap>
                    <Track>
                      <Trackpoint>
                        <Position><LatitudeDegrees>50.0000</LatitudeDegrees><LongitudeDegrees>14.0000</LongitudeDegrees></Position>
                      </Trackpoint>
                      <Trackpoint>
                        <Position><LatitudeDegrees>50.0090</LatitudeDegrees><LongitudeDegrees>14.0000</LongitudeDegrees></Position>
                      </Trackpoint>
                    </Track>
                  </Lap>
                </Activity>
              </Activities>
            </TrainingCenterDatabase>
        """.trimIndent()

        val activity = RouteFileParser.parse(tcx.toByteArray(), "walk.tcx", 0.76f).getOrThrow()
        assertEquals(1.0, activity.distanceKm, 0.03)
    }

    @Test
    fun `parse KML uses longitude then latitude coordinate order`() {
        val kml = """
            <kml>
              <Document>
                <name>River Trail</name>
                <Placemark>
                  <LineString>
                    <coordinates>
                      14.0000,50.0000,200 14.0000,50.0090,205
                    </coordinates>
                  </LineString>
                </Placemark>
              </Document>
            </kml>
        """.trimIndent()

        val activity = RouteFileParser.parse(kml.toByteArray(), "trail.kml", 0.76f).getOrThrow()
        assertEquals(RouteFileParser.SOURCE_KML, activity.sourceType)
        assertEquals("River Trail", activity.title)
        assertEquals(1.0, activity.distanceKm, 0.03)
    }

    @Test
    fun `parse KML falls back to gx coord track format`() {
        val kml = """
            <kml xmlns:gx="http://www.google.com/kml/ext/2.2">
              <Document>
                <name>Maps Flat Path</name>
                <gx:Track>
                  <gx:coord>14.0000 50.0000 200</gx:coord>
                  <gx:coord>14.0000 50.0090 201</gx:coord>
                </gx:Track>
              </Document>
            </kml>
        """.trimIndent()

        val activity = RouteFileParser.parse(kml.toByteArray(), "flat.kml", 0.76f).getOrThrow()
        assertEquals(RouteFileParser.SOURCE_KML, activity.sourceType)
        assertEquals("Maps Flat Path", activity.title)
        assertEquals(2, activity.pointCount)
        assertEquals(1.0, activity.distanceKm, 0.03)
    }

    @Test
    fun `parse rejects empty or invalid XML and sha256 is deterministic`() {
        assertTrue(RouteFileParser.parse(ByteArray(0), "empty.gpx", 0.76f).isFailure)
        assertTrue(RouteFileParser.parse("<broken".toByteArray(), "bad.gpx", 0.76f).isFailure)

        val h1 = RouteFileParser.sha256Hex("abc".toByteArray())
        val h2 = RouteFileParser.sha256Hex("abc".toByteArray())
        val h3 = RouteFileParser.sha256Hex("xyz".toByteArray())
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
        assertEquals(0L, RouteFileParser.estimateSteps(0.0, 0.76f))
        assertEquals(1000L, RouteFileParser.estimateSteps(0.76, 0.76f))
    }
}
