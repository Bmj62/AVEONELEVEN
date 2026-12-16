package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.BadgeIcon
import com.example.model.BadgeShape
import com.example.model.ClubIdentity
import com.example.model.KitDesign
import com.example.model.KitPattern

@Composable
fun ClubBadgeView(
    identity: ClubIdentity,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    val primary = Color(identity.badgePrimaryHex)
    val secondary = Color(identity.badgeSecondaryHex)

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        val path = Path().apply {
            when (identity.badgeShape) {
                BadgeShape.SHIELD -> {
                    moveTo(w * 0.12f, h * 0.12f)
                    lineTo(w * 0.88f, h * 0.12f)
                    lineTo(w * 0.88f, h * 0.56f)
                    quadraticTo(w * 0.88f, h * 0.82f, w * 0.5f, h * 0.94f)
                    quadraticTo(w * 0.12f, h * 0.82f, w * 0.12f, h * 0.56f)
                    close()
                }
                BadgeShape.CREST -> {
                    moveTo(w * 0.5f, h * 0.06f)
                    lineTo(w * 0.9f, h * 0.22f)
                    lineTo(w * 0.82f, h * 0.72f)
                    lineTo(w * 0.5f, h * 0.94f)
                    lineTo(w * 0.18f, h * 0.72f)
                    lineTo(w * 0.1f, h * 0.22f)
                    close()
                }
                BadgeShape.DIAMOND -> {
                    moveTo(w * 0.5f, h * 0.06f)
                    lineTo(w * 0.92f, h * 0.5f)
                    lineTo(w * 0.5f, h * 0.94f)
                    lineTo(w * 0.08f, h * 0.5f)
                    close()
                }
                BadgeShape.CIRCLE -> {
                    addOval(androidx.compose.ui.geometry.Rect(w * 0.08f, h * 0.08f, w * 0.92f, h * 0.92f))
                }
            }
        }

        drawPath(path, primary)
        clipPath(path) {
            drawRect(
                color = secondary.copy(alpha = 0.22f),
                topLeft = Offset(w * 0.5f, 0f),
                size = Size(w * 0.5f, h)
            )
        }
        drawPath(path, secondary, style = Stroke(width = w * 0.06f))

        // Inner emblem mark
        val cx = w * 0.5f
        val cy = h * 0.49f
        val r = w * 0.17f
        when (identity.badgeIcon) {
            BadgeIcon.CROWN -> {
                val crown = Path().apply {
                    moveTo(cx - r, cy + r * 0.7f)
                    lineTo(cx - r * 1.1f, cy - r * 0.5f)
                    lineTo(cx - r * 0.4f, cy + r * 0.1f)
                    lineTo(cx, cy - r * 0.9f)
                    lineTo(cx + r * 0.4f, cy + r * 0.1f)
                    lineTo(cx + r * 1.1f, cy - r * 0.5f)
                    lineTo(cx + r, cy + r * 0.7f)
                    close()
                }
                drawPath(crown, secondary)
            }
            BadgeIcon.STAR -> {
                drawCircle(secondary, radius = r * 0.85f, center = Offset(cx, cy))
                drawCircle(primary, radius = r * 0.35f, center = Offset(cx, cy))
            }
            BadgeIcon.BOLT -> {
                val bolt = Path().apply {
                    moveTo(cx + r * 0.2f, cy - r)
                    lineTo(cx - r * 0.6f, cy + r * 0.1f)
                    lineTo(cx + r * 0.05f, cy + r * 0.1f)
                    lineTo(cx - r * 0.2f, cy + r)
                    lineTo(cx + r * 0.65f, cy - r * 0.1f)
                    lineTo(cx, cy - r * 0.1f)
                    close()
                }
                drawPath(bolt, secondary)
            }
            BadgeIcon.EAGLE -> {
                val wing = Path().apply {
                    moveTo(cx - r * 1.2f, cy - r * 0.3f)
                    lineTo(cx, cy + r * 0.7f)
                    lineTo(cx + r * 1.2f, cy - r * 0.3f)
                    lineTo(cx, cy - r * 0.05f)
                    close()
                }
                drawPath(wing, secondary)
            }
            BadgeIcon.BALL -> {
                drawCircle(Color.White, radius = r, center = Offset(cx, cy))
                drawCircle(primary, radius = r * 0.45f, center = Offset(cx, cy))
            }
        }
    }
}

