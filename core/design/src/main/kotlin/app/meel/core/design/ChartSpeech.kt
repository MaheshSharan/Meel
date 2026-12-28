package app.meel.core.design

/** Every bar that holds something, in the words of its bubble, for a screen reader. */
internal fun spokenBars(values: List<Double>, tip: (Int) -> Tip): String {
    val said = values.indices.filter { values[it] > 0 }.map { i -> tip(i).let { if (it.note.isEmpty()) it.value else "${it.note}: ${it.value}" } }
    return if (said.isEmpty()) "Nothing yet" else said.joinToString(", ")
}

/** A line has too many points to read out, so its range and where it ends are said. */
internal fun spokenLine(line: Line, scale: Scale): String {
    if (line.values.isEmpty()) return "${line.name}: nothing yet"
    fun say(value: Float) = scale.text(value).ifEmpty { axisNumber(value.toDouble()) }
    return "${line.name}: between ${say(line.values.min())} and ${say(line.values.max())}, ending at ${say(line.values.last())}"
}
