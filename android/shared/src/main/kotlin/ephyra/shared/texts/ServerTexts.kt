package ephyra.shared.texts

import ephyra.core.Server

/** Its address, as short as a person would say it */
fun Server.place() = addresses.first().substringAfter("://")
