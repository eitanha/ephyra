package ephyra.tv.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ephyra.tv.ui.AvatarColors
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles

/** A user's first letter. Their [place] among the users chooses the color, so neighbours always differ */
@Composable
fun Avatar(name: String, place: Int, modifier: Modifier = Modifier) {
    val (ground, letter) = AvatarColors[place % AvatarColors.size]

    Box(modifier.size(92.dp).background(ground, CircleShape), Alignment.Center) {
        Label(firstLetter(name), TextStyles.AvatarLetter, letter)
    }
}

/** A whole one: a letter outside of the common alphabets, or an emoji, is two `Char`s */
private fun firstLetter(name: String) =
    if (name.isEmpty()) "" else String(Character.toChars(name.codePointAt(0))).uppercase()
