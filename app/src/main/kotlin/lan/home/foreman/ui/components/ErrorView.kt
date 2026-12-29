package lan.home.foreman.ui.components

import lan.home.foreman.R as CommonR
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import lan.home.foreman.ui.theme.SiloAccent
import lan.home.foreman.ui.settings.SettingsIconTile

/**
 * Full-screen error display with icon, message, and optional Retry and Back buttons.
 *
 * @param message Error description shown to the user.
 * @param onRetry When non-null, a "Retry" button is displayed.
 * @param modifier Optional modifier for the root layout.
 * @param onBack When non-null, a "Back" button is displayed, for a screen with no back button of its own.
 */
@Composable
fun ErrorView(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SettingsIconTile(Icons.Outlined.ErrorOutline, SiloAccent.Amber, size = 96.dp)

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = stringResource(CommonR.string.status_errorGeneric),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        if (onRetry != null) {
            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onRetry,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(CommonR.string.common_retry))
            }
        }

        if (onBack != null) {
            Spacer(modifier = Modifier.height(8.dp))

            TextButton(onClick = onBack, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(CommonR.string.common_back))
            }
        }
    }
}
