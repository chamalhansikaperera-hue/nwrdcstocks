package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light Palette — Crisp Industrial Indigo & Slate
val IndigoPrimaryLight = Color(0xFF4F46E5)
val IndigoOnPrimaryLight = Color(0xFFFFFFFF)
val IndigoPrimaryContainerLight = Color(0xFFE0E7FF)
val IndigoOnPrimaryContainerLight = Color(0xFF1E1B4B)

val EmeraldSecondaryLight = Color(0xFF059669)
val EmeraldOnSecondaryLight = Color(0xFFFFFFFF)
val EmeraldSecondaryContainerLight = Color(0xFFD1FAE5)
val EmeraldOnSecondaryContainerLight = Color(0xFF064E3B)

val AmberTertiaryLight = Color(0xFFD97706)
val AmberOnTertiaryLight = Color(0xFFFFFFFF)
val AmberTertiaryContainerLight = Color(0xFFFEF3C7)
val AmberOnTertiaryContainerLight = Color(0xFF78350F)

val RoseErrorLight = Color(0xFFE11D48)
val RoseOnErrorLight = Color(0xFFFFFFFF)
val RoseErrorContainerLight = Color(0xFFFFE4E6)
val RoseOnErrorContainerLight = Color(0xFF881337)

val SlateBackgroundLight = Color(0xFFF8FAFC)
val SlateOnBackgroundLight = Color(0xFF0F172A)
val SlateSurfaceLight = Color(0xFFFFFFFF)
val SlateOnSurfaceLight = Color(0xFF0F172A)
val SlateSurfaceVariantLight = Color(0xFFF1F5F9)
val SlateOnSurfaceVariantLight = Color(0xFF475569)
val SlateOutlineLight = Color(0xFFCBD5E1)
val SlateOutlineVariantLight = Color(0xFFE2E8F0)

// Dark Palette — High-Contrast Warehouse Night Shift Obsidian
val IndigoPrimaryDark = Color(0xFF818CF8)
val IndigoOnPrimaryDark = Color(0xFF1E1B4B)
val IndigoPrimaryContainerDark = Color(0xFF312E81)
val IndigoOnPrimaryContainerDark = Color(0xFFE0E7FF)

val EmeraldSecondaryDark = Color(0xFF34D399)
val EmeraldOnSecondaryDark = Color(0xFF022C22)
val EmeraldSecondaryContainerDark = Color(0xFF064E3B)
val EmeraldOnSecondaryContainerDark = Color(0xFFA7F3D0)

val AmberTertiaryDark = Color(0xFFFBBF24)
val AmberOnTertiaryDark = Color(0xFF451A03)
val AmberTertiaryContainerDark = Color(0xFF78350F)
val AmberOnTertiaryContainerDark = Color(0xFFFEF3C7)

val RoseErrorDark = Color(0xFFFB7185)
val RoseOnErrorDark = Color(0xFF4C0519)
val RoseErrorContainerDark = Color(0xFF881337)
val RoseOnErrorContainerDark = Color(0xFFFFE4E6)

val SlateBackgroundDark = Color(0xFF020617)
val SlateOnBackgroundDark = Color(0xFFF1F5F9)
val SlateSurfaceDark = Color(0xFF0F172A)
val SlateOnSurfaceDark = Color(0xFFF1F5F9)
val SlateSurfaceVariantDark = Color(0xFF1E293B)
val SlateOnSurfaceVariantDark = Color(0xFF94A3B8)
val SlateOutlineDark = Color(0xFF334155)
val SlateOutlineVariantDark = Color(0xFF1E293B)

@Immutable
data class BulkSemanticColors(
    val emerald: Color,
    val emeraldContainer: Color,
    val onEmeraldContainer: Color,
    val amber: Color,
    val amberContainer: Color,
    val onAmberContainer: Color,
    val rose: Color,
    val roseContainer: Color,
    val onRoseContainer: Color,
    val indigoBadge: Color,
    val onIndigoBadge: Color,
    val cardBorder: Color,
    val livePulse: Color,
)

val LightBulkSemanticColors = BulkSemanticColors(
    emerald = Color(0xFF059669),
    emeraldContainer = Color(0xFFECFDF5),
    onEmeraldContainer = Color(0xFF047857),
    amber = Color(0xFFD97706),
    amberContainer = Color(0xFFFFFBEB),
    onAmberContainer = Color(0xFFB45309),
    rose = Color(0xFFE11D48),
    roseContainer = Color(0xFFFFF1F2),
    onRoseContainer = Color(0xFFBE123C),
    indigoBadge = Color(0xFF4F46E5),
    onIndigoBadge = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFE2E8F0),
    livePulse = Color(0xFF10B981),
)

val DarkBulkSemanticColors = BulkSemanticColors(
    emerald = Color(0xFF34D399),
    emeraldContainer = Color(0xFF064E3B),
    onEmeraldContainer = Color(0xFF6EE7B7),
    amber = Color(0xFFFBBF24),
    amberContainer = Color(0xFF451A03),
    onAmberContainer = Color(0xFFFDE68A),
    rose = Color(0xFFFB7185),
    roseContainer = Color(0xFF4C0519),
    onRoseContainer = Color(0xFFFDA4AF),
    indigoBadge = Color(0xFF4F46E5),
    onIndigoBadge = Color(0xFFFFFFFF),
    cardBorder = Color(0xFF1E293B),
    livePulse = Color(0xFF34D399),
)

val LocalBulkSemanticColors = staticCompositionLocalOf { LightBulkSemanticColors }
