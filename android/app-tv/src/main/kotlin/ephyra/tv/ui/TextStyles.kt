package ephyra.tv.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import ephyra.tv.R

private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** The design's text styles, by their role. Whoever uses one gives it a color */
object TextStyles {
    val FormTitle = inter(26.sp, 30.sp, FontWeight.SemiBold).copy(letterSpacing = (-.5).sp)
    val PageTitle = inter(28.sp, 32.sp, FontWeight.SemiBold).copy(letterSpacing = (-.5).sp)
    val SectionTitle = inter(14.sp, 17.sp, FontWeight.SemiBold)
    val Body = inter(11.sp, 16.sp)
    val Status = inter(10.sp, 12.sp)
    val Countdown = inter(9.sp, 11.sp).copy(fontFeatureSettings = "'cv11', 'ss01', 'tnum'")
    val CodeDigit = inter(24.sp, 28.sp, FontWeight.SemiBold)

    val ListTitle = inter(20.sp, 24.sp, FontWeight.SemiBold).copy(letterSpacing = (-.4).sp)
    val YearHeading = inter(17.sp, 21.sp, FontWeight.SemiBold).copy(letterSpacing = (-.2).sp)
    val Badge = inter(8.sp, 10.sp, FontWeight.SemiBold)

    val Eyebrow = inter(9.sp, 11.sp, FontWeight.SemiBold).copy(letterSpacing = 1.sp)
    val FeaturedTitle = inter(44.sp, 46.sp, FontWeight.Bold).copy(letterSpacing = (-1.25).sp)
    val Facts = inter(11.sp, 14.sp)
    val Description = inter(12.sp, 18.sp)

    val CardTitle = inter(13.sp, 15.sp, FontWeight.Bold).copy(letterSpacing = (-.2).sp, textAlign = TextAlign.Center)
    val OpenCardTitle = inter(18.sp, 21.sp, FontWeight.Bold).copy(letterSpacing = (-.2).sp)
    val CardDetail = inter(10.sp, 13.sp, FontWeight.Medium)

    val CardName = inter(11.sp, 14.sp, FontWeight.Medium)
    val CardLine = inter(9.sp, 11.sp)
    val CardText = inter(9.sp, 13.sp)
    val PersonName = inter(10.sp, 13.sp, FontWeight.Medium).copy(textAlign = TextAlign.Center)
    val PersonRole = CardLine.copy(textAlign = TextAlign.Center)
    val PersonInitials = inter(20.sp, 24.sp, FontWeight.SemiBold)

    val SeriesName = inter(18.sp, 22.sp, FontWeight.SemiBold)
    val EpisodeTitle = inter(48.sp, 50.sp, FontWeight.Bold).copy(letterSpacing = (-1.4).sp)
    val DetailsTitle = inter(52.sp, 54.sp, FontWeight.Bold).copy(letterSpacing = (-1.5).sp)
    val FactName = inter(9.sp, 12.sp)
    val Fact = inter(11.sp, 15.sp)

    val MenuTitle = inter(13.sp, 16.sp, FontWeight.SemiBold)
    val MenuDetail = inter(10.sp, 13.sp)
    val MenuLine = inter(12.sp, 15.sp, FontWeight.Medium)
    val MenuSelected = inter(9.sp, 12.sp, FontWeight.SemiBold)

    val PlayerTitle = inter(16.sp, 20.sp, FontWeight.SemiBold)
    val PlayerSubtitle = inter(14.sp, 18.sp, FontWeight.Medium)
    val PlayerTime = inter(13.sp, 16.sp, FontWeight.Medium).copy(fontFeatureSettings = "'cv11', 'ss01', 'tnum'")
    val PlayerButton = PlayerSubtitle
    val SeekTime = inter(14.sp, 18.sp, FontWeight.SemiBold).copy(fontFeatureSettings = "'cv11', 'ss01', 'tnum'")
    val Paused = inter(15.sp, 20.sp, FontWeight.SemiBold)
    val PausedEpisode = inter(22.sp, 28.sp, FontWeight.SemiBold).copy(letterSpacing = (-.3).sp)
    val ProblemTitle = inter(24.sp, 29.sp, FontWeight.SemiBold).copy(letterSpacing = (-.2).sp, textAlign = TextAlign.Center)
    val ProblemText = inter(13.sp, 18.sp).copy(textAlign = TextAlign.Center)

    val Tab = inter(12.sp, 15.sp, FontWeight.Medium)
    val CurrentTab = inter(12.sp, 15.sp, FontWeight.SemiBold)

    val AvatarLetter = inter(34.sp, 34.sp, FontWeight.SemiBold)
    val BarAvatarLetter = inter(10.sp, 10.sp, FontWeight.SemiBold)
    val UserName = inter(13.sp, 16.sp, FontWeight.Medium)
    val ServerName = inter(11.sp, 14.sp, FontWeight.Medium)
    val ServerDetail = inter(11.sp, 14.sp)

    val FieldLabel = inter(10.sp, 12.sp, FontWeight.Medium)
    val FieldText = inter(13.sp, 16.sp)
    val FieldHint = inter(10.sp, 13.sp)
    val PrimaryButton = inter(12.sp, 15.sp, FontWeight.SemiBold)
    val GlassButton = inter(12.sp, 15.sp, FontWeight.Medium)
    val MediumButton = inter(11.sp, 14.sp, FontWeight.Medium)
    val SmallButton = inter(10.sp, 12.sp, FontWeight.Medium)
}

private fun inter(size: TextUnit, line: TextUnit, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontSize = size,
    lineHeight = line,
    fontWeight = weight,
    fontFamily = Inter,
    fontFeatureSettings = "'cv11', 'ss01'",
)
