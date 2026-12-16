package com.example.ui.controls

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot

data class JoystickVector(val x: Float = 0f, val y: Float = 0f)

/**
 * Pure, unit-testable touch input math for the floating joystick, charge bars, and curve swipes.
 */
object TouchControlMath {
    fun computeJoystickVector(
        originX: Float,
        originY: Float,
        currentX: Float,
        currentY: Float,
        maxRadiusPx: Float,
        sensitivity: Float = 1.0f
    ): JoystickVector {
        if (maxRadiusPx <= 1f) return JoystickVector()
        val dx = (currentX - originX) * sensitivity
        val dy = (currentY - originY) * sensitivity
        val dist = hypot(dx, dy)
        if (dist < maxRadiusPx * 0.08f) return JoystickVector()
        val mag = (dist / maxRadiusPx).coerceIn(0f, 1f)
        return JoystickVector(
            x = (dx / dist) * mag,
            y = (dy / dist) * mag
        )
    }

    fun computeChargePower(elapsedMs: Long, maxHoldMs: Long = 800L): Float {
        val ratio = (elapsedMs.coerceAtLeast(0L).toFloat() / maxHoldMs.coerceAtLeast(100L))
        return (0.28f + ratio * 0.72f).coerceIn(0.28f, 1.0f)
    }

    fun computeSwipeCurve(deltaX: Float, deltaY: Float): Float {
        if (abs(deltaY) < 18f && abs(deltaX) < 18f) return 0f
        return (deltaY / 110f).coerceIn(-1f, 1f)
    }
}

/**
 * Left-side floating virtual joystick with 360-degree movement, sprint toggle,
 * and automatic reset on touch release or cancellation.
 */
@Composable
fun FloatingVirtualJoystick(
    sensitivity: Float,
    onVectorChanged: (x: Float, z: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeOrigin by remember { mutableStateOf<Offset?>(null) }
    var activeKnob by remember { mutableStateOf<Offset?>(null) }
    var currentVec by remember { mutableStateOf(JoystickVector()) }

    Box(
        modifier = modifier
            .testTag("virtual_joystick")
            .pointerInput(sensitivity) {
                val maxRadius = 115f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val origin = down.position
                    activeOrigin = origin
                    activeKnob = origin
                    currentVec = JoystickVector()
                    onVectorChanged(0f, 0f)

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed || event.type == PointerEventType.Release) {
                                break
                            }
                            val pos = change.position
                            val vec = TouchControlMath.computeJoystickVector(
                                origin.x, origin.y, pos.x, pos.y, maxRadius, sensitivity
                            )
                            currentVec = vec
                            activeKnob = Offset(
                                origin.x + vec.x * maxRadius,
                                origin.y + vec.y * maxRadius
                            )
                            onVectorChanged(vec.x, vec.y)
                            change.consume()
                        }
                    } finally {
                        activeOrigin = null
                        activeKnob = null
                        currentVec = JoystickVector()
                        onVectorChanged(0f, 0f)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseCenter = activeOrigin ?: Offset(size.width * 0.36f, size.height * 0.64f)
            val knobCenter = activeKnob ?: baseCenter
            val radius = 78f

            drawCircle(
                color = Color(0x55070F1C),
                radius = radius,
                center = baseCenter
            )
            drawCircle(
                color = Color(0x99FFFFFF),
                radius = radius,
                center = baseCenter,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f)
            )
            drawCircle(
                color = if (activeOrigin != null) Color(0xFF10B981) else Color(0xBBF8FAFC),
                radius = 30f,
                center = knobCenter
            )
        }
    }
}

/**
 * Context-sensitive charge-capable action button supporting tap, hold-to-charge,
 * swipe curve gestures, touch cancellation, and optional haptics.
 */
@Composable
fun MatchActionButton(
    label: String,
    accentColor: Color,
    sizeDp: Dp,
    hapticsEnabled: Boolean,
    testTagName: String,
    onTrigger: (power: Float, swipeCurve: Float) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var isHolding by remember { mutableStateOf(false) }
    var holdStartMs by remember { mutableStateOf(0L) }
    var chargeProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isHolding) {
        if (isHolding) {
            while (isHolding) {
                val elapsed = System.currentTimeMillis() - holdStartMs
                chargeProgress = TouchControlMath.computeChargePower(elapsed)
                delay(24L)
            }
        } else {
            chargeProgress = 0f
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (isHolding) {
            LinearProgressIndicator(
                progress = { chargeProgress },
                color = MaterialTheme.colorScheme.secondary,
                trackColor = Color(0x88070F1C),
                modifier = Modifier
                    .width(sizeDp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(sizeDp)
                .clip(CircleShape)
                .background(if (isHolding) accentColor.copy(alpha = 0.92f) else accentColor.copy(alpha = 0.72f))
                .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                .testTag(testTagName)
                .pointerInput(hapticsEnabled) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startPos = down.position
                        isHolding = true
                        holdStartMs = System.currentTimeMillis()
                        if (hapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }

                        var lastPos = startPos
                        var releasedCleanly = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed || event.type == PointerEventType.Release) {
                                    releasedCleanly = true
                                    break
                                }
                                lastPos = change.position
                                change.consume()
                            }
                        } finally {
                            isHolding = false
                        }
                        if (releasedCleanly) {
                            val elapsed = System.currentTimeMillis() - holdStartMs
                            val power = TouchControlMath.computeChargePower(elapsed)
                            val curve = TouchControlMath.computeSwipeCurve(
                                lastPos.x - startPos.x,
                                lastPos.y - startPos.y
                            )
                            if (hapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            onTrigger(power, curve)
                        }
                    }
                }
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF070F1C)
            )
        }
    }
}
