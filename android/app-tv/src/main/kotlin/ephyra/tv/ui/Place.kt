package ephyra.tv.ui

import androidx.compose.runtime.saveable.listSaver

/** Where the remote is in a list. Not a state, so moving the remote rebuilds nothing */
class Place(private var key: String = "", private var index: Int = 0) {
    var inside = true

    class Start(val index: Int, val focus: Boolean)

    fun set(key: String, index: Int) {
        this.key = key
        this.index = index
    }

    /** Where to go on in a new list: at the same item, or at the one that took its place */
    fun startIn(keys: List<String>): Start {
        val same = keys.indexOf(key)
        val index = if (same >= 0) same else index.coerceIn(0, maxOf(0, keys.lastIndex))
        return Start(index, inside)
    }

    companion object {
        val Saver = listSaver<Place, Any>(
            save = { listOf(it.key, it.index) },
            restore = { (key, index) -> Place(key as String, index as Int) },
        )
    }
}
