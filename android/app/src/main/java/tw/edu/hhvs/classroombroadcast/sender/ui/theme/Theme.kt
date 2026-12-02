package tw.edu.hhvs.classroombroadcast.sender.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import tw.edu.hhvs.classroombroadcast.sender.model.DeliveryStatus

@Immutable
data class BroadcastPalette(
    val sendButtonBg: Color,
    val sendButtonFg: Color,
    val sendButtonDisabledBg: Color,
    val sendButtonDisabledFg: Color,
    val saveButtonBg: Color,
    val saveButtonFg: Color,
    val saveButtonDisabledBg: Color,
    val saveButtonDisabledFg: Color,
    val displayedBg: Color,
    val displayedFg: Color,
    val warningBg: Color,
    val warningFg: Color,
    val errorBg: Color,
    val errorFg: Color,
    val neutralBg: Color,
    val neutralFg: Color,
)

private val LightBroadcastPalette = BroadcastPalette(
    sendButtonBg = Color(0xFFFFD166),
    sendButtonFg = Color(0xFF0E3B22),
    sendButtonDisabledBg = Color(0xFFE2E8E4),
    sendButtonDisabledFg = Color(0xFF46544C),
    saveButtonBg = Color(0xFF1F6E43),
    saveButtonFg = Color.White,
    saveButtonDisabledBg = Color(0xFFE2E8E4),
    saveButtonDisabledFg = Color(0xFF46544C),
    displayedBg = Color(0xFFD4EDDA),
    displayedFg = Color(0xFF0E3B22),
    warningBg = Color(0xFFFFF3CD),
    warningFg = Color(0xFF6B4E00),
    errorBg = Color(0xFFF8D7DA),
    errorFg = Color(0xFF721C24),
    neutralBg = Color(0xFFE3E7E5),
    neutralFg = Color(0xFF434C47),
)

private val DarkBroadcastPalette = BroadcastPalette(
    sendButtonBg = Color(0xFFFFD166),
    sendButtonFg = Color(0xFF10321C),
    sendButtonDisabledBg = Color(0xFF2C3530),
    sendButtonDisabledFg = Color(0xFFB5C3BA),
    saveButtonBg = Color(0xFF88D49E),
    saveButtonFg = Color(0xFF00381C),
    saveButtonDisabledBg = Color(0xFF2C3530),
    saveButtonDisabledFg = Color(0xFFB5C3BA),
    displayedBg = Color(0xFF174429),
    displayedFg = Color(0xFFA7EFC1),
    warningBg = Color(0xFF47370A),
    warningFg = Color(0xFFFFE082),
    errorBg = Color(0xFF581D23),
    errorFg = Color(0xFFFFB8BE),
    neutralBg = Color(0xFF2C3530),
    neutralFg = Color(0xFFC8D3CD),
)

private val LocalBroadcastPalette = staticCompositionLocalOf { LightBroadcastPalette }

object BroadcastColors {
    val current: BroadcastPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalBroadcastPalette.current

    @Composable
    @ReadOnlyComposable
    fun statusColors(status: DeliveryStatus): Pair<Color, Color> {
        val palette = current
        return when (status) {
            DeliveryStatus.Displayed -> palette.displayedBg to palette.displayedFg
            DeliveryStatus.Sending,
            DeliveryStatus.Queued,
            DeliveryStatus.ReceivedOnly,
            -> palette.warningBg to palette.warningFg

            DeliveryStatus.QueueFull,
            DeliveryStatus.Unconfirmed,
            DeliveryStatus.ImageRejected,
            DeliveryStatus.ImageDisplayFailed,
            -> palette.errorBg to palette.errorFg

            DeliveryStatus.Idle,
            DeliveryStatus.Cancelled,
            -> palette.neutralBg to palette.neutralFg
        }
    }

    @Composable
    @ReadOnlyComposable
    fun warningBannerColors(): Pair<Color, Color> {
        val palette = current
        return palette.warningBg to palette.warningFg
    }

    @Composable
    fun sendButtonColors(): ButtonColors {
        val palette = current
        return ButtonDefaults.buttonColors(
            containerColor = palette.sendButtonBg,
            contentColor = palette.sendButtonFg,
            disabledContainerColor = palette.sendButtonDisabledBg,
            disabledContentColor = palette.sendButtonDisabledFg,
        )
    }

    @Composable
    fun saveButtonColors(): ButtonColors {
        val palette = current
        return ButtonDefaults.buttonColors(
            containerColor = palette.saveButtonBg,
            contentColor = palette.saveButtonFg,
            disabledContainerColor = palette.saveButtonDisabledBg,
            disabledContentColor = palette.saveButtonDisabledFg,
        )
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
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFF3CD),
    onTertiaryContainer = Color(0xFF4E3900),
    background = Color(0xFFF6F8F7),
    onBackground = Color(0xFF181D1A),
    surface = Color.White,
    onSurface = Color(0xFF181D1A),
    surfaceVariant = Color(0xFFE7EFEA),
    onSurfaceVariant = Color(0xFF424E47),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEFF4F1),
    surfaceContainerHigh = Color(0xFFE9F0EC),
    surfaceContainerHighest = Color(0xFFE2EBE6),
    outline = Color(0xFF717D76),
    outlineVariant = Color(0xFFC2CEC7),
    error = Color(0xFFB42318),
    onError = Color.White,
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
    tertiaryContainer = Color(0xFF47370A),
    onTertiaryContainer = Color(0xFFFFE082),
    background = Color(0xFF121614),
    onBackground = Color(0xFFE3EAE5),
    surface = Color(0xFF1A201D),
    onSurface = Color(0xFFE3EAE5),
    surfaceVariant = Color(0xFF26302B),
    onSurfaceVariant = Color(0xFFBAC8BF),
    surfaceContainerLowest = Color(0xFF0D110F),
    surfaceContainerLow = Color(0xFF1B221E),
    surfaceContainer = Color(0xFF202723),
    surfaceContainerHigh = Color(0xFF28312C),
    surfaceContainerHighest = Color(0xFF313B35),
    outline = Color(0xFF88968E),
    outlineVariant = Color(0xFF3A4640),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF5A0B11),
    errorContainer = Color(0xFF721C24),
    onErrorContainer = Color(0xFFF8D7DA),
)

@Composable
fun ClassroomBroadcastTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val broadcastPalette = if (darkTheme) DarkBroadcastPalette else LightBroadcastPalette
    CompositionLocalProvider(LocalBroadcastPalette provides broadcastPalette) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content,
        )
    }
}
