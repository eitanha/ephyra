package ephyra.mobile.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import ephyra.shared.look.inter

/** The design's text styles, by their role. Whoever uses one gives it a color */
object TextStyles {
    val PageTitle = inter(28.sp, 34.sp, FontWeight.SemiBold).copy(letterSpacing = (-.5).sp)
    val Body = inter(15.sp, 22.sp)
    val Message = Body.copy(textAlign = TextAlign.Center)
    val Notice = inter(14.sp, 19.sp)

    val UserName = inter(16.sp, 21.sp, FontWeight.Medium)
    val UserServer = inter(14.sp, 18.sp)
    val AvatarLetter = inter(38.sp, 38.sp, FontWeight.SemiBold)
    val ServerName = inter(16.sp, 21.sp, FontWeight.Medium)
    val ServerDetail = inter(14.sp, 18.sp, time = true)

    val FieldLabel = inter(14.sp, 18.sp, FontWeight.Medium)
    val FieldText = inter(16.sp, 22.sp)
    val FieldHint = inter(14.sp, 20.sp)
    val CodeDigit = inter(30.sp, 36.sp, FontWeight.SemiBold, time = true)
    val Status = inter(14.sp, 18.sp, time = true)

    val LargeButton = inter(16.sp, 20.sp, FontWeight.Medium)
    val MediumButton = inter(15.sp, 20.sp, FontWeight.Medium)
    val SmallButton = inter(14.sp, 18.sp, FontWeight.Medium)
}
