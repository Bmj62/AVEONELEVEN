package com.example.match

import com.example.core.PitchConstants
import com.example.core.Vec3
import com.example.model.PlayerData
import com.example.model.PlayerPosition
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class PlayerActionState {
    IDLE,
    RUN,
    SPRINT,
    DRIBBLE,
    PASS,
    SHOOT,
    SLIDE_TACKLE,
    STAND_TACKLE,
    JUMP,
    HEADER,
    GK_DIVE,
    CELEBRATE
}

enum class AIState {
    BALL_CARRIER,
    SUPPORT_RUNNER,
    STRIKER,
    WINGER,
    CENTRAL_MID,
    DEFENSIVE_MID,
    OVERLAPPING_FULLBACK,
    RECEIVER,
    PRESSER,
    MARKER,
    DEFENSIVE_LINE,
    COVER_DEFENDER,
    INTERCEPTOR,
    TACKLER,
    GK_POSITION,
    GK_RUSH,
    GK_DIVE,
    GK_DISTRIBUTE
}

data class PlayerAgent(
    val id: String,
    val data: PlayerData,
    val isHome: Boolean,
    val slotIndex: Int,
    val assignedPosition: PlayerPosition,
    val position: Vec3 = Vec3.ZERO,
    val velocity: Vec3 = Vec3.ZERO,
    val facingYaw: Float = if (isHome) 0f else PI.toFloat(),
    val stamina: Float = data.currentFitness,
    val actionState: PlayerActionState = PlayerActionState.IDLE,
    val aiState: AIState = AIState.CENTRAL_MID,
    val actionTimerSec: Float = 0f,
    val tackleCooldownSec: Float = 0f,
    val pickupCooldownSec: Float = 0f,
    val diveDir: Vec3 = Vec3.ZERO,
    val animPhase: Float = 0f,
    val yellowCards: Int = 0,
    val sentOff: Boolean = false,
    val isUserControlled: Boolean = false
) {
    val maxRunSpeed: Float
        get() {
            val base = 6.2f + (data.attributes.speed / 100f) * 2.4f
            val staminaFactor = 0.72f + (stamina / 100f) * 0.28f
            return base * staminaFactor
        }

    val sprintSpeed: Float
        get() = maxRunSpeed * 1.24f

    val dribbleSpeed: Float
        get() = maxRunSpeed * (0.86f + (data.attributes.dribbling / 100f) * 0.11f)
}

/**
 * Handles 360-degree player locomotion, smooth turning, acceleration/deceleration,
 * stamina drain/recovery, slide/stand tackle momentum, GK dive motion, and collision avoidance.
 */
object PlayerMovementSystem {

