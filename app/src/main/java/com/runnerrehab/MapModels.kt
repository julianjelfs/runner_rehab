package com.runnerrehab

data class MapRoutePoint(
    val latitude: Double,
    val longitude: Double,
)

data class StoredMap(
    val id: String,
    val name: String,
    val importedAtEpochMs: Long,
    val points: List<MapRoutePoint>,
)

data class MapUiState(
    val maps: List<StoredMap> = emptyList(),
)
