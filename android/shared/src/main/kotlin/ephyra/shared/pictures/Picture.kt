package ephyra.shared.pictures

import ephyra.core.Image

/** A picture for Coil to load, at the width in pixels at which it is drawn */
data class Picture(val image: Image, val width: Int) {
    /**
     * Saved pictures are found by this, also by later versions of the app. Never their URL: a server can move to another
     * address, and its pictures stay the same
     */
    internal val key = "${image.server}/${image.id}/$width"
}
