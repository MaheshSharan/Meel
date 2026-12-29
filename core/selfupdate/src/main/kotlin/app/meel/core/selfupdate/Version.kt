package app.meel.core.selfupdate

private val pattern = Regex("(\\d+)\\.(\\d+)(?:\\.(\\d+))?")

/** True when [version] is an x.y or x.y.z above [installed]. Anything else is never offered. */
fun isNewer(version: String, installed: String): Boolean {
    val new = parts(version) ?: return false
    val old = parts(installed) ?: return false
    val first = new.indices.firstOrNull { new[it] != old[it] } ?: return false
    return new[first] > old[first]
}

private fun parts(version: String): List<Int>? =
    pattern.matchEntire(version)?.groupValues?.drop(1)?.map { if (it.isEmpty()) 0 else it.toIntOrNull() ?: return null }
