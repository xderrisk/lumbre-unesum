package ec.edu.unesum.lumbre.ui.theme

import androidx.compose.ui.graphics.Color
import ec.edu.unesum.lumbre.model.SensorStatus

/** Container/content color pair for a classroom status card. */
data class StatusCardColors(
    val container: Color,
    val content: Color,
)

/**
 * Status card colors paired for legibility in both modes (all pairs pass
 * WCAG AA >= 4.5:1): light uses the 400 tones with black text, dark uses
 * 700 tones with white text. Previously cards kept the 400 tones in dark
 * mode too, where the theme's light on-surface text failed contrast.
 */
fun statusCardColors(status: SensorStatus, dark: Boolean): StatusCardColors =
    if (dark) {
        when (status) {
            SensorStatus.OCCUPIED -> StatusCardColors(Color(0xFFD32F2F), Color.White)
            SensorStatus.FREE -> StatusCardColors(Color(0xFF2E7D32), Color.White)
            SensorStatus.DISCONNECTED -> StatusCardColors(Color(0xFF616161), Color.White)
        }
    } else {
        when (status) {
            SensorStatus.OCCUPIED -> StatusCardColors(Color(0xFFE57373), Color.Black)
            SensorStatus.FREE -> StatusCardColors(Color(0xFF81C784), Color.Black)
            SensorStatus.DISCONNECTED -> StatusCardColors(Color(0xFFBDBDBD), Color.Black)
        }
    }
