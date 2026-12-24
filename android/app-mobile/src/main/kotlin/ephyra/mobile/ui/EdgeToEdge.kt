package ephyra.mobile.ui

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge

/** The page is behind Android's bars too. The app is always dark, so what is on them is always light */
fun ComponentActivity.drawBehindBars() = SystemBarStyle.dark(Color.TRANSPARENT).let { enableEdgeToEdge(it, it) }
