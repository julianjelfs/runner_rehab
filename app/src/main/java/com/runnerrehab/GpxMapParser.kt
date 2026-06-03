package com.runnerrehab

import android.util.Xml
import java.io.ByteArrayInputStream
import org.xmlpull.v1.XmlPullParser

data class ParsedGpxRoute(
    val points: List<MapRoutePoint>,
)

fun parseGpxRoute(gpxBytes: ByteArray): ParsedGpxRoute {
    val parser = Xml.newPullParser()
    parser.setInput(ByteArrayInputStream(gpxBytes), Charsets.UTF_8.name())

    val points = mutableListOf<MapRoutePoint>()
    var containerTag: String? = null
    var routeCount = 0

    while (parser.eventType != XmlPullParser.END_DOCUMENT) {
        when (parser.eventType) {
            XmlPullParser.START_TAG -> when (parser.name) {
                "rte" -> {
                    routeCount += 1
                    if (routeCount > 1 || containerTag != null) {
                        throw IllegalArgumentException("GPX must contain exactly one route or track")
                    }
                    containerTag = "rte"
                }

                "trk" -> {
                    routeCount += 1
                    if (routeCount > 1 || containerTag != null) {
                        throw IllegalArgumentException("GPX must contain exactly one route or track")
                    }
                    containerTag = "trk"
                }

                "rtept" -> if (containerTag == "rte") {
                    points += readPoint(parser)
                }

                "trkpt" -> if (containerTag == "trk") {
                    points += readPoint(parser)
                }
            }

            XmlPullParser.END_TAG -> when (parser.name) {
                "rte", "trk" -> containerTag = null
            }
        }

        parser.next()
    }

    if (points.isEmpty()) {
        throw IllegalArgumentException("GPX file does not contain any route points")
    }

    return ParsedGpxRoute(points = points)
}

private fun readPoint(parser: XmlPullParser): MapRoutePoint {
    val latitude = parser.getAttributeValue(null, "lat")?.toDoubleOrNull()
        ?: throw IllegalArgumentException("GPX point is missing latitude")
    val longitude = parser.getAttributeValue(null, "lon")?.toDoubleOrNull()
        ?: throw IllegalArgumentException("GPX point is missing longitude")
    return MapRoutePoint(latitude = latitude, longitude = longitude)
}

