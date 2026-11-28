// Location: app/src/main/java/com/masud/moan/ui/theme/Color.kt
package com.masud.moan.ui.theme

import androidx.compose.ui.graphics.Color

// Moan palette: black / white only. Dark theme uses the 3 greys,
// light theme is off-white + white. The accents below are the
// ONLY other colours, and they live here — nowhere else in the
// app may carry a hex literal.
val GreyBg = Color(0xFF1F1F1F)
val GreyCard = Color(0xFF333333)
val GreyRaised = Color(0xFF434343)
// Ball hairline (2026-11-28): the 1dp grey ring around the white ball.
val BallHairline = Color(0xFFBDBDBD)
val GreyText = Color(0xFFF5F5F5)
val GreyTextSecondary = Color(0xFFC7C7C7)

val LightBg = Color(0xFFF6F4EF)
val LightCard = Color(0xFFFFFFFF)
val LightBorder = Color(0xFFE9E6DF)
val LightText = Color(0xFF0E0E0E)
val LightTextSecondary = Color(0xFF6B6862)

// Accent exceptions (the user's explicit exceptions):
// green Edit, red Delete, and the red drawing-mark colour.
// AccentYellow (2026-11-29 fix46): the update-checking
// colour — the drawer Update footer is yellow while it
// checks, green when up to date, red when an update is
// available. The user ordered these three colours himself.
val AccentYellow = Color(0xFFF9A825)
val AccentGreen = Color(0xFF2E7D32)
val AccentRed = Color(0xFFC62828)
val AccentRedDark = Color(0xFFEF5350)
val MarkRed = Color(0xFFB3261E)
