package app.gagachat.core.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * GaGa Chat design tokens (design system v2).
 *
 * Everything the UI paints comes from this file or from [GagaAccents] /
 * [GagaExtraColors]. Brand accent is GaGa Green (#087F4B); the supporting
 * accent ramp is a *designed* ten-hue palette (see [GagaAccents]) instead of
 * ad-hoc Material swatches, so every screen shares one colour language.
 *
 * Every foreground/background pair is verified at >= 4.5:1 by
 * `ColorContrastTest`; accents are additionally passed through
 * [readableAccent] on their real 12% container.
 */

// ---------------------------------------------------------------------------
// Brand
// ---------------------------------------------------------------------------
val GagaGreen = Color(0xFF087F4B)
val GagaGreenDark = Color(0xFF077A48)
val GagaGreenDeep = Color(0xFF05603A)
val GagaGreenLight = Color(0xFF6FDCAA)
val GagaGreenContainer = Color(0xFFD3F0E0)
val GagaTeal = Color(0xFF00A884)
val GagaTealDark = Color(0xFF008069)

// ---------------------------------------------------------------------------
// Light neutrals
// ---------------------------------------------------------------------------
val LightBackground = Color(0xFFF8FCFA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEAF4EE)
val LightOutline = Color(0xFFCBD8D1)
val LightOutlineStrong = Color(0xFF6E7F76)
val LightOnSurface = Color(0xFF12241A)
val LightOnSurfaceVariant = Color(0xFF3B4D43)

// Light elevation ramp: one monotonic step per surface tier so nested cards
// stay visually distinct instead of collapsing into a single flat tone.
val LightSurfaceLowest = Color(0xFFFFFFFF)
val LightSurfaceLow = Color(0xFFF5FAF7)
val LightSurfaceContainer = Color(0xFFF0F7F3)
val LightSurfaceHigh = Color(0xFFEDF5F1)
val LightSurfaceHighest = Color(0xFFEAF4EE)

// ---------------------------------------------------------------------------
// Dark neutrals
// ---------------------------------------------------------------------------
val DarkBackground = Color(0xFF0B1511)
val DarkSurface = Color(0xFF101C16)
val DarkSurfaceVariant = Color(0xFF253830)
val DarkOutline = Color(0xFF2E4038)
val DarkOutlineStrong = Color(0xFF86988E)
val DarkOnSurface = Color(0xFFE3EAE5)
val DarkOnSurfaceVariant = Color(0xFFBCCCC2)

// Dark elevation ramp: each tier lifts a few percent in luminance so stacked
// surfaces read as depth rather than as one flat block.
val DarkSurfaceLowest = Color(0xFF07100C)
val DarkSurfaceLow = Color(0xFF14231C)
val DarkSurfaceContainer = Color(0xFF192A22)
val DarkSurfaceHigh = Color(0xFF203329)
val DarkSurfaceHighest = Color(0xFF283D32)

// ---------------------------------------------------------------------------
// Chat bubbles
// ---------------------------------------------------------------------------
// Outgoing bubbles carry a green wash so the brand hue is present in the
// busiest surface in the app; incoming bubbles stay neutral for readability.
// Text pairs are checked against the actual background in ColorContrastTest.
val OutgoingBubbleLight = Color(0xFFD9F2E4)
val OutgoingBubbleDark = Color(0xFF1E4A38)
val IncomingBubbleLight = Color(0xFFFFFFFF)
val IncomingBubbleDark = Color(0xFF22352B)

// ---------------------------------------------------------------------------
// Status / semantic
// ---------------------------------------------------------------------------
val StatusOnline = Color(0xFF087F4B)
val StatusAway = Color(0xFF916100)
val StatusBusy = Color(0xFFBA1A1A)
val StatusOffline = Color(0xFF607167)
val ErrorRed = Color(0xFFB3261E)
val WarningAmber = Color(0xFFF5A623)
val SuccessGreen = GagaGreenDark

// ---------------------------------------------------------------------------
// Supporting accent ramp (light theme values)
// ---------------------------------------------------------------------------
// Ten hues, one per semantic job. Dark-theme counterparts live below and are
// deliberately *lighter* tints: on a dark surface a dark accent would be
// auto-corrected to near-white by readableAccent and lose its hue.
val AccentBrandLight = Color(0xFF087F4B)      // chats, security, support
val AccentOceanLight = Color(0xFF1B6FD0)      // calls, search, profile
val AccentSkyLight = Color(0xFF0E7C8C)        // add friends, sent requests
val AccentVioletLight = Color(0xFF6B4FD8)     // GaGa AI, QR, accessibility
val AccentPlumLight = Color(0xFFA63A87)       // contacts, broadcast lists
val AccentAmberLight = Color(0xFF9A6700)      // notifications, premium
val AccentTangerineLight = Color(0xFFB45309)  // rewards, terms
val AccentRoseLight = Color(0xFFC0392B)       // blocked users, danger rows
val AccentSlateLight = Color(0xFF3E5A6B)      // settings, neutral utility
val AccentGoldLight = Color(0xFF8A6A00)       // staking, wallet earnings

// Supporting accent ramp (dark theme values)
val AccentBrandDark = Color(0xFF6FDCAA)
val AccentOceanDark = Color(0xFF8CC4FF)
val AccentSkyDark = Color(0xFF7FD8E6)
val AccentVioletDark = Color(0xFFC3B2FF)
val AccentPlumDark = Color(0xFFF2A6D8)
val AccentAmberDark = Color(0xFFFFCE84)
val AccentTangerineDark = Color(0xFFFFB27A)
val AccentRoseDark = Color(0xFFFFB4AB)
val AccentSlateDark = Color(0xFFA9C3D2)
val AccentGoldDark = Color(0xFFF5D27A)

// ---------------------------------------------------------------------------
// Gold "PRO" badge
// ---------------------------------------------------------------------------
// A warm *fill* gold (not a text gold) that carries dark brown text in both
// themes; contrast is 7.0:1, well above the 4.5:1 gate.
val GagaGoldFill = Color(0xFFF5A623)
val GagaOnGold = Color(0xFF4A2B00)

// ---------------------------------------------------------------------------
// Overlays
// ---------------------------------------------------------------------------
// Protect white labels and controls even over the brightest photo.
val MediaLabelScrim = Color.Black.copy(alpha = 0.68f)

// A stable charcoal menu in both themes; white labels stay readable over chat media.
val ContextMenuSurface = Color(0xFF343B37)
val ContextMenuContent = Color(0xFFFFFFFF)
val ContextMenuSecondary = Color(0xFFD9E2DC)
val ContextMenuDanger = Color(0xFFFFB4AB)
