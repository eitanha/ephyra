package ephyra.shared.texts

import android.icu.text.ListFormatter
import ephyra.core.Server

/** Its address, as short as a person would say it */
fun Server.place() = addresses.first().substringAfter("://")

/** Names in one text, as people say them: "alice and bob" */
fun List<String>.together(): String = ListFormatter.getInstance().format(this)
