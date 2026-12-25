package app.meel.core.model

data class Position(val latitude: Double, val longitude: Double)

/** A way worth going again. */
data class SavedRoute(val id: Long, val name: String, val distanceM: Double)
