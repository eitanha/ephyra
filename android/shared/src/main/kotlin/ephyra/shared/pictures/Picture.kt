package ephyra.shared.pictures

import ephyra.core.Image

/** A picture for Coil to load, at the width in pixels at which it is drawn */
data class Picture(val image: Image, val width: Int) {
    /** Never its URL: a server can move to another address, and its pictures stay the same */
    internal val key = with(image) { "$server/$of/$kind/$tag/$width" }
}
