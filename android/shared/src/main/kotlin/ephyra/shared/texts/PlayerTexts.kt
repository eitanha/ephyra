package ephyra.shared.texts

import androidx.annotation.StringRes
import ephyra.core.Kind
import ephyra.shared.R

/** Says that this cannot play. Null when it is not even known what it is */
@StringRes
fun cannotPlay(kind: Kind?) = when (kind) {
    Kind.MOVIE -> R.string.player_problem_movie
    Kind.EPISODE -> R.string.player_problem_episode
    else -> R.string.player_problem
}
