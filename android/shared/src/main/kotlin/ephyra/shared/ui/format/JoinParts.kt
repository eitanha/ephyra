package ephyra.shared.ui.format

import java.text.Bidi

private const val DOT = " · "

/** Unicode's marks around a text that has a direction of its own. They are never drawn */
private const val ISOLATE = '\u2068'
private const val END_ISOLATE = '\u2069'

/** Puts the parts of a line together that there are */
fun joinParts(vararg parts: String?) = parts.filterNotNull().filter { it.isNotEmpty() }.joinToString(DOT) { it.isolated() }

/** Such as "Crime, Drama" */
fun List<String>.joinList() = joinToString { it.isolated() }

/** Keeps a Hebrew or Arabic text from taking the number after it to its other side. Any other text needs no marks, and is drawn faster without */
fun String.isolated() = if (Bidi.requiresBidi(toCharArray(), 0, length)) "$ISOLATE$this$END_ISOLATE" else this
