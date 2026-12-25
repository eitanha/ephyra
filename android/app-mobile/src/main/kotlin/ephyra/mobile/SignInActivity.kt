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
        val start = listOfNotNull(SignInDestination.Users, asked())

        setContent { SignInScreens(wiring.accounts, wiring.servers, start, ::open) }
    }

    /** What to open over Who's watching */
    private fun asked(): SignInDestination? {
        val server = intent.getStringExtra(SERVER)
        return when {
            server != null -> SignInDestination.SignIn(server)
            intent.getBooleanExtra(CHOOSE_SERVER, false) -> SignInDestination.ChooseServer
            else -> null
        }
    }

    private fun open(account: Account) {
        startActivity(MainActivity.intent(this, account))
        finish()
    }

    companion object {
        private const val SERVER = "server"
        private const val CHOOSE_SERVER = "choose server"

        /** Who's watching */
        fun users(context: Context) = Intent(context, SignInActivity::class.java)

        /** Signing in to that [server] */
        fun signIn(context: Context, server: String?) = users(context).putExtra(SERVER, server)

        fun chooseServer(context: Context) = users(context).putExtra(CHOOSE_SERVER, true)
    }
}
