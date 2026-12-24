package ephyra.shared.core

import androidx.annotation.StringRes
import ephyra.core.CoreException
import ephyra.shared.R

/** What the user reads about a problem. Some kinds mean something else on some pages, which then pass their own text */
@StringRes
fun CoreException.text(
    @StringRes notFound: Int = R.string.problem_not_found,
    @StringRes unauthorized: Int = R.string.problem_unauthorized,
): Int = when (this) {
    is CoreException.Unreachable -> R.string.problem_unreachable
    is CoreException.Unauthorized -> unauthorized
    is CoreException.UntrustedCertificate -> R.string.problem_untrusted_certificate
    is CoreException.NotFound -> notFound
    is CoreException.Unplayable -> R.string.problem_unplayable
    is CoreException.OutdatedServer -> R.string.problem_outdated_server
    is CoreException.Forbidden -> R.string.problem_forbidden
    is CoreException.Server -> R.string.problem_server
    is CoreException.Internal -> R.string.problem_internal
}
