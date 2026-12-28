package app.meel.core.design

/** Every bar that holds something, in the words of its bubble, for a screen reader. */
internal fun spokenBars(values: List<Double>, tip: (Int) -> Tip, nothing: String): String {
    val said = values.indices.filter { values[it] > 0 }.map { i -> tip(i).let { if (it.note.isEmpty()) it.value else "${it.note}: ${it.value}" } }
    return if (said.isEmpty()) nothing else said.joinToString(", ")
}

/** A line has too many points to read out, so its range and where it ends are said. */
internal fun spokenLine(line: Line, scale: Scale, nothing: String, range: String): String {
    if (line.values.isEmpty()) return nothing.format(line.name)
    fun say(value: Float) = scale.text(value).ifEmpty { axisNumber(value.toDouble()) }
    return range.format(line.name, say(line.values.min()), say(line.values.max()), say(line.values.last()))
}
