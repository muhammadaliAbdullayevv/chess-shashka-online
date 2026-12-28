package com.cso.chessshashka.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Royal Emerald Tabletop & Carved Walnut Game Design System Tokens.
 * Designed strictly for a tactile strategy board game (no flat fintech surfaces).
 */
object AppColors {
    // Emerald Baize Tabletop Surfaces
    val BgPrimary = Color(0xFF061812)
    val BgSecondary = Color(0xFF0A241B)
    val BgCard = Color(0xFF0E2B20)
    val BgElevated = Color(0xFF133A2C)
    val BgNav = Color(0xFF1B110B)

    // Carved Walnut Wood Surfaces
    val WoodLight = Color(0xFF6B4529)
    val WoodMid = Color(0xFF4B2E1A)
    val WoodDark = Color(0xFF28170C)
    val WoodBorder = Color(0xFF8E603A)

    // Royal Brass & Gold
    val GoldPrimary = Color(0xFFF4B41E)
    val GoldBright = Color(0xFFFFE06E)
    val GoldDeep = Color(0xFF965F04)

    // Tournament Emerald
    val EmeraldPrimary = Color(0xFF12BF74)
    val EmeraldBright = Color(0xFF3EF0A3)
    val EmeraldDeep = Color(0xFF066139)

    // Warm Ivory & Parchment Typography
    val TextPrimary = Color(0xFFFFF8EC)
    val TextSecondary = Color(0xFFC8D2CA)
    val TextMuted = Color(0xFF83968D)

    val Border = Color(0xFF285542)
    val BorderSubtle = Color(0xFF1B3F31)

    val Danger = Color(0xFFF05268)
    val Success = Color(0xFF20D47A)
    val Info = Color(0xFF55A6F7)

    // Board tokens
    val ChessLightSq = Color(0xFFEAD8B8)
    val ChessDarkSq = Color(0xFF4D7860)
    val ChessWhitePiece = Color(0xFFFFFAF0)
    val ChessBlackPiece = Color(0xFF1B222C)

    val CheckersLightSq = Color(0xFFEAD8B8)
    val CheckersDarkSq = Color(0xFF344B45)
    val CheckersWhitePiece = Color(0xFFF6F0E5)
    val CheckersBlackPiece = Color(0xFF192332)

    val SelectedSquare = Color(0xFFFFD447)
    val LegalMoveIndicator = Color(0xFF16C98B)
    val CaptureIndicator = Color(0xFFE65A64)

    // Medals
    val MedalGold = Color(0xFFFFD700)
    val MedalSilver = Color(0xFFD0D7E2)
    val MedalBronze = Color(0xFFCD7F32)

    val GoldGradient = Brush.verticalGradient(listOf(GoldBright, GoldPrimary, Color(0xFFD68D0A)))
    val EmeraldGradient = Brush.verticalGradient(listOf(EmeraldBright, EmeraldPrimary, Color(0xFF0A9458)))
    val WoodGradient = Brush.verticalGradient(listOf(WoodLight, WoodMid, WoodDark))
    val FeltTableGradient = Brush.verticalGradient(listOf(Color(0xFF0D3326), Color(0xFF092219), Color(0xFF05140F)))
}

object AppDimens {
    val CardRadius = 16.dp
    val ButtonRadius = 14.dp
    val ScreenPadding = 12.dp
}
