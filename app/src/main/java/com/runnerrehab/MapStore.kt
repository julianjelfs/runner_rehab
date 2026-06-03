package com.runnerrehab

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Properties
import java.util.UUID

object MapStore {
    private const val MAP_DIR_NAME = "maps"
    private const val META_FILE_NAME = "meta.properties"
    private const val RAW_FILE_NAME = "route.gpx"
    private const val POINTS_FILE_NAME = "route_points.csv"

    private val state = MutableStateFlow(MapUiState())
    private var initialized = false

    val uiState: StateFlow<MapUiState> = state.asStateFlow()

    fun init(context: Context) {
        if (initialized) {
            return
        }

        initialized = true
        reload(context)
    }

    fun reload(context: Context) {
        val maps = loadMaps(context)

        state.value = MapUiState(
            maps = maps,
        )
    }

    fun renameMap(context: Context, mapId: String, newName: String) {
        val mapDir = mapDirectory(context, mapId)
        val metaFile = File(mapDir, META_FILE_NAME)
        val properties = loadProperties(metaFile)
        properties.setProperty("name", newName)
        writeProperties(metaFile, properties)
        reload(context)
    }

    fun deleteMap(context: Context, mapId: String) {
        val mapDir = mapDirectory(context, mapId)
        if (mapDir.exists()) {
            mapDir.deleteRecursively()
        }

        reload(context)
    }

    suspend fun importMap(context: Context, sourceUri: Uri, mapName: String) = withContext(Dispatchers.IO) {
        val gpxBytes = context.contentResolver.openInputStream(sourceUri)?.use { input ->
            input.readBytes()
        } ?: throw IOException("Could not open GPX file")

        val parsedRoute = parseGpxRoute(gpxBytes)
        val mapId = UUID.randomUUID().toString()
        val mapDir = mapDirectory(context, mapId)
        if (!mapDir.exists() && !mapDir.mkdirs()) {
            throw IOException("Could not create map storage")
        }

        File(mapDir, RAW_FILE_NAME).outputStream().use { output ->
            output.write(gpxBytes)
        }

        File(mapDir, POINTS_FILE_NAME).outputStream().bufferedWriter().use { writer ->
            parsedRoute.points.forEach { point ->
                writer.append(point.latitude.toString())
                writer.append(',')
                writer.append(point.longitude.toString())
                writer.append('\n')
            }
        }

        val properties = Properties().apply {
            setProperty("id", mapId)
            setProperty("name", mapName)
            setProperty("importedAtEpochMs", System.currentTimeMillis().toString())
        }
        writeProperties(File(mapDir, META_FILE_NAME), properties)

        reload(context)
    }

    private fun loadMaps(context: Context): List<StoredMap> {
        val mapsDir = mapsDirectory(context)
        if (!mapsDir.exists()) {
            return emptyList()
        }

        return mapsDir.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { mapDir ->
                val metaFile = File(mapDir, META_FILE_NAME)
                val pointsFile = File(mapDir, POINTS_FILE_NAME)
                if (!metaFile.exists() || !pointsFile.exists()) {
                    return@mapNotNull null
                }

                val properties = loadProperties(metaFile)
                val id = properties.getProperty("id") ?: mapDir.name
                val name = properties.getProperty("name") ?: id
                val importedAtEpochMs = properties.getProperty("importedAtEpochMs")?.toLongOrNull() ?: 0L
                val points = loadPoints(pointsFile)

                StoredMap(
                    id = id,
                    name = name,
                    importedAtEpochMs = importedAtEpochMs,
                    points = points,
                )
            }
            ?.sortedByDescending { it.importedAtEpochMs }
            ?: emptyList()
    }

    private fun loadPoints(pointsFile: File): List<MapRoutePoint> {
        return pointsFile.readLines()
            .map { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) {
                    throw IllegalArgumentException("Stored map contains an empty route point")
                }

                val parts = trimmed.split(',')
                if (parts.size != 2) {
                    throw IllegalArgumentException("Stored map contains a malformed route point")
                }

                val latitude = parts[0].toDoubleOrNull()
                    ?: throw IllegalArgumentException("Stored map contains an invalid latitude")
                val longitude = parts[1].toDoubleOrNull()
                    ?: throw IllegalArgumentException("Stored map contains an invalid longitude")
                MapRoutePoint(latitude = latitude, longitude = longitude)
            }
    }

    private fun mapsDirectory(context: Context): File = File(context.filesDir, MAP_DIR_NAME)

    private fun mapDirectory(context: Context, mapId: String): File = File(mapsDirectory(context), mapId)

    private fun loadProperties(file: File): Properties {
        return FileInputStream(file).use { input ->
            Properties().apply { load(input) }
        }
    }

    private fun writeProperties(file: File, properties: Properties) {
        FileOutputStream(file).use { output ->
            properties.store(output, null)
        }
    }
}
