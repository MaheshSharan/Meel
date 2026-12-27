package app.meel.core.update

/** One line of release notes, ready to draw. */
data class NoteBlock(val text: String, val kind: Kind) {
    enum class Kind { HEADING, BULLET, TEXT }
}

private val link = Regex("\\[([^\\]]+)]\\([^)]*\\)")
private val marks = Regex("\\*\\*|`")

/** The changelog's small share of Markdown: headings, bullets and plain lines. */
fun noteBlocks(notes: String): List<NoteBlock> = notes.lineSequence()
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .map { line ->
        val plain = line.replace(link, "$1").replace(marks, "")
        when {
            plain.startsWith("#") -> NoteBlock(plain.trimStart('#').trim(), NoteBlock.Kind.HEADING)
            plain.startsWith("- ") || plain.startsWith("* ") -> NoteBlock(plain.drop(2).trim(), NoteBlock.Kind.BULLET)
            else -> NoteBlock(plain, NoteBlock.Kind.TEXT)
        }
    }
    .toList()
