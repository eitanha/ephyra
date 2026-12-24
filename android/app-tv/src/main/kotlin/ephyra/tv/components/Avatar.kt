package ephyra.tv.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.core.Account
import ephyra.tv.ui.AvatarColors
import ephyra.tv.ui.Label
import ephyra.tv.ui.Picture
import ephyra.tv.ui.TextStyles

/** How big a user's picture is */
enum class AvatarSize(val side: Dp, val letter: TextStyle) {
    Bar(24.dp, TextStyles.BarAvatarLetter),
    Large(92.dp, TextStyles.AvatarLetter),
}

/**
 * A user's picture, or their first letter until it is there. Their [place] among the users chooses the letter's color, so
 * neighbours always differ.
 */
@Composable
fun Avatar(account: Account, place: Int, size: AvatarSize = AvatarSize.Large, modifier: Modifier = Modifier) {
    val (ground, letter) = AvatarColors[place % AvatarColors.size]

    Box(modifier.size(size.side).background(ground, CircleShape), Alignment.Center) {
        Label(firstLetter(account.name), size.letter, letter)
        account.picture?.let { Picture(it, DpSize(size.side, size.side), Modifier.fillMaxSize().clip(CircleShape)) }
    }
}

/** A whole one: a letter outside of the common alphabets, or an emoji, is two `Char`s */
private fun firstLetter(name: String) =
    if (name.isEmpty()) "" else String(Character.toChars(name.codePointAt(0))).uppercase()
