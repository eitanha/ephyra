package ephyra.mobile

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import ephyra.core.Account
import ephyra.mobile.ui.drawBehindBars
import ephyra.shared.appContainer
import ephyra.shared.features.signin.SignInDestination

/** Where the app starts: who is watching, and signing in */
class SignInActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        drawBehindBars()
        val start = listOfNotNull(SignInDestination.Users, intent.getStringExtra(SERVER)?.let { SignInDestination.SignIn(it) })

        setContent { SignInScreens(appContainer.accounts, appContainer.servers, start, ::open) }
    }

    private fun open(account: Account) {
        startActivity(MainActivity.intent(this, account))
        finish()
    }

    companion object {
        private const val SERVER = "server"

        /** Who's watching */
        fun users(context: Context) = Intent(context, SignInActivity::class.java)

        /** Signing in to that [server] */
        fun signIn(context: Context, server: String?) = users(context).putExtra(SERVER, server)
    }
}
