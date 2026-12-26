package ephyra.shared.ui.theme

import androidx.compose.ui.graphics.Color

/** The design's colors, by their role */
object Colors {
    val Ground = Color(0xFF0A0A0B)

    /** Behind a film, and what darkens it for the controls */
    val Film = Color.Black

    /** From the middle of Who's watching to its edges, which are [Ground] */
    val Glow = Color(0xFF1E1C22)
    val GlowEdge = Color(0xFF121115)
    val Surface = Color(0xFF17171A)

    /** A card without its picture. It looks like a [Loading] one at rest */
    val Shape = Surface

    /** The grey shapes of a page that loads, where the [Wave] is brightest, and the soft light behind them on Details */
    val Loading = Color(0xFF303036)
    val SoftLight = Color(0xFF151518)

    /** Featured on Home while it loads, the shapes on it, and the line around it */
    val FeaturedShape = Color(0xFF111113)
    val LoadingOnFeatured = Color(0xFF343439)
    val FeaturedLine = Color.White.copy(alpha = .08f)
    val Line = Color(0xFF232326)

    val Text = Color(0xFFF2F2F3)
    val Label = Color(0xFFB5B5BA)
    val Detail = Color(0xFF8F8F96)
    val Secondary = Color(0xFFA0A0A6)
    val Faint = Color(0xFF7D7D84)
    val Accent = Color(0xFFAA5CC3)
    val Off = Color(0xFF606066)
    val Error = Color(0xFFF2A0A6)
    val Eyebrow = Color(0xFFC990DD)
    val Description = Color(0xFFC9C9CD)
    val CardDetail = Color(0xFFE4E4E6)

    val Progress = Color(0xFFB768D1)
    val ProgressTrack = Color.White.copy(alpha = .28f)

    val Focus = Color.White
    val FocusHalo = Color.White.copy(alpha = .28f)

    val Primary = Color(0xFFF4F6F8)
    val OnPrimary = Color(0xFF0A0E12)

    val Glass = Color.White.copy(alpha = .03f)
    val GlassLine = Color.White.copy(alpha = .12f)
    val OnGlass = Color(0xFFE4E4E6)

    /** Something that is chosen or turned on */
    val On = Accent.copy(alpha = .22f)
    val OnLine = Accent.copy(alpha = .6f)
    val OnText = Color(0xFFF3E2FA)

    /** The ground of a switch that is off, and what moves on one that is on */
    val SwitchOff = Color.White.copy(alpha = .16f)
    val OnSwitch = Color.White

    val Panel = Color(0xFF141416)
    val PanelLine = Color.White.copy(alpha = .1f)

    /** The ground of a card over the film, which shines through */
    val OverFilm = Panel.copy(alpha = .86f)

    /** The side of the film where two taps have skipped */
    val Skipped = Color.White.copy(alpha = .08f)

    /** What spreads over it from the finger */
    val SkipRipple = Color.White.copy(alpha = .2f)

    /** Where the film still is while the user seeks */
    val OldPosition = Color.White.copy(alpha = .7f)

    /** Between the lines of a panel, and what one is pulled down by */
    val Divider = Color.White.copy(alpha = .08f)
    val Grabber = Color.White.copy(alpha = .24f)

    /** Where the user seeks to, until its picture is there */
    val NoPreview = Color(0xFF3A404A)
    val PreviewLine = Color.White.copy(alpha = .18f)
    val PanelFocus = Color.White.copy(alpha = .08f)

    /** On a picture, to keep what is drawn there readable */
    val Scrim = Ground.copy(alpha = .55f)
    val EdgeScrim = Ground.copy(alpha = .7f)
    val ScrimLine = Color.White.copy(alpha = .2f)

    val AddUser = Color.White.copy(alpha = .03f)
    val AddUserLine = Color.White.copy(alpha = .22f)

    val Field = Color.White.copy(alpha = .07f)
    val FieldLine = Color.White.copy(alpha = .06f)
    val FieldInUse = Color.White.copy(alpha = .1f)
    val FieldError = Color(0xFFD9707A)
}

/** The grounds of the avatars, each with the color of its letter */
val AVATAR_COLORS = listOf(
    Color(0xFF4B2F6E) to Color(0xFFE6D4FF),
    Color(0xFF1E4A45) to Color(0xFFC8EFE8),
    Color(0xFF5C2B40) to Color(0xFFFFD5E3),
    Color(0xFF5A4220) to Color(0xFFFFE4BC),
)