    fun moveAgentToward(
        agent: PlayerAgent,
        desiredDirection: Vec3,
        sprint: Boolean,
        hasBall: Boolean,
        dt: Float
    ): PlayerAgent {
        if (agent.sentOff) {
            return agent.copy(
                position = Vec3(0f, 0f, -PitchConstants.HALF_WIDTH - 4f),
                velocity = Vec3.ZERO,
                actionState = PlayerActionState.IDLE
            )
        }

        var timer = max(0f, agent.actionTimerSec - dt)
        val tackleCd = max(0f, agent.tackleCooldownSec - dt)
        val pickupCd = max(0f, agent.pickupCooldownSec - dt)

        // Handle locked animation states (slide tackle, GK dive, kick follow-through)
        if (timer > 0f && (agent.actionState == PlayerActionState.SLIDE_TACKLE ||
                agent.actionState == PlayerActionState.GK_DIVE)
        ) {
            val slideFriction = if (agent.actionState == PlayerActionState.SLIDE_TACKLE) 0.94f else 0.96f
            val nextVel = agent.velocity * slideFriction
            val nextPos = clampToPlayArea(agent.position + nextVel * dt, agent.assignedPosition == PlayerPosition.GK)
            val nextState = if (timer <= 0.01f) PlayerActionState.IDLE else agent.actionState
            return agent.copy(
                position = nextPos,
                velocity = nextVel,
                actionTimerSec = timer,
                tackleCooldownSec = tackleCd,
                pickupCooldownSec = pickupCd,
                actionState = nextState,
                animPhase = agent.animPhase + dt * 8f
            )
        }

        val inputDir = desiredDirection.flat()
        val inputMag = inputDir.horizontalLength().coerceIn(0f, 1f)
        val isSprinting = sprint && inputMag > 0.2f && agent.stamina > 8f

        val targetSpeed = when {
            inputMag < 0.05f -> 0f
            hasBall -> if (isSprinting) agent.dribbleSpeed * 1.12f else agent.dribbleSpeed
            isSprinting -> agent.sprintSpeed
            else -> agent.maxRunSpeed * inputMag
        }

        val normDir = if (inputMag > 0.05f) inputDir / inputMag else Vec3.ZERO
        val targetVel = normDir * targetSpeed

        val accel = if (targetSpeed > agent.velocity.horizontalLength()) {
            16f + (agent.data.attributes.acceleration / 100f) * 10f
        } else {
            22f
        }

        val blend = (accel * dt).coerceIn(0f, 1f)
        val nextVel = Vec3(
            x = agent.velocity.x + (targetVel.x - agent.velocity.x) * blend,
            y = 0f,
            z = agent.velocity.z + (targetVel.z - agent.velocity.z) * blend
        )

        val nextPos = clampToPlayArea(
            agent.position + nextVel * dt,
            isGk = agent.assignedPosition == PlayerPosition.GK
        )

        val nextYaw = if (inputMag > 0.08f) {
            val targetYaw = atan2(normDir.z, normDir.x)
            lerpAngle(agent.facingYaw, targetYaw, (11f * dt).coerceIn(0f, 1f))
        } else {
            agent.facingYaw
        }

        val staminaDelta = when {
            isSprinting -> -(6.2f - (agent.data.attributes.stamina / 100f) * 2.5f) * dt
            inputMag < 0.1f -> 3.4f * dt
            else -> 1.1f * dt
        }
        val nextStamina = (agent.stamina + staminaDelta).coerceIn(0f, 100f)

        val speed = nextVel.horizontalLength()
        val actionState = when {
            timer > 0f && (agent.actionState == PlayerActionState.PASS ||
                agent.actionState == PlayerActionState.SHOOT ||
                agent.actionState == PlayerActionState.STAND_TACKLE ||
                agent.actionState == PlayerActionState.CELEBRATE) -> agent.actionState
            hasBall && speed > 0.3f -> PlayerActionState.DRIBBLE
            isSprinting && speed > 1.5f -> PlayerActionState.SPRINT
            speed > 0.4f -> PlayerActionState.RUN
            else -> PlayerActionState.IDLE
        }

        return agent.copy(
            position = nextPos,
            velocity = nextVel,
            facingYaw = nextYaw,
            stamina = nextStamina,
            actionState = actionState,
            actionTimerSec = timer,
            tackleCooldownSec = tackleCd,
            pickupCooldownSec = pickupCd,
            animPhase = agent.animPhase + speed * dt * 1.45f
        )
    }

    fun applySoftSeparation(agents: List<PlayerAgent>): List<PlayerAgent> {
        var result: MutableList<PlayerAgent>? = null
        val minDist = PitchConstants.PLAYER_RADIUS * 1.95f
        val minDistSq = minDist * minDist

        for (i in agents.indices) {
            val a = agents[i]
            if (a.sentOff) continue
            var pushX = 0f
            var pushZ = 0f
            for (j in agents.indices) {
                if (i == j) continue
                val b = agents[j]
                if (b.sentOff) continue
                val dx = a.position.x - b.position.x
                val dz = a.position.z - b.position.z
                val dSq = dx * dx + dz * dz
                if (dSq in 1e-5f..minDistSq) {
                    val d = kotlin.math.sqrt(dSq)
                    val overlap = (minDist - d) * 0.35f
                    pushX += (dx / d) * overlap
                    pushZ += (dz / d) * overlap
                }
            }
            if (pushX != 0f || pushZ != 0f) {
                val mutable = result ?: agents.toMutableList().also { result = it }
                mutable[i] = a.copy(
                    position = clampToPlayArea(
                        a.position + Vec3(pushX, 0f, pushZ),
                        a.assignedPosition == PlayerPosition.GK
                    )
                )
            }
        }
        return result ?: agents
    }

    private fun clampToPlayArea(pos: Vec3, isGk: Boolean): Vec3 {
        val margin = if (isGk) 0.5f else 2.0f
        return Vec3(
            x = pos.x.coerceIn(-PitchConstants.HALF_LENGTH - margin, PitchConstants.HALF_LENGTH + margin),
            y = 0f,
            z = pos.z.coerceIn(-PitchConstants.HALF_WIDTH - margin, PitchConstants.HALF_WIDTH + margin)
        )
    }

    private fun lerpAngle(from: Float, to: Float, t: Float): Float {
        var diff = (to - from) % (2f * PI.toFloat())
        if (diff > PI.toFloat()) diff -= 2f * PI.toFloat()
        if (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
        return from + diff * t
    }
}
