package ca.devmesh.seerrtv.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.data.ServerCertificateTrust

/**
 * Asks whether to trust a server certificate Android rejected, the way a browser does: what the
 * certificate is, why it was rejected, and a choice. Left/Right picks, OK confirms.
 */
@Composable
fun UntrustedCertificateDialog(
    untrusted: ServerCertificateTrust.Untrusted?,
    onTrust: (ServerCertificateTrust.Untrusted) -> Unit,
    onCancel: () -> Unit,
    cancelLabel: String = stringResource(R.string.common_cancel)
) {
    val context = LocalContext.current
    AuthenticationErrorHandler(
        isVisible = untrusted != null,
        onRetry = { untrusted?.let(onTrust) },
        onReconfigure = onCancel,
        modifier = Modifier.background(Color.Black.copy(alpha = 0.7f)),
        title = stringResource(R.string.certificate_untrustedTitle),
        message = untrusted?.let { stringResource(R.string.certificate_untrustedMessage, it.host) },
        details = untrusted?.let { ServerCertificateTrust.describe(context, it) },
        retryLabel = stringResource(R.string.certificate_trustAndContinue),
        reconfigureLabel = cancelLabel
    )
}
