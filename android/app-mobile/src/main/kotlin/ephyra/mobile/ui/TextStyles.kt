package ephyra.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ephyra.shared.ui.theme.inter

/** The design's text styles, by their role. Whoever uses one gives it a color */
object TextStyles {
    val PageTitle = inter(28.sp, 34.sp, FontWeight.SemiBold).copy(letterSpacing = (-.5).sp)
    val Body = inter(15.sp, 22.sp)
    val Message = Body.copy(textAlign = TextAlign.Center)
    val Notice = inter(14.sp, 19.sp)

    val BarServer = inter(17.sp, 22.sp, FontWeight.SemiBold)
    val BarTab = inter(14.sp, 18.sp, FontWeight.Medium)
    val LargeBarTab = inter(15.sp, 20.sp, FontWeight.Medium)
    val BarLetter = inter(14.sp, 14.sp, FontWeight.SemiBold)
    val LargeBarLetter = inter(15.sp, 15.sp, FontWeight.SemiBold)

    val SectionTitle = inter(18.sp, 24.sp, FontWeight.SemiBold).copy(letterSpacing = (-.3).sp)
    val LargeSectionTitle = inter(20.sp, 26.sp, FontWeight.SemiBold).copy(letterSpacing = (-.3).sp)
    val SeeAll = inter(14.sp, 18.sp)
    val PosterTitle = inter(13.sp, 17.sp, FontWeight.Medium)
    val CardTitle = inter(14.sp, 18.sp, FontWeight.Medium)
    val CardDetail = inter(12.sp, 15.sp)
    val LargeCardTitle = inter(15.sp, 20.sp, FontWeight.Medium)
    val LargeCardDetail = inter(13.sp, 17.sp)

    val CardAbout = inter(13.sp, 20.sp)
    val PersonName = inter(13.sp, 17.sp, FontWeight.Medium).copy(textAlign = TextAlign.Center)
    val PersonRole = CardDetail.copy(textAlign = TextAlign.Center)
    val Initials = inter(24.sp, 30.sp, FontWeight.SemiBold)
    val SmallChip = inter(13.sp, 18.sp, FontWeight.Medium)

    val PageDetail = inter(13.sp, 18.sp)
    val LargePageTitle = inter(36.sp, 42.sp, FontWeight.Bold).copy(letterSpacing = (-.9).sp)
    val LargePageDetail = inter(15.sp, 20.sp)
    val Heading = inter(20.sp, 26.sp, FontWeight.SemiBold).copy(letterSpacing = (-.4).sp)
    val MessageTitle = Heading.copy(textAlign = TextAlign.Center)
    val Badge = inter(12.sp, 14.sp, FontWeight.SemiBold)
    val PanelTitle = inter(15.sp, 20.sp, FontWeight.SemiBold)
    val PanelLine = inter(15.sp, 20.sp)
    val PanelDetail = inter(13.sp, 18.sp)
    val Selected = inter(11.sp, 16.sp, FontWeight.SemiBold)

    val GroupTitle = inter(13.sp, 18.sp, FontWeight.SemiBold)
    val SettingName = inter(16.sp, 21.sp, FontWeight.Medium)
    val SettingValue = inter(15.sp, 20.sp)

    val PlayerTitle = inter(18.sp, 22.sp, FontWeight.SemiBold).copy(letterSpacing = (-.2).sp)
    val LargePlayerTitle = inter(22.sp, 28.sp, FontWeight.SemiBold).copy(letterSpacing = (-.2).sp)
    val PlayerDetail = inter(13.sp, 16.sp, FontWeight.Medium, hasTabularDigits = true)
    val LargePlayerDetail = inter(15.sp, 20.sp, FontWeight.Medium, hasTabularDigits = true)
    val PlayerTime = inter(14.sp, 18.sp, FontWeight.Medium, hasTabularDigits = true)
    val SeekTime = inter(13.sp, 17.sp, FontWeight.SemiBold, hasTabularDigits = true)
    val PlayerSign = inter(14.sp, 18.sp, FontWeight.SemiBold, hasTabularDigits = true)
    val SkipNumber = inter(12.sp, 12.sp, FontWeight.Bold)

    val Eyebrow = inter(12.sp, 16.sp, FontWeight.SemiBold).copy(letterSpacing = 1.4.sp)
    val ItemTitle = inter(38.sp, 42.sp, FontWeight.Bold).copy(letterSpacing = (-1).sp)
    val LargeItemTitle = inter(52.sp, 56.sp, FontWeight.Bold).copy(letterSpacing = (-1.4).sp)
    val Facts = inter(13.sp, 16.sp)
    val LargeFacts = inter(14.sp, 18.sp)
    val Overview = inter(16.sp, 24.sp)
    val DetailsTitle = inter(40.sp, 44.sp, FontWeight.Bold).copy(letterSpacing = (-1.1).sp)
    val SeriesName = inter(18.sp, 24.sp, FontWeight.SemiBold)
    val FactName = inter(12.sp, 16.sp)
    val Fact = inter(14.sp, 20.sp)

    val UserName = inter(16.sp, 21.sp, FontWeight.Medium)
    val UserServer = inter(14.sp, 18.sp)
    val AvatarLetter = inter(38.sp, 38.sp, FontWeight.SemiBold)
    val ServerName = inter(16.sp, 21.sp, FontWeight.Medium)
    val ServerDetail = inter(14.sp, 18.sp, hasTabularDigits = true)

    val FieldLabel = inter(14.sp, 18.sp, FontWeight.Medium)
    val FieldText = inter(16.sp, 22.sp)
    val FieldHint = inter(14.sp, 20.sp)
    val CodeDigit = inter(30.sp, 36.sp, FontWeight.SemiBold, hasTabularDigits = true)
    val Status = inter(14.sp, 18.sp, hasTabularDigits = true)

    val LargeButton = inter(16.sp, 20.sp, FontWeight.Medium)
    val MediumButton = inter(15.sp, 20.sp, FontWeight.Medium)
    val SmallButton = inter(14.sp, 18.sp, FontWeight.Medium)
}

/** How high these are under each other, however big the user has made the text */
@Composable
fun heightOf(vararg lines: TextStyle): Dp = LocalDensity.current.heightOf(*lines)

/** Android makes big text grow less than small text. So a line grows with the letters in it, as Compose draws it, and not by its own height */
fun Density.heightOf(vararg lines: TextStyle): Dp =
    lines.fold(0.dp) { height, line -> height + line.fontSize.toDp() * line.lineHeight.value / line.fontSize.value }
