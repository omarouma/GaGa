package app.gagachat.core.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * GaGa Chat design tokens (design system v3 — "Aurora").
 *
 * The v3 identity replaces the single-hue green system with a layered,
 * four-palette language. [GagaPalette.AURORA] is the default: an iris-violet
 * primary, an aurora-teal secondary and a rose tertiary over violet-tinted
 * neutrals. Emerald, Midnight and Sunset are first-class alternatives the user
 * can pick in Settings → Appearance.
 *
 * Every value here is the *Aurora* baseline. Other palettes resolve through
 * [colorSchemeFor] / [extraColorsFor] in `Palette.kt`, so a screen that reads
 * `MaterialTheme.colorScheme` or `GagaTheme.accents` re-tints automatically.
 *
 * Every foreground/background pair is verified at >= 4.5:1 by
 * `ColorContrastTest` (all four palettes, light and dark); accents are
 * additionally passed through [readableAccent] on their real 12% container.
 */

// ---------------------------------------------------------------------------
// Brand — Aurora iris
// ---------------------------------------------------------------------------
val GagaIris = Color(0xFF5B4BE8)
val GagaIrisDeep = Color(0xFF3A2FA0)
val GagaIrisDark = Color(0xFF4A3AD4)
val GagaIrisLight = Color(0xFFC3BCFF)
val GagaIrisContainer = Color(0xFFE7E3FF)

/**
 * Legacy token name retained because 38 call sites read it as "the brand
 * accent". It now resolves to the v3 iris primary; new code should prefer
 * `MaterialTheme.colorScheme.primary` or [GagaIris].
 */
val GagaGreen = GagaIris
val GagaGreenDark = GagaIrisDark
val GagaGreenDeep = GagaIrisDeep
val GagaGreenLight = GagaIrisLight
val GagaGreenContainer = GagaIrisContainer

val GagaTeal = Color(0xFF0B6E67)
val GagaTealDark = Color(0xFF07524D)

// ---------------------------------------------------------------------------
// Light neutrals — violet-tinted paper, never pure grey
// ---------------------------------------------------------------------------
val LightBackground = Color(0xFFFBFAFF)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF0EDF9)
val LightOutline = Color(0xFFD8D3E8)
val LightOutlineStrong = Color(0xFF6F6885)
val LightOnSurface = Color(0xFF15131F)
val LightOnSurfaceVariant = Color(0xFF474257)

// Light elevation ramp: one monotonic step per surface tier so nested cards
// stay visually distinct instead of collapsing into a single flat tone.
val LightSurfaceLowest = Color(0xFFFFFFFF)
val LightSurfaceLow = Color(0xFFF8F6FE)
val LightSurfaceContainer = Color(0xFFF4F1FC)
val LightSurfaceHigh = Color(0xFFF0EDF9)
val LightSurfaceHighest = Color(0xFFEBE7F5)

// ---------------------------------------------------------------------------
// Dark neutrals — near-black plum
// ---------------------------------------------------------------------------
val DarkBackground = Color(0xFF0C0A14)
val DarkSurface = Color(0xFF110E1B)
val DarkSurfaceVariant = Color(0xFF262233)
val DarkOutline = Color(0xFF3A3448)
val DarkOutlineStrong = Color(0xFF928CA6)
val DarkOnSurface = Color(0xFFE7E3F0)
val DarkOnSurfaceVariant = Color(0xFFC9C3DA)

// Dark elevation ramp: each tier lifts a few percent in luminance so stacked
// surfaces read as depth rather than as one flat block.
val DarkSurfaceLowest = Color(0xFF08060F)
val DarkSurfaceLow = Color(0xFF15111F)
val DarkSurfaceContainer = Color(0xFF1B1627)
val DarkSurfaceHigh = Color(0xFF221C30)
val DarkSurfaceHighest = Color(0xFF2A2339)

// ---------------------------------------------------------------------------
// Chat bubbles
// ---------------------------------------------------------------------------
// Outgoing bubbles carry a lavender wash so the brand hue is present in the
// busiest surface in the app; incoming bubbles stay neutral for readability.
// Text pairs are checked against the actual background in ColorContrastTest.
val OutgoingBubbleLight = Color(0xFFE4DFFF)
val OutgoingBubbleDark = Color(0xFF3A2F7A)
val IncomingBubbleLight = Color(0xFFFFFFFF)
val IncomingBubbleDark = Color(0xFF1E1A29)

// ---------------------------------------------------------------------------
// Status / semantic
// ---------------------------------------------------------------------------
val StatusOnline = Color(0xFF0B6B45)
val StatusAway = Color(0xFF8A5A00)
val StatusBusy = Color(0xFFB3261E)
val StatusOffline = Color(0xFF6B6580)
val ErrorRed = Color(0xFFB3261E)
val WarningAmber = Color(0xFFF5A623)
val SuccessGreen = Color(0xFF05603A)

// ---------------------------------------------------------------------------
// Supporting accent ramp (light theme values)
// ---------------------------------------------------------------------------
// Ten hues, one per semantic job. Dark-theme counterparts live below and are
// deliberately *lighter* tints: on a dark surface a dark accent would be
// auto-corrected to near-white by readableAccent and lose its hue.
val AccentBrandLight = Color(0xFF5B4BE8)      // chats, security, support
val AccentOceanLight = Color(0xFF1B5FD0)      // calls, search, profile
val AccentSkyLight = Color(0xFF0E7C8C)        // add friends, sent requests
val AccentVioletLight = Color(0xFF6B3FD4)     // GaGa AI, QR, accessibility
val AccentPlumLight = Color(0xFFA63A87)       // contacts, broadcast lists
val AccentAmberLight = Color(0xFF8A6200)      // notifications, premium
val AccentTangerineLight = Color(0xFFB45309)  // rewards, terms
val AccentRoseLight = Color(0xFFB3261E)       // blocked users, danger rows
val AccentSlateLight = Color(0xFF3E5A6B)      // settings, neutral utility
val AccentGoldLight = Color(0xFF8A6A00)       // staking, wallet earnings

// Supporting accent ramp (dark theme values)
val AccentBrandDark = Color(0xFFC3BCFF)
val AccentOceanDark = Color(0xFF9CC4FF)
val AccentSkyDark = Color(0xFF7FD8E6)
val AccentVioletDark = Color(0xFFC9B6FF)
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
// Gradients — the v3 signature
// ---------------------------------------------------------------------------
// A single diagonal iris ramp is used for primary actions, the selected
// navigation pill and brand headers. The aurora ramp is reserved for hero
// surfaces so it stays special instead of decorating every card.
val BrandGradientStartLight = Color(0xFF6E5CF7)
val BrandGradientEndLight = Color(0xFF4A2FD6)
val BrandGradientStartDark = Color(0xFF8E80FF)
val BrandGradientEndDark = Color(0xFF5B4BE8)

val AuroraGradientStartLight = Color(0xFF5B4BE8)
val AuroraGradientMidLight = Color(0xFF0E8C8C)
val AuroraGradientEndLight = Color(0xFFB23A48)
val AuroraGradientStartDark = Color(0xFF8E80FF)
val AuroraGradientMidDark = Color(0xFF4FD6C6)
val AuroraGradientEndDark = Color(0xFFFF9AA8)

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
