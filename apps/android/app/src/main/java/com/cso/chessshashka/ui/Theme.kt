package com.cso.chessshashka.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Shared v5 Design System Tokens matching the Chess & Checkers specification.
 */
object AppColors {
    val BgPrimary = Color(0xFF080E1C)
    val BgSecondary = Color(0xFF0C1424)
    val BgCard = Color(0xFF111F32)
    val BgElevated = Color(0xFF16263C)
    val BgNav = Color(0xFF0D1729)

    val GoldPrimary = Color(0xFFF8C32E)
    val GoldBright = Color(0xFFFFD95B)
    val GoldDeep = Color(0xFFC99116)

    val EmeraldPrimary = Color(0xFF08C98A)
    val EmeraldBright = Color(0xFF16E6A0)
    val EmeraldDeep = Color(0xFF075E4B)

    val TextPrimary = Color(0xFFF5F7FC)
    val TextSecondary = Color(0xFFA7B2C5)
    val TextMuted = Color(0xFF6F7D94)

    val Border = Color(0xFF25364D)
    val BorderSubtle = Color(0xFF1A2B40)

    val Danger = Color(0xFFF05268)
    val Success = Color(0xFF20C997)
    val Info = Color(0xFF55A6F7)

    // Board tokens
    val ChessLightSq = Color(0xFFE8D9BC)
    val ChessDarkSq = Color(0xFF607D75)
    val ChessWhitePiece = Color(0xFFF8F5EC)
    val ChessBlackPiece = Color(0xFF17212D)

    val CheckersLightSq = Color(0xFFE7D6B7)
    val CheckersDarkSq = Color(0xFF344B45)
    val CheckersWhitePiece = Color(0xFFF6F0E5)
    val CheckersBlackPiece = Color(0xFF192332)

    val SelectedSquare = Color(0xFFF8C32E)
    val LegalMoveIndicator = Color(0xFF16C98B)
    val CaptureIndicator = Color(0xFFE65A64)

    // Medals
    val MedalGold = Color(0xFFFFD700)
    val MedalSilver = Color(0xFFC0C0C0)
    val MedalBronze = Color(0xFFCD7F32)

    val GoldGradient = Brush.linearGradient(listOf(GoldBright, GoldPrimary, GoldDeep))
    val EmeraldGradient = Brush.linearGradient(listOf(EmeraldBright, EmeraldPrimary, EmeraldDeep))
}

object AppDimens {
    val CardRadius = 20.dp
    val ButtonRadius = 16.dp
    val ScreenPadding = 16.dp
}
