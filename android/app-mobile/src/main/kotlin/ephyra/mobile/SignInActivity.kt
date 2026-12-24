package ephyra.mobile

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import ephyra.core.Account
import ephyra.mobile.ui.drawBehindBars
import ephyra.shared.signin.SignInDestination
import ephyra.shared.wiring

/** Where the app starts: who is watching, and signing in */
class SignInActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        drawBehindBars()
        val server = intent.getStringExtra(SERVER)
        val start = listOfNotNull(SignInDestination.Users, server?.let(SignInDestination::SignIn))

        setContent { SignInScreens(wiring.accounts, wiring.servers, start, ::open) }
    }

    private fun open(account: Account) {
        startActivity(MainActivity.intent(this, account))
        finish()
    }

    companion object {
        private const val SERVER = "server"

        /** With a [server], it opens at signing in to that one */
        fun intent(context: Context, server: String? = null) =
            Intent(context, SignInActivity::class.java).putExtra(SERVER, server)
    }
}
