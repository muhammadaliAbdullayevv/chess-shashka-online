package com.cso.chessshashka.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun GameTableBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppColors.FeltTableGradient)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Soft tabletop center spotlight + very faint static checkered baize texture
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x38196B4D), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.34f),
                    radius = size.maxDimension * 0.58f
                )
            )
            val sq = 34.dp.toPx()
            val cols = (size.width / sq).toInt() + 1
            val rows = (size.height / sq).toInt() + 1
            for (r in 0..rows) {
                for (c in 0..cols) {
                    if ((r + c) % 2 == 0) {
                        drawRect(
                            color = Color(0x09FFFFFF),
                            topLeft = Offset(c * sq, r * sq),
                            size = androidx.compose.ui.geometry.Size(sq, sq)
                        )
                    }
                }
            }
        }
        content()
    }
}

enum class TactileStyle { GOLD, EMERALD, WOOD, SLATE }

/**
 * Physical 3D beveled push-button with top highlight rim and thick bottom lip.
 */
@Composable
fun TactileGameButton(
    modifier: Modifier = Modifier,
    style: TactileStyle = TactileStyle.GOLD,
    enabled: Boolean = true,
    lipDepth: Dp = 4.dp,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit
) {
    val faceColors = when (style) {
        TactileStyle.GOLD -> listOf(Color(0xFFFFE26E), Color(0xFFF4B11E), Color(0xFFD68D0A))
        TactileStyle.EMERALD -> listOf(Color(0xFF3EF0A3), Color(0xFF12BF74), Color(0xFF0A9458))
        TactileStyle.WOOD -> listOf(Color(0xFF6B4529), Color(0xFF4B2E1A))
        TactileStyle.SLATE -> listOf(Color(0xFF2B3E36), Color(0xFF172720))
    }
    val lipColor = when (style) {
        TactileStyle.GOLD -> Color(0xFF8F5A04)
        TactileStyle.EMERALD -> Color(0xFF065C36)
        TactileStyle.WOOD -> Color(0xFF221208)
        TactileStyle.SLATE -> Color(0xFF09120E)
    }
    val rimColor = when (style) {
        TactileStyle.GOLD -> Color(0xFFFFF3B8)
        TactileStyle.EMERALD -> Color(0xFFA7FAD2)
        TactileStyle.WOOD -> Color(0x66E4B98A)
        TactileStyle.SLATE -> Color(0x33FFFFFF)
    }
    val shape = RoundedCornerShape(AppDimens.ButtonRadius)

    Box(
        modifier = modifier
            .clip(shape)
            .background(if (enabled) lipColor else Color(0xFF1A2822))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(bottom = lipDepth)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    if (enabled) Brush.verticalGradient(faceColors)
                    else Brush.verticalGradient(listOf(Color(0xFF22342C), Color(0xFF1A2822)))
                )
                .border(1.2.dp, if (enabled) rimColor else AppColors.BorderSubtle, shape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content
        )
    }
}

@Composable
fun PremiumCard(
    modifier: Modifier = Modifier,
    borderColor: Color = AppColors.Border,
    topTint: Color = AppColors.BgElevated,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(AppDimens.CardRadius)
    val base = modifier
        .clip(shape)
        .background(Brush.verticalGradient(listOf(topTint, AppColors.BgCard)))
        .border(1.2.dp, borderColor, shape)
    val finalMod = if (onClick != null) base.clickable(onClick = onClick) else base
    Column(modifier = finalMod.padding(14.dp), content = content)
}

@Composable
fun PlayerAvatar(
    username: String,
    avatarId: String = "crown",
    size: Dp = 44.dp,
    ringColor: Color = AppColors.Border,
    online: Boolean = false
) {
    val grad = when (avatarId) {
        "knight" -> listOf(Color(0xFF3B82F6), Color(0xFF1E3A8A))
        "emerald" -> listOf(AppColors.EmeraldBright, AppColors.EmeraldDeep)
        "crimson" -> listOf(Color(0xFFF05268), Color(0xFF881337))
        "violet" -> listOf(Color(0xFFA855F7), Color(0xFF581C87))
        "cyan" -> listOf(Color(0xFF22D3EE), Color(0xFF0E7490))
        else -> listOf(AppColors.GoldBright, AppColors.GoldDeep)
    }
    Box(modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Brush.linearGradient(grad))
                .border(2.dp, ringColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = username.take(1).uppercase(),
                color = Color.White,
                fontSize = (size.value * 0.4f).sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        if (online) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(AppColors.Success)
                    .border(2.dp, AppColors.BgPrimary, CircleShape)
            )
        }
    }
}

/**
 * Custom 3D-shaded metallic Chess King + Knight vector artwork (used on Play Online card).
 */
@Composable
fun Chess3DCardArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Ambient emerald/gold glow behind piece
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0x55F8C32E), Color(0x2208C98A), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.52f),
                radius = w * 0.52f
            ),
            radius = w * 0.52f,
            center = Offset(w * 0.5f, h * 0.52f)
        )
        // Gold cross
        drawLine(AppColors.GoldBright, Offset(w * 0.5f, h * 0.1f), Offset(w * 0.5f, h * 0.24f), strokeWidth = w * 0.06f)
        drawLine(AppColors.GoldBright, Offset(w * 0.41f, h * 0.16f), Offset(w * 0.59f, h * 0.16f), strokeWidth = w * 0.055f)
        // Ivory-gold 3D King body
        val body = Path().apply {
            moveTo(w * 0.34f, h * 0.28f)
            cubicTo(w * 0.38f, h * 0.21f, w * 0.62f, h * 0.21f, w * 0.66f, h * 0.28f)
            lineTo(w * 0.60f, h * 0.46f)
            lineTo(w * 0.69f, h * 0.78f)
            lineTo(w * 0.31f, h * 0.78f)
            lineTo(w * 0.40f, h * 0.46f)
            close()
        }
        drawPath(
            path = body,
            brush = Brush.linearGradient(
                listOf(Color(0xFFFFFFFF), Color(0xFFE6ECF7), Color(0xFF94A4BF)),
                start = Offset(w * 0.3f, h * 0.2f),
                end = Offset(w * 0.7f, h * 0.8f)
            )
        )
        // Gold collar & base
        drawRoundRect(
            brush = AppColors.GoldGradient,
            topLeft = Offset(w * 0.36f, h * 0.44f),
            size = androidx.compose.ui.geometry.Size(w * 0.28f, h * 0.06f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f)
        )
        drawRoundRect(
            brush = AppColors.GoldGradient,
            topLeft = Offset(w * 0.24f, h * 0.78f),
            size = androidx.compose.ui.geometry.Size(w * 0.52f, h * 0.10f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f, 10f)
        )
    }
}

