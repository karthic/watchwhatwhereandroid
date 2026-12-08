package com.watchwhatwhere.app.ui.theme

import androidx.compose.ui.graphics.Color

// ── The app's dark palette ────────────────────────────────────────────────────
// Neutral greys with the app blue (#2196F3) as the accent. Every Material 3 colour role is set
// from these in Theme.kt, so no default (purple) role shows anywhere. Text colours meet WCAG AA
// (4.5:1) on the surfaces they are used on.

val AccentBlue = Color(0xFF2196F3)
/** Text and icons on the blue: dark navy (5.2:1; white on this blue is only 3.1:1). */
val OnAccentBlue = Color(0xFF00213D)
val BlueContainer = Color(0xFF0D3A66)
val OnBlueContainer = Color(0xFFD6E8FF)
val BlueInverse = Color(0xFF1565C0)

/** Selected chips, the navigation bar indicator, tonal buttons. */
val BlueGreyContainer = Color(0xFF1E3A5F)
val OnBlueGreyContainer = Color(0xFFD6E8FF)
val BlueGrey = Color(0xFFA9C7E8)
val OnBlueGrey = Color(0xFF0F2F4C)

val AccentGreen = Color(0xFF4CAF50)
val GreenContainer = Color(0xFF1B4D20)
val OnGreenContainer = Color(0xFFC8F2C9)

val DarkBackground = Color(0xFF121212)
val DarkSurface = Color(0xFF1E1E1E)
val CardBackground = Color(0xFF2A2A2A)

val SurfaceLowest = Color(0xFF0D0D0D)
val SurfaceLow = Color(0xFF1A1A1A)
val SurfaceContainerColor = Color(0xFF1E1E1E)
val SurfaceHigh = Color(0xFF262626)
val SurfaceHighest = Color(0xFF2A2A2A)
val SurfaceBright = Color(0xFF383838)

val TextPrimary = Color(0xFFFFFFFF)
/** Secondary text: 8.9:1 on the background, 6.8:1 on cards. */
val TextSecondary = Color(0xFFB3B3B3)
val OutlineGrey = Color(0xFF8C8C8C)
val OutlineVariantGrey = Color(0xFF3D3D3D)

val ErrorRed = Color(0xFFF2B8B5)
val OnErrorRed = Color(0xFF601410)
val ErrorContainerRed = Color(0xFF8C1D18)
val OnErrorContainerRed = Color(0xFFF9DEDC)

// ── Fixed accent colours (not theme roles) ────────────────────────────────────

/** Priority stars, rating stars. */
val StarGold = Color(0xFFFFD700)
val ThumbUpGreen = Color(0xFF66BB6A)
val ThumbDownRed = Color(0xFFEF5350)
/** Provider logos are made for a light tile. */
val LogoTile = Color(0xFFFFFFFF)
/** The scrim behind small labels drawn over posters. */
val PosterScrim = Color(0xCC000000)

/** The "FREE" badge on posters (dark text: white on this green is only 2:1). */
val FreeBadgeGreen = Color(0xFF46D369)
val OnFreeBadgeGreen = Color(0xFF000000)

/**
 * Where-to-watch cost badges, matching the website's colours, each with a text colour that
 * reads at 4.5:1 or better.
 */
object CostBadgeColors {
    data class Badge(val container: Color, val content: Color)

    val free = Badge(FreeBadgeGreen, OnFreeBadgeGreen)
    val sub = Badge(Color(0xFFE50914), Color.White)
    val rent = Badge(Color(0xFFF59E0B), Color.Black)
    val buy = Badge(Color(0xFFD32F2F), Color.White)
    val plus = Badge(Color(0xFF7C3AED), Color.White)
    val other = Badge(Color(0xFF6B7280), Color.White)

    /** The website's badge class (ssrcViewcostBadgeClass): free with ads looks free, subscription looks sub. */
    fun forCost(viewcost: String?): Badge = when (viewcost?.lowercase(java.util.Locale.ROOT)) {
        "free", "ads" -> free
        "sub", "subscription" -> sub
        "rent" -> rent
        "buy" -> buy
        "plus" -> plus
        else -> other
    }
}
