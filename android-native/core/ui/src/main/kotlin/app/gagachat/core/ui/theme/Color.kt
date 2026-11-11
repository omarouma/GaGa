package app.gagachat.core.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * GaGa Chat brand palette.
 *
 * Brand accent is GaGa Green (#087F4B) on white with full dark-mode support.
 * The palette is intentionally small and semantic so every screen pulls from
 * the same tokens.
 */

// Brand
val GagaGreen = Color(0xFF087F4B)
val GagaGreenDark = Color(0xFF096B43)
val GagaGreenLight = Color(0xFF78D7A5)
val GagaGreenContainer = Color(0xFFDDF3E4)
val GagaTeal = Color(0xFF00A884)
val GagaTealDark = Color(0xFF008069)

// Light neutrals
val LightBackground = Color(0xFFF4F6F5)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE8EFEB)
val LightOutline = Color(0xFFD7DBE0)
val LightOnSurface = Color(0xFF15251C)
val LightOnSurfaceVariant = Color(0xFF46564C)

// Dark neutrals
val DarkBackground = Color(0xFF101A15)
val DarkSurface = Color(0xFF15251C)
val DarkSurfaceVariant = Color(0xFF22352B)
val DarkOutline = Color(0xFF2A3942)
val DarkOnSurface = Color(0xFFE9EDEF)
val DarkOnSurfaceVariant = Color(0xFFC0CEC4)

// Distinct GaGa sea-glass / deep-petrol outgoing bubbles (not WhatsApp green).
// Text pairs are checked against the actual background in ColorContrastTest.
val OutgoingBubbleLight = Color(0xFFE0F3F3)
val OutgoingBubbleDark = Color(0xFF25485C)
val IncomingBubbleLight = Color(0xFFFFFFFF)
val IncomingBubbleDark = Color(0xFF22352B)

// Status / semantic
val StatusOnline = Color(0xFF087F4B)
val StatusAway = Color(0xFF916100)
val StatusBusy = Color(0xFFBA1A1A)
val StatusOffline = Color(0xFF607167)
val ErrorRed = Color(0xFFBA1A1A)
val WarningAmber = Color(0xFFF5A623)
val SuccessGreen = GagaGreenDark

// Protect white labels and controls even over the brightest photo.
val MediaLabelScrim = Color.Black.copy(alpha = 0.68f)

// A stable charcoal menu in both themes; white labels stay readable over chat media.
val ContextMenuSurface = Color(0xFF343B37)
val ContextMenuContent = Color(0xFFFFFFFF)
val ContextMenuSecondary = Color(0xFFD9E2DC)
val ContextMenuDanger = Color(0xFFFFB4AB)
