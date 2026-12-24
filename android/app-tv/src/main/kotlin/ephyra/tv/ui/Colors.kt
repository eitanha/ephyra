package ephyra.tv.ui

import androidx.compose.ui.graphics.Color

/** The design's colors, by their role */
object Colors {
    val Ground = Color(0xFF0A0A0B)

    /** From the middle of Who's watching to its edges, which are [Ground] */
    val Glow = Color(0xFF1E1C22)
    val GlowEdge = Color(0xFF121115)
    val Surface = Color(0xFF17171A)

    /** The grey shapes of a page that loads, and a card without its picture */
    val Shape = Surface
    val Line = Color(0xFF232326)

    val Text = Color(0xFFF2F2F3)
    val Label = Color(0xFFB5B5BA)
    val Detail = Color(0xFF8F8F96)
    val Secondary = Color(0xFFA0A0A6)
    val Faint = Color(0xFF7D7D84)
    val Accent = Color(0xFFAA5CC3)
    val Problem = Color(0xFFF2A0A6)
    val Eyebrow = Color(0xFFC990DD)
    val Description = Color(0xFFC9C9CD)
    val CardDetail = Color(0xFFE4E4E6)

    val Progress = Color(0xFFB768D1)
    val ProgressLine = Color.White.copy(alpha = .28f)

    val Focus = Color.White
    val FocusHalo = Color.White.copy(alpha = .28f)

    val Primary = Color(0xFFF4F6F8)
    val OnPrimary = Color(0xFF0A0E12)
    val Glass = Color.White.copy(alpha = .03f)
    val GlassLine = Color.White.copy(alpha = .12f)
    val OnGlass = Color(0xFFE4E4E6)

    val AddUser = Color.White.copy(alpha = .03f)
    val AddUserLine = Color.White.copy(alpha = .22f)

    val Field = Color.White.copy(alpha = .07f)
    val FieldLine = Color.White.copy(alpha = .06f)
    val FieldInUse = Color.White.copy(alpha = .1f)
    val FieldProblem = Color(0xFFD9707A)
}

/** The grounds of the avatars, each with the color of its letter */
val AvatarColors = listOf(
    Color(0xFF4B2F6E) to Color(0xFFE6D4FF),
    Color(0xFF1E4A45) to Color(0xFFC8EFE8),
    Color(0xFF5C2B40) to Color(0xFFFFD5E3),
    Color(0xFF5A4220) to Color(0xFFFFE4BC),
)
