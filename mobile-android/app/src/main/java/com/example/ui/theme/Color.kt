package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * AetherBMS Architectural Paper & Calibrated Clinical BMS Palette
 * Cool stone drafting paper (#F4F5F6), hairline borders (#E2E4E9), crisp charcoal ink (#111316),
 * single Cobalt technical accent (#2563EB), and ISA-101 semantic alarm/running statuses.
 */
object AetherPalette {
    // Canvas & Elevated Surfaces
    val Background = Color(0xFFF4F5F6)
    val SurfaceCard = Color(0xFFFFFFFF)
    val SurfaceRaised = Color(0xFFF8F9FA)
    val SurfaceInteractive = Color(0xFFECEEF1)
    val HairlineBorder = Color(0xFFE2E4E9)
    val HairlineSubtle = Color(0xFFECEEF2)

    // Solid Active Pill Capsule (Bottom Nav & Segmented Control)
    val PillActiveDark = Color(0xFF111316)
    val PillActiveText = Color(0xFFFFFFFF)

    // Typography Ink Hierarchy
    val TextPrimary = Color(0xFF111316)
    val TextSecondary = Color(0xFF5B616E)
    val TextMuted = Color(0xFF8A92A0)

    // Single Calibrated Interactive Accent (Cobalt) & Clinical Blueprint Tones
    val PurplePrimary = Color(0xFF2563EB)
    val PurpleLight = Color(0xFF60A5FA)
    val PurpleTint = Color(0xFFEFF6FF)
    val PurpleSurfaceNote = Color(0xFFF4F7FC)
    val BlueIconCircle = Color(0xFFF4F5F6)
    val BlueAccent = Color(0xFF2563EB)

    // Live / Normal / Running Emerald Status
    val RunningGreen = Color(0xFF16A34A)
    val RunningGreenText = Color(0xFF15803D)
    val RunningGreenBg = Color(0xFFECFDF5)

    // Deviation Bars & Blueprint Tones
    val NormalPillBg = Color(0xFFECFDF5)
    val NormalIndicator = Color(0xFF22C55E)
    val NormalBandFill = Color(0xFFE8EEF6)
    val NormalBandTrack = Color(0xFFF1F3F6)
    val NormalMarker = Color(0xFF2563EB)
    val BlueprintFill = Color(0xFFF4F6FA)
    val BlueprintCorridor = Color(0xFFFFFFFF)
    val BlueprintWall = Color(0xFF58616E)

    // Alarms & Overrides — Matching Pastel KPI Cards & Active Badges
    val AlarmP1Critical = Color(0xFFEF4444)
    val AlarmP1Tint = Color(0xFFFFF0F1)
    val AlarmP1PillBg = Color(0xFFFEE2E2)
    val AlarmP1Text = Color(0xFFDC2626)

    val AlarmP2High = Color(0xFFF97316)
    val AlarmP2Tint = Color(0xFFFFF6ED)
    val AlarmP2PillBg = Color(0xFFFFEDD5)
    val AlarmP2Text = Color(0xFFEA580C)

    val AlarmP3Medium = Color(0xFFEAB308)
    val AlarmP3Tint = Color(0xFFFEFCE8)
    val AlarmP3PillBg = Color(0xFFFEF9C3)
    val AlarmP3Text = Color(0xFFCA8A04)

    val AlarmP4Info = Color(0xFF3B82F6)
    val AlarmP4Slate = Color(0xFF64748B)
    val AlarmP4Tint = Color(0xFFF1F5F9)
    val AlarmP4PillBg = Color(0xFFE0F2FE)
    val AlarmP4Text = Color(0xFF2563EB)

    val ActiveOverride = Color(0xFF5E46F8)
    val ActiveOverrideTint = Color(0xFFEEEBFE)
}
