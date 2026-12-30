package ephyra.shared.ui.format

import android.content.res.Resources
import android.icu.text.ListFormatter
import ephyra.core.Server
import ephyra.shared.R
import java.util.Locale

/** Its address, as short as a person would say it */
fun Server.displayAddress() = addresses.first().substringAfter("://")

/** Names in one text, as people say them: "alice and bob". In the language of the texts, which can be another one than the device's */
fun List<String>.joinLocalized(resources: Resources): String =
    ListFormatter.getInstance(Locale.forLanguageTag(resources.getString(R.string.language))).format(map { it.isolated() })
