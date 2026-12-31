package lan.home.foreman.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import lan.home.foreman.ui.Text
import lan.home.foreman.ui.canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import lan.home.foreman.ui.components.siloKeyboardActions
import androidx.compose.material3.LoadingIndicator
import androidx.compose.foundation.layout.heightIn

/** The page to sign in on. */
@Composable
fun AuthStage(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = Box(modifier.fillMaxSize().canvas(), content = content)

/**
 * Styled text field used across all auth screens.
 *
 * @param value Current text value.
 * @param onValueChange Callback when text changes.
 * @param label Label displayed above and inside the field.
 * @param error Optional error message shown below the field.
 * @param keyboardType Keyboard type hint (default text).
 * @param imeAction IME action button (default Next).
 * @param onImeAction Callback invoked when the IME action fires.
 * @param singleLine Whether the field is single-line (default true).
 * @param isSecure Shows dots instead of the text. A password [keyboardType] alone does not.
 * @param modifier Modifier applied to the outer Column.
 */
@Composable
fun SiloTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    singleLine: Boolean = true,
    isSecure: Boolean = false,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            isError = error != null,
            singleLine = singleLine,
            visualTransformation = if (isSecure) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = imeAction,
            ),
            keyboardActions = siloKeyboardActions(onImeAction),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
    }
}

/**
 * Primary action button with loading state.
 *
 * When [isLoading] is true the button shows a spinner and is disabled.
 *
 * @param text Button label.
 * @param onClick Callback on click.
 * @param modifier Modifier applied to the Button.
 * @param isLoading Whether to show the loading spinner.
 * @param enabled Whether the button is enabled (ignoring loading state).
 */
@Composable
fun SiloButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true,
) {
    val effectiveEnabled = enabled && !isLoading

    Button(
        onClick = onClick,
        enabled = effectiveEnabled,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        if (isLoading) {
            LoadingIndicator(Modifier.size(32.dp))
        } else {
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/**
 * Inline error banner displayed at the top of a form when an API call fails.
 */
@Composable
fun AuthErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer, MaterialTheme.shapes.medium)
            .padding(vertical = 12.dp, horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}
