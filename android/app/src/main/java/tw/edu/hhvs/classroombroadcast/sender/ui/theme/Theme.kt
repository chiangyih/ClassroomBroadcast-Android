package tw.edu.hhvs.classroombroadcast.sender.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import tw.edu.hhvs.classroombroadcast.sender.model.DeliveryStatus

object BroadcastColors {
    val SendButtonBg = Color(0xFFFFD166)
    val SendButtonFg = Color(0xFF155724)

    val DisplayedBg = Color(0xFFD4EDDA)
    val DisplayedFg = Color(0xFF155724)

    val WarningBg = Color(0xFFFFF3CD)
    val WarningFg = Color(0xFF856404)

    val ErrorBg = Color(0xFFF8D7DA)
    val ErrorFg = Color(0xFF721C24)

    val NeutralBg = Color(0xFFE2E3E5)
    val NeutralFg = Color(0xFF5A626A)

    fun statusColors(status: DeliveryStatus): Pair<Color, Color> = when (status) {
        DeliveryStatus.Displayed -> DisplayedBg to DisplayedFg
        DeliveryStatus.Sending,
        DeliveryStatus.Queued,
        DeliveryStatus.ReceivedOnly,
        -> WarningBg to WarningFg

        DeliveryStatus.QueueFull,
        DeliveryStatus.Unconfirmed,
        DeliveryStatus.ImageRejected,
        DeliveryStatus.ImageDisplayFailed,
        -> ErrorBg to ErrorFg

        DeliveryStatus.Idle,
        DeliveryStatus.Cancelled,
        -> NeutralBg to NeutralFg
    }
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F6E43),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD4EDDA),
    onPrimaryContainer = Color(0xFF0E3B22),
    secondary = Color(0xFF476354),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCECE2),
    onSecondaryContainer = Color(0xFF1A3125),
    tertiary = Color(0xFF856404),
    tertiaryContainer = Color(0xFFFFF3CD),
    onTertiaryContainer = Color(0xFF4E3900),
    background = Color(0xFFF6F8F7),
    onBackground = Color(0xFF181D1A),
    surface = Color.White,
    onSurface = Color(0xFF181D1A),
    surfaceVariant = Color(0xFFE7EFEA),
    onSurfaceVariant = Color(0xFF424E47),
    error = Color(0xFFB42318),
    errorContainer = Color(0xFFF8D7DA),
    onErrorContainer = Color(0xFF721C24),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF88D49E),
    onPrimary = Color(0xFF00381C),
    primaryContainer = Color(0xFF155724),
    onPrimaryContainer = Color(0xFFD4EDDA),
    secondary = Color(0xFFB5CCB9),
    onSecondary = Color(0xFF213529),
    secondaryContainer = Color(0xFF374B3E),
    onSecondaryContainer = Color(0xFFDCECE2),
    tertiary = Color(0xFFFFD166),
    onTertiary = Color(0xFF3F2E00),
    background = Color(0xFF121614),
    onBackground = Color(0xFFE3EAE5),
    surface = Color(0xFF1A201D),
    onSurface = Color(0xFFE3EAE5),
    surfaceVariant = Color(0xFF26302B),
    onSurfaceVariant = Color(0xFFBAC8BF),
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF721C24),
    onErrorContainer = Color(0xFFF8D7DA),
)

@Composable
fun ClassroomBroadcastTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
