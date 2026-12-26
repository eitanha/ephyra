package ephyra.shared.pictures

import ephyra.core.VideoPreviews

/** A sheet of previews for Coil to load. The first [number] is 0. Only the user's session knows [where] it is */
class SheetPicture(private val of: VideoPreviews, private val number: Int, val where: suspend () -> Download) {
    internal val key = "${of.serverId}/${of.versionId}/previews/${of.width}/${of.count}/${of.intervalMs}/$number"
}
