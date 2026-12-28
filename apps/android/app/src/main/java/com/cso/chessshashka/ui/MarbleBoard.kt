package com.cso.chessshashka.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cso.chessshashka.engine.PlayerColor

@Composable
fun MarbleBoard(
    gameType: String, // "shashka" or "chess"
    orientation: PlayerColor,
    turn: PlayerColor,
    canInteract: Boolean,
    shashkaBoard: Array<Array<Char?>>?,
    chessBoard: Array<Array<Char?>>?,
    chessInCheck: Boolean,
    selectedSquare: String?,
    legalTargets: Map<String, Boolean>, // sq -> isCapture
    mandatorySources: Set<String>,
    lastMove: Pair<String, String>?,
    hintMove: Pair<String, String>? = null,
    isNight: Boolean = false,
    onSquareTap: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val files = "abcdefgh"
    val rows = if (orientation == PlayerColor.W) (0..7).toList() else (7 downTo 0).toList()
    val cols = if (orientation == PlayerColor.W) (0..7).toList() else (7 downTo 0).toList()

    // Natural Warm Walnut & Cream Maple frame (never blue!)
    val frameColors = if (isNight) {
        listOf(Color(0xFF4B3323), Color(0xFF382418), Color(0xFF2B1B11))
    } else {
        listOf(Color(0xFF6B472E), Color(0xFF543622), Color(0xFF422919))
    }
    val coordColor = Color(0xFFEBD9BE)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .shadow(12.dp, RoundedCornerShape(16.dp), ambientColor = Color(0x330F172A))
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(frameColors))
            .border(1.2.dp, Color(0x66D4B282), RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top coordinates
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                cols.forEach { c ->
                    Text(
                        text = files[c].toString(),
                        fontSize = 10.sp,
                        color = coordColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left rank numbers
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceAround
                ) {
                    rows.forEach { r ->
                        Text(
                            text = (8 - r).toString(),
                            fontSize = 10.sp,
                            color = coordColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // 8x8 Interactive Board Canvas — strictly 1:1 square!
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .semantics {
                            contentDescription = "${if (gameType == "chess") "Chess" else "Shashka"} board, ${if (turn == PlayerColor.W) "White" else "Black"} to move"
                        }
                        .clip(RoundedCornerShape(5.dp))
                        .border(1.dp, Color(0x88362012), RoundedCornerShape(5.dp))
                        .pointerInput(orientation, canInteract, selectedSquare, legalTargets) {
                            detectTapGestures { offset ->
                                if (!canInteract) return@detectTapGestures
                                val sqSize = size.width / 8f
                                val cIdx = (offset.x / sqSize).toInt().coerceIn(0, 7)
                                val rIdx = (offset.y / sqSize).toInt().coerceIn(0, 7)
                                val r = rows[rIdx]
                                val c = cols[cIdx]
                                val sq = "${files[c]}${8 - r}"
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSquareTap(sq)
                            }
                        }
                ) {
                    val sq = size.width / 8f
                    for (ri in 0..7) {
                        for (ci in 0..7) {
                            val r = rows[ri]
                            val c = cols[ci]
                            val sqName = "${files[c]}${8 - r}"
                            val isDark = (r + c) % 2 == 1
                            val topLeft = Offset(ci * sq, ri * sq)

                            val lightColors = if (gameType == "chess") {
                                listOf(Color(0xFFEEE1C7), Color(0xFFE8D9BC), Color(0xFFDFCEAD))
                            } else {
                                listOf(Color(0xFFEDDEC2), Color(0xFFE7D6B7), Color(0xFFDDC8A4))
                            }
                            val darkColors = if (gameType == "chess") {
                                listOf(Color(0xFF6B8981), Color(0xFF607D75), Color(0xFF546F68))
                            } else {
                                listOf(Color(0xFF3E5851), Color(0xFF344B45), Color(0xFF2B3F3A))
                            }
                            val sqBrush = Brush.linearGradient(
                                colors = if (isDark) darkColors else lightColors,
                                start = topLeft,
                                end = Offset(topLeft.x + sq, topLeft.y + sq)
                            )
                            drawRect(brush = sqBrush, topLeft = topLeft, size = Size(sq, sq))

                            // Subtle woodgrain line
                            drawLine(
                                color = if (isDark) Color(0x182C1709) else Color(0x188B633F),
                                start = Offset(topLeft.x + sq * 0.08f, topLeft.y + sq * 0.72f),
                                end = Offset(topLeft.x + sq * 0.92f, topLeft.y + sq * 0.28f),
                                strokeWidth = 1.1f
                            )

                            val accentFill = Color(0x52F8C32E)
                            val accentStroke = AppColors.SelectedSquare

                            if (lastMove != null && (lastMove.first == sqName || lastMove.second == sqName)) {
                                drawRect(
                                    color = if (gameType == "chess") Color(0x45F8C32E) else Color(0x4016C98B),
                                    topLeft = topLeft,
                                    size = Size(sq, sq)
                                )
                            }
                            if (hintMove != null && (hintMove.first == sqName || hintMove.second == sqName)) {
                                drawRect(color = accentFill, topLeft = topLeft, size = Size(sq, sq))
                                drawRect(
                                    color = accentStroke,
                                    topLeft = topLeft,
                                    size = Size(sq, sq),
                                    style = Stroke(width = 3.5f)
                                )
                            }
                            if (selectedSquare == sqName) {
                                drawRect(color = accentFill, topLeft = topLeft, size = Size(sq, sq))
                                drawRect(
                                    color = accentStroke,
                                    topLeft = topLeft,
                                    size = Size(sq, sq),
                                    style = Stroke(width = 3.6f)
                                )
                            }
                            if (sqName in mandatorySources && selectedSquare != sqName) {
                                drawCircle(
                                    color = Color(0xCCF59E0B),
                                    radius = sq * 0.44f,
                                    center = Offset(topLeft.x + sq / 2f, topLeft.y + sq / 2f),
                                    style = Stroke(width = 3f)
                                )
                            }

                            val center = Offset(topLeft.x + sq / 2f, topLeft.y + sq / 2f)

                            if (gameType == "shashka" && shashkaBoard != null) {
                                val p = shashkaBoard[r][c]
                                if (p != null) {
                                    drawShashkaDisc(center, sq, p)
                                }
                            } else if (gameType == "chess" && chessBoard != null) {
                                val cp = chessBoard[r][c]
                                if (cp != null) {
                                    if (chessInCheck &&
                                        ((turn == PlayerColor.W && cp == 'K') || (turn == PlayerColor.B && cp == 'k'))
                                    ) {
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                listOf(Color(0xD9EF4444), Color(0x00EF4444)),
                                                center = center,
                                                radius = sq * 0.55f
                                            ),
                                            radius = sq * 0.52f,
                                            center = center
                                        )
                                    }
                                    drawChessPiece(center, sq, cp)
                                }
                            }

                            val capFlag = legalTargets[sqName]
                            if (capFlag != null) {
                                if (capFlag) {
                                    drawCircle(
                                        color = AppColors.CaptureIndicator,
                                        radius = sq * 0.43f,
                                        center = center,
                                        style = Stroke(width = sq * 0.085f)
                                    )
                                } else {
                                    drawCircle(
                                        color = AppColors.LegalMoveIndicator,
                                        radius = sq * 0.16f,
                                        center = center
                                    )
                                }
                            }
                        }
                    }
                }

                // Right rank numbers
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceAround
                ) {
                    rows.forEach { r ->
                        Text(
                            text = (8 - r).toString(),
                            fontSize = 10.sp,
                            color = coordColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Bottom coordinates
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                cols.forEach { c ->
                    Text(
                        text = files[c].toString(),
                        fontSize = 10.sp,
                        color = coordColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawShashkaDisc(center: Offset, sq: Float, piece: Char) {
    val isWhite = piece == 'w' || piece == 'W'
    val isDamka = piece == 'W' || piece == 'B'
    val r = sq * 0.39f

    // Cast drop shadow
    drawCircle(
        color = Color(0x70000000),
        radius = r * 1.03f,
        center = Offset(center.x + sq * 0.03f, center.y + sq * 0.08f)
    )
    // 3D rim edge (classic natural ivory & dark ebony)
    drawCircle(
        color = if (isWhite) Color(0xFFA8967B) else Color(0xFF0E0B09),
        radius = r,
        center = Offset(center.x, center.y + sq * 0.045f)
    )
    // Top face radial sheen
    val faceBrush = Brush.radialGradient(
        colors = if (isWhite) {
            listOf(Color(0xFFFFFDF7), Color(0xFFF0E5D1), Color(0xFFCBB899))
        } else {
            listOf(Color(0xFF473E38), Color(0xFF241E1A), Color(0xFF100C0A))
        },
        center = Offset(center.x - r * 0.25f, center.y - r * 0.28f),
        radius = r * 1.4f
    )
    drawCircle(brush = faceBrush, radius = r, center = center)
    drawCircle(
        color = if (isWhite) Color(0xFF9F8E73) else Color(0xFF4F453E),
        radius = r,
        center = center,
        style = Stroke(width = 2f)
    )
    // Lathe-turned grooves
    val grooveDark = if (isWhite) Color(0x556E5F48) else Color(0x28FFFFFF)
    val grooveLight = if (isWhite) Color(0xAAFFFFFF) else Color(0x77000000)
    drawCircle(color = grooveDark, radius = r * 0.78f, center = center, style = Stroke(width = 2.4f))
    drawCircle(color = grooveLight, radius = r * 0.56f, center = center, style = Stroke(width = 1.8f))
    drawCircle(color = grooveDark, radius = r * 0.34f, center = center, style = Stroke(width = 2f))

    if (isDamka) {
        drawCircle(color = Color(0x881A1410), radius = r * 0.42f, center = center)
        drawCircle(color = Color(0xFFD9A441), radius = r * 0.42f, center = center, style = Stroke(width = 2f))
        val crown = Path().apply {
            val cw = r * 0.26f
            val ch = r * 0.20f
            moveTo(center.x - cw, center.y + ch * 0.65f)
            lineTo(center.x - cw * 1.15f, center.y - ch * 0.45f)
            lineTo(center.x - cw * 0.45f, center.y + ch * 0.1f)
            lineTo(center.x, center.y - ch * 0.9f)
            lineTo(center.x + cw * 0.45f, center.y + ch * 0.1f)
            lineTo(center.x + cw * 1.15f, center.y - ch * 0.45f)
            lineTo(center.x + cw, center.y + ch * 0.65f)
            close()
        }
        drawPath(crown, color = Color(0xFFF3C860))
        drawPath(crown, color = Color(0xFF5C4310), style = Stroke(width = 1.2f))
    }
}

private fun DrawScope.drawChessPiece(center: Offset, sq: Float, piece: Char) {
    val isWhite = piece.isUpperCase()
    val fillBrush = Brush.linearGradient(
        colors = if (isWhite) {
            listOf(Color(0xFFFFFDF7), Color(0xFFF2E6D2), Color(0xFFCBB797))
        } else {
            listOf(Color(0xFF4B423C), Color(0xFF251F1B), Color(0xFF0E0B09))
        },
        start = Offset(center.x - sq * 0.3f, center.y - sq * 0.4f),
        end = Offset(center.x + sq * 0.3f, center.y + sq * 0.4f)
    )
    val outline = if (isWhite) Color(0xFF423528) else Color(0xFF090706)
    val accent = if (isWhite) Color(0xFF836F58) else Color(0xFFD9A441)

    drawOval(
        color = Color(0x66000000),
        topLeft = Offset(center.x - sq * 0.31f, center.y + sq * 0.29f),
        size = Size(sq * 0.62f, sq * 0.14f)
    )

    val basePath = Path().apply {
        moveTo(center.x - sq * 0.28f, center.y + sq * 0.36f)
        lineTo(center.x + sq * 0.28f, center.y + sq * 0.36f)
        lineTo(center.x + sq * 0.23f, center.y + sq * 0.26f)
        lineTo(center.x - sq * 0.23f, center.y + sq * 0.26f)
        close()
    }

    val bodyPath = Path()
    when (piece.lowercaseChar()) {
        'p' -> {
            bodyPath.moveTo(center.x - sq * 0.20f, center.y + sq * 0.26f)
            bodyPath.cubicTo(
                center.x - sq * 0.14f, center.y + sq * 0.06f,
                center.x - sq * 0.08f, center.y - sq * 0.02f,
                center.x, center.y - sq * 0.10f
            )
            bodyPath.cubicTo(
                center.x + sq * 0.08f, center.y - sq * 0.02f,
                center.x + sq * 0.14f, center.y + sq * 0.06f,
                center.x + sq * 0.20f, center.y + sq * 0.26f
            )
            bodyPath.close()
            drawPath(bodyPath, brush = fillBrush)
            drawPath(bodyPath, color = outline, style = Stroke(width = 2.2f))
            drawCircle(brush = fillBrush, radius = sq * 0.125f, center = Offset(center.x, center.y - sq * 0.19f))
            drawCircle(color = outline, radius = sq * 0.125f, center = Offset(center.x, center.y - sq * 0.19f), style = Stroke(width = 2.2f))
        }
        'r' -> {
            bodyPath.moveTo(center.x - sq * 0.21f, center.y + sq * 0.26f)
            bodyPath.lineTo(center.x - sq * 0.17f, center.y - sq * 0.16f)
            bodyPath.lineTo(center.x - sq * 0.23f, center.y - sq * 0.22f)
            bodyPath.lineTo(center.x - sq * 0.23f, center.y - sq * 0.34f)
            bodyPath.lineTo(center.x - sq * 0.12f, center.y - sq * 0.34f)
            bodyPath.lineTo(center.x - sq * 0.12f, center.y - sq * 0.26f)
            bodyPath.lineTo(center.x - sq * 0.05f, center.y - sq * 0.26f)
            bodyPath.lineTo(center.x - sq * 0.05f, center.y - sq * 0.34f)
            bodyPath.lineTo(center.x + sq * 0.05f, center.y - sq * 0.34f)
            bodyPath.lineTo(center.x + sq * 0.05f, center.y - sq * 0.26f)
            bodyPath.lineTo(center.x + sq * 0.12f, center.y - sq * 0.26f)
            bodyPath.lineTo(center.x + sq * 0.12f, center.y - sq * 0.34f)
            bodyPath.lineTo(center.x + sq * 0.23f, center.y - sq * 0.34f)
            bodyPath.lineTo(center.x + sq * 0.23f, center.y - sq * 0.22f)
            bodyPath.lineTo(center.x + sq * 0.17f, center.y - sq * 0.16f)
            bodyPath.lineTo(center.x + sq * 0.21f, center.y + sq * 0.26f)
            bodyPath.close()
            drawPath(bodyPath, brush = fillBrush)
            drawPath(bodyPath, color = outline, style = Stroke(width = 2.2f))
        }
        'n' -> {
            bodyPath.moveTo(center.x - sq * 0.20f, center.y + sq * 0.26f)
            bodyPath.cubicTo(
                center.x - sq * 0.04f, center.y + sq * 0.05f,
                center.x + sq * 0.05f, center.y - sq * 0.06f,
                center.x - sq * 0.14f, center.y - sq * 0.06f
            )
            bodyPath.lineTo(center.x - sq * 0.24f, center.y - sq * 0.12f)
            bodyPath.lineTo(center.x - sq * 0.10f, center.y - sq * 0.30f)
            bodyPath.lineTo(center.x - sq * 0.04f, center.y - sq * 0.37f)
            bodyPath.cubicTo(
                center.x + sq * 0.20f, center.y - sq * 0.32f,
                center.x + sq * 0.28f, center.y - sq * 0.06f,
                center.x + sq * 0.22f, center.y + sq * 0.26f
            )
            bodyPath.close()
            drawPath(bodyPath, brush = fillBrush)
            drawPath(bodyPath, color = outline, style = Stroke(width = 2.2f))
            drawCircle(color = accent, radius = sq * 0.025f, center = Offset(center.x - sq * 0.07f, center.y - sq * 0.22f))
        }
        'b' -> {
            bodyPath.moveTo(center.x - sq * 0.20f, center.y + sq * 0.26f)
            bodyPath.cubicTo(
                center.x - sq * 0.24f, center.y - sq * 0.04f,
                center.x - sq * 0.14f, center.y - sq * 0.22f,
                center.x, center.y - sq * 0.30f
            )
            bodyPath.cubicTo(
                center.x + sq * 0.14f, center.y - sq * 0.22f,
                center.x + sq * 0.24f, center.y - sq * 0.04f,
                center.x + sq * 0.20f, center.y + sq * 0.26f
            )
            bodyPath.close()
            drawPath(bodyPath, brush = fillBrush)
            drawPath(bodyPath, color = outline, style = Stroke(width = 2.2f))
            drawCircle(brush = fillBrush, radius = sq * 0.055f, center = Offset(center.x, center.y - sq * 0.35f))
            drawCircle(color = outline, radius = sq * 0.055f, center = Offset(center.x, center.y - sq * 0.35f), style = Stroke(width = 2f))
            drawLine(color = accent, start = Offset(center.x, center.y - sq * 0.16f), end = Offset(center.x, center.y + sq * 0.02f), strokeWidth = 2.2f)
            drawLine(color = accent, start = Offset(center.x - sq * 0.07f, center.y - sq * 0.07f), end = Offset(center.x + sq * 0.07f, center.y - sq * 0.07f), strokeWidth = 2.2f)
        }
        'q' -> {
            bodyPath.moveTo(center.x - sq * 0.22f, center.y + sq * 0.26f)
            bodyPath.lineTo(center.x - sq * 0.30f, center.y - sq * 0.18f)
            bodyPath.lineTo(center.x - sq * 0.14f, center.y + sq * 0.02f)
            bodyPath.lineTo(center.x - sq * 0.12f, center.y - sq * 0.27f)
            bodyPath.lineTo(center.x, center.y - sq * 0.02f)
            bodyPath.lineTo(center.x + sq * 0.12f, center.y - sq * 0.27f)
            bodyPath.lineTo(center.x + sq * 0.14f, center.y + sq * 0.02f)
            bodyPath.lineTo(center.x + sq * 0.30f, center.y - sq * 0.18f)
            bodyPath.lineTo(center.x + sq * 0.22f, center.y + sq * 0.26f)
            bodyPath.close()
            drawPath(bodyPath, brush = fillBrush)
            drawPath(bodyPath, color = outline, style = Stroke(width = 2.2f))
            for (pt in listOf(
                Offset(center.x - sq * 0.30f, center.y - sq * 0.21f),
                Offset(center.x - sq * 0.12f, center.y - sq * 0.30f),
                Offset(center.x, center.y - sq * 0.33f),
                Offset(center.x + sq * 0.12f, center.y - sq * 0.30f),
                Offset(center.x + sq * 0.30f, center.y - sq * 0.21f)
            )) {
                drawCircle(color = Color(0xFFD9A441), radius = sq * 0.042f, center = pt)
                drawCircle(color = outline, radius = sq * 0.042f, center = pt, style = Stroke(width = 1.4f))
            }
        }
        'k' -> {
            bodyPath.moveTo(center.x - sq * 0.22f, center.y + sq * 0.26f)
            bodyPath.cubicTo(
                center.x - sq * 0.32f, center.y + sq * 0.02f,
                center.x - sq * 0.24f, center.y - sq * 0.16f,
                center.x, center.y - sq * 0.16f
            )
            bodyPath.cubicTo(
                center.x + sq * 0.24f, center.y - sq * 0.16f,
                center.x + sq * 0.32f, center.y + sq * 0.02f,
                center.x + sq * 0.22f, center.y + sq * 0.26f
            )
            bodyPath.close()
            drawPath(bodyPath, brush = fillBrush)
            drawPath(bodyPath, color = outline, style = Stroke(width = 2.2f))
            drawLine(color = Color(0xFFD9A441), start = Offset(center.x, center.y - sq * 0.18f), end = Offset(center.x, center.y - sq * 0.38f), strokeWidth = 3.2f)
            drawLine(color = Color(0xFFD9A441), start = Offset(center.x - sq * 0.09f, center.y - sq * 0.30f), end = Offset(center.x + sq * 0.09f, center.y - sq * 0.30f), strokeWidth = 3.2f)
        }
    }

    drawPath(basePath, brush = fillBrush)
    drawPath(basePath, color = outline, style = Stroke(width = 2.2f))
}
