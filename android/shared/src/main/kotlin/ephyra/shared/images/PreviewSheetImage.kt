package ephyra.shared.images

import ephyra.core.VideoPreviews

/** A sheet of previews for Coil to load. The first [index] is 0. [resolve] finds out where it is, which only the user's session knows */
class PreviewSheetImage(private val previews: VideoPreviews, private val index: Int, val resolve: suspend () -> ImageLocation) {
    internal val key = "${previews.serverId}/${previews.versionId}/previews/${previews.width}/${previews.count}/${previews.interval.toMillis()}/$index"
}
