package ephyra.shared.ui.format

import androidx.annotation.StringRes
import ephyra.core.CoreException
import ephyra.shared.R

/** What the user reads about a problem. Some kinds mean something else on some pages, which then pass their own text */
@StringRes
fun CoreException.text(
    @StringRes notFound: Int = R.string.error_not_found,
    @StringRes unauthorized: Int = R.string.error_unauthorized,
): Int = when (this) {
    is CoreException.Unreachable -> R.string.error_unreachable
    is CoreException.Unauthorized -> unauthorized
    is CoreException.UntrustedCertificate -> R.string.error_untrusted_certificate
    is CoreException.NotFound -> notFound
    is CoreException.Unplayable -> R.string.error_unplayable
    is CoreException.OutdatedServer -> R.string.error_outdated_server
    is CoreException.Forbidden -> R.string.error_forbidden
    is CoreException.Server -> R.string.error_server
    is CoreException.Internal -> R.string.error_internal
}
