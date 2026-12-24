package ephyra.shared.pictures

import ephyra.core.Image
import ephyra.core.ImageKind

/** A picture for Coil to load, at the width in pixels at which it is drawn */
data class Picture(val image: Image, val width: Int) {
    /** Never its URL: a server can move to another address, and its pictures stay the same */
    internal val key = with(image) { "$server/$of/${kind.name()}/$tag/$width" }
}

/** Saved pictures are found by this, also by later versions of the app. The kind's own text differs from one start to the next */
private fun ImageKind.name() = when (this) {
    ImageKind.Poster -> "poster"
    ImageKind.Backdrop -> "backdrop"
    ImageKind.Logo -> "logo"
    is ImageKind.Chapter -> "chapter-$index"
    ImageKind.User -> "user"
}