@Composable
fun KitPreviewView(
    kit: KitDesign,
    label: String,
    size: Dp = 74.dp,
    modifier: Modifier = Modifier
) {
    val primary = Color(kit.primaryColorHex)
    val secondary = Color(kit.secondaryColorHex)
    val accent = Color(kit.accentColorHex)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height

            val jersey = Path().apply {
                moveTo(w * 0.26f, h * 0.12f)
                lineTo(w * 0.74f, h * 0.12f)
                lineTo(w * 0.96f, h * 0.34f)
                lineTo(w * 0.82f, h * 0.48f)
                lineTo(w * 0.74f, h * 0.38f)
                lineTo(w * 0.74f, h * 0.90f)
                lineTo(w * 0.26f, h * 0.90f)
                lineTo(w * 0.26f, h * 0.38f)
                lineTo(w * 0.18f, h * 0.48f)
                lineTo(w * 0.04f, h * 0.34f)
                close()
            }

            drawPath(jersey, primary)
            clipPath(jersey) {
                when (kit.pattern) {
                    KitPattern.SOLID -> {}
                    KitPattern.VERTICAL_STRIPES -> {
                        for (i in 0 until 4) {
                            if (i % 2 == 1) {
                                drawRect(
                                    color = secondary,
                                    topLeft = Offset(w * (0.26f + i * 0.12f), 0f),
                                    size = Size(w * 0.09f, h)
                                )
                            }
                        }
                    }
                    KitPattern.HORIZONTAL_HOOPS -> {
                        for (i in 0 until 4) {
                            if (i % 2 == 1) {
                                drawRect(
                                    color = secondary,
                                    topLeft = Offset(0f, h * (0.20f + i * 0.18f)),
                                    size = Size(w, h * 0.12f)
                                )
                            }
                        }
                    }
                    KitPattern.DIAGONAL_SASH -> {
                        val sash = Path().apply {
                            moveTo(w * 0.20f, h * 0.10f)
                            lineTo(w * 0.38f, h * 0.10f)
                            lineTo(w * 0.82f, h * 0.92f)
                            lineTo(w * 0.64f, h * 0.92f)
                            close()
                        }
                        drawPath(sash, secondary)
                    }
                    KitPattern.HALF_AND_HALF -> {
                        drawRect(
                            color = secondary,
                            topLeft = Offset(w * 0.5f, 0f),
                            size = Size(w * 0.5f, h)
                        )
                    }
                }
                // Collar accent
                drawCircle(accent, radius = w * 0.11f, center = Offset(w * 0.5f, h * 0.12f))
            }
            drawPath(jersey, accent.copy(alpha = 0.7f), style = Stroke(width = w * 0.03f))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun OvrBadge(ovr: Int, modifier: Modifier = Modifier) {
    val bg = when {
        ovr >= 85 -> Color(0xFFF59E0B)
        ovr >= 75 -> Color(0xFF10B981)
        ovr >= 65 -> Color(0xFF38BDF8)
        else -> Color(0xFF64748B)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = ovr.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF070F1C)
        )
    }
}

@Composable
fun AttributeBar(label: String, value: Int, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.36f)
        )
        Box(
            modifier = Modifier
                .weight(0.48f)
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((value / 100f).coerceIn(0.1f, 1f))
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        when {
                            value >= 82 -> MaterialTheme.colorScheme.secondary
                            value >= 68 -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.tertiary
                        }
                    )
            )
        }
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.16f)
        )
    }
}
