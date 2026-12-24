package ephyra.mobile

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ephyra.core.Account
import ephyra.mobile.ui.drawBehindBars
import ephyra.shared.session.SessionViewModel
import ephyra.shared.wiring

/** Everything one signed-in user sees. Another user gets another one, so closing it closes their session */
class MainActivity : ComponentActivity() {
    private val user: SessionViewModel by viewModels {
        viewModelFactory { initializer { SessionViewModel(wiring.client, wiring.accounts, createSavedStateHandle()) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        drawBehindBars()

        val server = intent.getStringExtra(SERVER)
        setContent { Screens(user, switchUser = { leaveTo(null) }, signIn = { leaveTo(server) }) }
    }

    private fun leaveTo(server: String?) {
        startActivity(SignInActivity.intent(this, server))
        finish()
    }

    companion object {
        private const val SERVER = "server"

        fun intent(context: Context, account: Account) = Intent(context, MainActivity::class.java)
            .putExtra(SessionViewModel.ACCOUNT, account.id)
            .putExtra(SERVER, account.server.id)
    }
}
