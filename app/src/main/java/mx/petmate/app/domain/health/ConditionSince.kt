package mx.petmate.app.domain.health

/** La fecha "desde cuando" de una condicion y el resto de sus notas. */
data class ConditionNotes(val since: String?, val notes: String)

/**
 * "Desde cuando" de una condicion (spec 008, T-010 y R-07). El backend no tiene ese campo, asi que viaja como
 * primera linea de las notas, `Desde: dd/MM/aaaa`. En la app la fecha se maneja como `aaaa-MM-dd`.
 */
object ConditionSince {

    private val LINE = Regex("^Desde: (\\d{2})/(\\d{2})/(\\d{4})(?:\\n|$)")
    private val ISO = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")

    fun compose(since: String?, notes: String): String {
        val match = since?.let { ISO.matchEntire(it) } ?: return notes.trim()
        val (year, month, day) = match.destructured
        return listOf("Desde: $day/$month/$year", notes.trim()).filter { it.isNotEmpty() }.joinToString("\n")
    }

    fun split(stored: String?): ConditionNotes {
        val text = stored.orEmpty()
        val match = LINE.find(text) ?: return ConditionNotes(null, text)
        val (day, month, year) = match.destructured
        return ConditionNotes("$year-$month-$day", text.substring(match.range.last + 1))
    }
}
