package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Deep Botanical Glassmorphism Palette
val ForestObsidian = Color(0xFF06110E)
val ForestDeep = Color(0xFF0A1B16)
val ForestPineDark = Color(0xFF0E2720)
val ForestSurfaceElevated = Color(0xFF133329)

// Bioluminescent Accents
val EmeraldMint = Color(0xFF34E8A3)
val EmeraldVibrant = Color(0xFF10B981)
val TealCrystal = Color(0xFF2DD4BF)
val AmberGlow = Color(0xFFF5C156)
val SakuraPink = Color(0xFFF48FB1)
val LavenderMist = Color(0xFFA78BFA)
val CoralAlert = Color(0xFFFF6B6B)
val WitheredAsh = Color(0xFF8C7B70)
val WitheredBark = Color(0xFF5A4A42)

// Frosted Glass Surfaces & Specular Borders
val GlassFillTop = Color(0x1EFFFFFF)       // ~12% luminous frosted top
val GlassFillBottom = Color(0x0AFFFFFF)    // ~4% subtle base
val GlassEmeraldTint = Color(0x2434E8A3)   // ~14% emerald glass tint
val GlassAmberTint = Color(0x22F5C156)     // ~13% golden glass tint
val GlassDangerTint = Color(0x24FF6B6B)    // ~14% alert glass tint
val GlassBorderHighlight = Color(0x4DFFFFFF) // 30% specular top-left rim
val GlassBorderMid = Color(0x2434E8A3)       // emerald refractive mid rim
val GlassBorderSubtle = Color(0x14FFFFFF)    // 8% bottom-right rim

// Text Hierarchy
val TextPrimary = Color(0xFFF2FBF7)
val TextSecondary = Color(0xFFB5CEC4)
val TextMuted = Color(0xFF7B9A8E)
val TextOnPrimary = Color(0xFF042218)

// Subject Palette Helpers
fun parseHexColorSafe(hex: String, fallback: Color = EmeraldMint): Color {
    return try {
        val cleaned = hex.trim().removePrefix("#")
        when (cleaned.length) {
            6 -> Color(android.graphics.Color.parseColor("#$cleaned"))
            8 -> Color(android.graphics.Color.parseColor("#$cleaned"))
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}
