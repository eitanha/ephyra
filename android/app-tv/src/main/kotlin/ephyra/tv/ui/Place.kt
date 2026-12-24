package ephyra.tv.ui

import androidx.compose.runtime.saveable.listSaver

/** Where the remote is in a list. Not a state, so moving the remote rebuilds nothing */
class Place(key: String = "", index: Int = 0) {
    var key = key
        private set
    var index = index
        private set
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

/** The [Place] of each of a page's lists, by the list's name */
class Places private constructor(private val places: MutableMap<String, Place>) {
    constructor() : this(mutableMapOf())

    operator fun get(list: String) = places.getOrPut(list, ::Place)

    companion object {
        val Saver = listSaver<Places, Any>(
            save = { it.places.flatMap { (list, place) -> listOf(list, place.key, place.index) } },
            restore = { saved ->
                val places = saved.chunked(3) { (list, key, index) -> list as String to Place(key as String, index as Int) }
                Places(places.toMap(mutableMapOf()))
            },
        )
    }
}