/**
 * Custom 3D-shaded obsidian + ivory Checkers discs artwork (used on Play Checkers card).
 */
@Composable
fun Checkers3DCardArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Back obsidian disc
        val cx1 = w * 0.38f
        val cy1 = h * 0.48f
        drawOval(
            color = Color(0xFF070B14),
            topLeft = Offset(cx1 - w * 0.26f, cy1 - h * 0.12f),
            size = androidx.compose.ui.geometry.Size(w * 0.52f, h * 0.30f)
        )
        drawOval(
            brush = Brush.radialGradient(
                listOf(Color(0xFF4B5563), Color(0xFF192332), Color(0xFF0B101B)),
                center = Offset(cx1 - w * 0.06f, cy1 - h * 0.06f),
                radius = w * 0.35f
            ),
            topLeft = Offset(cx1 - w * 0.26f, cy1 - h * 0.18f),
            size = androidx.compose.ui.geometry.Size(w * 0.52f, h * 0.28f)
        )
        drawOval(
            color = AppColors.EmeraldBright.copy(alpha = 0.5f),
            topLeft = Offset(cx1 - w * 0.18f, cy1 - h * 0.12f),
            size = androidx.compose.ui.geometry.Size(w * 0.36f, h * 0.16f),
            style = Stroke(width = 2.2f)
        )

        // Front ivory disc
        val cx2 = w * 0.64f
        val cy2 = h * 0.62f
        drawOval(
            color = Color(0xFF7B879E),
            topLeft = Offset(cx2 - w * 0.25f, cy2 - h * 0.11f),
            size = androidx.compose.ui.geometry.Size(w * 0.50f, h * 0.29f)
        )
        drawOval(
            brush = Brush.radialGradient(
                listOf(Color(0xFFFFFFFF), Color(0xFFE7D6B7), Color(0xFFA7B2C5)),
                center = Offset(cx2 - w * 0.06f, cy2 - h * 0.06f),
                radius = w * 0.34f
            ),
            topLeft = Offset(cx2 - w * 0.25f, cy2 - h * 0.17f),
            size = androidx.compose.ui.geometry.Size(w * 0.50f, h * 0.27f)
        )
        drawOval(
            color = Color(0xFF94A3B8),
            topLeft = Offset(cx2 - w * 0.17f, cy2 - h * 0.11f),
            size = androidx.compose.ui.geometry.Size(w * 0.34f, h * 0.15f),
            style = Stroke(width = 2f)
        )
    }
}

/**
 * Hexagonal metallic 3D Achievement Badge (no emojis).
 */
@Composable
fun HexAchievementBadge(
    id: String,
    tier: String,
    unlocked: Boolean,
    title: String,
    modifier: Modifier = Modifier
) {
    val palette = when (tier) {
        "silver" -> listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF475569))
        "emerald" -> listOf(AppColors.EmeraldBright, AppColors.EmeraldPrimary, AppColors.EmeraldDeep)
        "purple" -> listOf(Color(0xFFC084FC), Color(0xFF9333EA), Color(0xFF4C1D95))
        else -> listOf(AppColors.GoldBright, AppColors.GoldPrimary, AppColors.GoldDeep)
    }
    val icon = when (id) {
        "champion" -> Icons.Rounded.EmojiEvents
        "rising_star" -> Icons.Rounded.Star
        "strategist" -> Icons.Rounded.TrackChanges
        "winning_streak" -> Icons.Rounded.LocalFireDepartment
        "chess_master" -> Icons.Rounded.Shield
        "checkers_master" -> Icons.Rounded.WorkspacePremium
        else -> Icons.Rounded.MilitaryTech
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(AppColors.BgCard)
            .border(1.dp, if (unlocked) AppColors.GoldPrimary.copy(alpha = 0.6f) else AppColors.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier.size(44.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val cx = size.width / 2f
                val cy = size.height / 2f
                val hex = Path().apply {
                    for (i in 0..5) {
                        val angle = Math.toRadians((60 * i - 30).toDouble())
                        val x = cx + (r * kotlin.math.cos(angle)).toFloat()
                        val y = cy + (r * kotlin.math.sin(angle)).toFloat()
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                drawPath(
                    hex,
                    brush = if (unlocked) Brush.linearGradient(palette)
                    else Brush.linearGradient(listOf(AppColors.BgElevated, AppColors.BgSecondary))
                )
                drawPath(
                    hex,
                    color = if (unlocked) AppColors.GoldBright else AppColors.Border,
                    style = Stroke(width = 2.4f)
                )
            }
            Icon(
                imageVector = if (unlocked) icon else Icons.Rounded.Lock,
                contentDescription = title,
                tint = if (unlocked) AppColors.BgPrimary else AppColors.TextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = title,
            color = if (unlocked) AppColors.TextPrimary else AppColors.TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
