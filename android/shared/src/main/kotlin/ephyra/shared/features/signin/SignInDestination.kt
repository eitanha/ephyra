package ephyra.shared.features.signin

import androidx.navigation3.runtime.NavKey
import ephyra.core.Server
import ephyra.shared.navigation.Navigator
import kotlinx.serialization.Serializable

/**
 * Where someone can be before they are signed in. Back always goes one step up: from Sign in to Choose a server, if that was on the
 * way, and from there to Who's watching.
 */
@Serializable
sealed interface SignInDestination : NavKey {
    @Serializable data object Users : SignInDestination
    @Serializable data object SelectServer : SignInDestination
    @Serializable data object AddServer : SignInDestination
    @Serializable data class SignIn(val serverId: String) : SignInDestination
    @Serializable data class ManageUser(val accountId: String) : SignInDestination
    @Serializable data class ManageServer(val serverId: String) : SignInDestination
}

/** With several [servers], the user says which one */
fun Navigator.openAddUser(from: SignInDestination, servers: List<Server>) =
    navigate(from, servers.singleOrNull()?.let { SignInDestination.SignIn(it.id) } ?: SignInDestination.SelectServer)

/** The list of servers is above Sign in, however the user came there */
fun Navigator.openServerSelection(from: SignInDestination.SignIn) = popTo(from, SignInDestination.SelectServer)

/** To sign in to the new [serverId]. The very first one is added before there is any other page, and from then on there is Who's watching */
fun Navigator.openSignIn(from: SignInDestination.AddServer, serverId: String) {
    val signIn = SignInDestination.SignIn(serverId)
    if (!isOnly(from)) return replace(from, signIn)

    replace(from, SignInDestination.Users)
    navigate(SignInDestination.Users, signIn)
}
