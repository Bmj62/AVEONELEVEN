package com.example.match

import com.example.core.PhysicsConstants
import com.example.core.PitchConstants
import com.example.core.Vec3
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class BallCollisionEvent {
    NONE,
    GROUND_BOUNCE,
    POST_HIT,
    NET_HIT
}

data class BallState(
    val position: Vec3 = Vec3(0f, PitchConstants.BALL_RADIUS, 0f),
    val velocity: Vec3 = Vec3.ZERO,
    val angularVelocity: Vec3 = Vec3.ZERO,
    val spinYawAngle: Float = 0f,
    val spinPitchAngle: Float = 0f,
    val ownerId: String? = null,
    val lastTouchPlayerId: String? = null,
    val lastTouchIsHome: Boolean = true,
    val lastPasserId: String? = null,
    val lastPasserIsHome: Boolean = true,
    val lastPassIsEligibleForOffside: Boolean = false,
    val trail: List<Vec3> = emptyList()
)

/**
 * Physically grounded 3D football simulation using SI units:
 * - Gravity (9.81 m/s^2)
 * - Quadratic/linear air resistance
 * - Magnus-effect lateral curve from angular velocity
 * - Ground bounce damping and rolling deceleration
 * - Goalpost, crossbar, and goal net collision resolution
 */
class BallPhysics {

    var state: BallState = BallState()
        private set

    fun reset(position: Vec3 = Vec3(0f, PitchConstants.BALL_RADIUS, 0f)) {
        state = BallState(
            position = position.copy(y = max(position.y, PitchConstants.BALL_RADIUS)),
            velocity = Vec3.ZERO,
            angularVelocity = Vec3.ZERO
        )
    }

    fun attachToOwner(playerId: String, isHome: Boolean, position: Vec3, playerVelocity: Vec3) {
        state = state.copy(
            position = position.copy(y = PitchConstants.BALL_RADIUS),
            velocity = playerVelocity,
            angularVelocity = Vec3.ZERO,
            ownerId = playerId,
            lastTouchPlayerId = playerId,
            lastTouchIsHome = isHome
        )
    }

    fun clearOwner() {
        if (state.ownerId != null) {
            state = state.copy(ownerId = null)
        }
    }

    fun applyKick(
        kickerId: String,
        isHome: Boolean,
        targetVelocity: Vec3,
        spin: Vec3 = Vec3.ZERO,
        isPass: Boolean = false,
        eligibleForOffside: Boolean = false
    ) {
        val clampedVel = clampVelocity(targetVelocity)
        val clampedSpin = clampSpin(spin)
        state = state.copy(
            position = state.position.copy(y = max(state.position.y, PitchConstants.BALL_RADIUS + 0.02f)),
            velocity = clampedVel,
            angularVelocity = clampedSpin,
            ownerId = null,
            lastTouchPlayerId = kickerId,
            lastTouchIsHome = isHome,
            lastPasserId = if (isPass) kickerId else state.lastPasserId,
            lastPasserIsHome = if (isPass) isHome else state.lastPasserIsHome,
            lastPassIsEligibleForOffside = if (isPass) eligibleForOffside else false
        )
    }

    fun kickPass(
        kickerId: String,
        isHome: Boolean,
        direction: Vec3,
        powerRatio: Float,
        lofted: Boolean = false,
        eligibleForOffside: Boolean = true
    ) {
        val ratio = powerRatio.coerceIn(0f, 1f)
        val flatDir = direction.horizontalNormalized()
        val speed = if (lofted) {
            PhysicsConstants.CROSS_MIN_SPEED +
                (PhysicsConstants.CROSS_MAX_SPEED - PhysicsConstants.CROSS_MIN_SPEED) * ratio
        } else {
            PhysicsConstants.PASS_MIN_SPEED +
                (PhysicsConstants.PASS_MAX_SPEED - PhysicsConstants.PASS_MIN_SPEED) * ratio
        }
        val vy = if (lofted) 7.5f + ratio * 4.5f else 0.4f + ratio * 1.1f
        val vel = Vec3(flatDir.x * speed, vy, flatDir.z * speed)
        val spin = if (lofted) Vec3(0f, 3.5f, 0f) else Vec3.ZERO
        applyKick(
            kickerId = kickerId,
            isHome = isHome,
            targetVelocity = vel,
            spin = spin,
            isPass = true,
            eligibleForOffside = eligibleForOffside
        )
    }

    fun kickShot(
        kickerId: String,
        isHome: Boolean,
        direction: Vec3,
        powerRatio: Float,
        curveAmount: Float = 0f
    ) {
        val ratio = powerRatio.coerceIn(0f, 1f)
        val flatDir = direction.horizontalNormalized()
        val speed = PhysicsConstants.SHOT_MIN_SPEED +
            (PhysicsConstants.SHOT_MAX_SPEED - PhysicsConstants.SHOT_MIN_SPEED) * ratio
        val vy = 2.1f + ratio * 5.2f
        val vel = Vec3(flatDir.x * speed, vy, flatDir.z * speed)
        val spinY = curveAmount.coerceIn(-1f, 1f) * 22f
        applyKick(
            kickerId = kickerId,
            isHome = isHome,
            targetVelocity = vel,
            spin = Vec3(0f, spinY, 0f),
            isPass = false,
            eligibleForOffside = false
        )
    }

    fun step(dt: Float): BallCollisionEvent {
        if (dt <= 0f) return BallCollisionEvent.NONE
        val stepDt = dt.coerceAtMost(0.05f)

        if (state.ownerId != null) {
            val rollSpeed = state.velocity.horizontalLength()
            val nextTrail = if (rollSpeed > 12f) {
                (state.trail + state.position).takeLast(12)
            } else {
                emptyList()
            }
            state = state.copy(
                spinPitchAngle = state.spinPitchAngle + rollSpeed * stepDt / PitchConstants.BALL_RADIUS,
                trail = nextTrail
            )
            return BallCollisionEvent.NONE
        }

        var pos = state.position
        var vel = state.velocity
        var spin = state.angularVelocity
        var collisionEvent = BallCollisionEvent.NONE

        val inAir = pos.y > PitchConstants.BALL_RADIUS + 0.015f || abs(vel.y) > 0.05f
        if (inAir) {
            // Gravity
            vel = vel.copy(y = vel.y - PhysicsConstants.GRAVITY * stepDt)
            // Air resistance
            val speed = vel.length()
            if (speed > 0.01f) {
                val dragFactor = exp((-PhysicsConstants.AIR_DRAG_COEFF * stepDt).toDouble()).toFloat()
                vel = vel * dragFactor
            }
            // Magnus curve force: F_m ~ (spin x velocity)
            val magnusAccel = spin.cross(vel) * PhysicsConstants.MAGNUS_COEFF
            vel = vel + magnusAccel * stepDt
        } else {
            // Ground rolling deceleration
            val horizSpeed = vel.horizontalLength()
            if (horizSpeed > 0.02f) {
                val newSpeed = max(0f, horizSpeed - PhysicsConstants.GROUND_ROLL_DECEL * stepDt)
                val scale = newSpeed / horizSpeed
                vel = Vec3(vel.x * scale, 0f, vel.z * scale)
            } else {
                vel = Vec3.ZERO
            }
        }

        // Decay angular velocity
        val spinDecay = exp((-PhysicsConstants.SPIN_DECAY * stepDt).toDouble()).toFloat()
        spin = spin * spinDecay

        vel = clampVelocity(vel)
        pos = pos + vel * stepDt

        // Ground bounce
        if (pos.y < PitchConstants.BALL_RADIUS) {
            pos = pos.copy(y = PitchConstants.BALL_RADIUS)
            if (vel.y < -0.75f) {
                vel = Vec3(
                    vel.x * PhysicsConstants.GROUND_SLIDE_FRICTION,
                    -vel.y * PhysicsConstants.BOUNCE_RESTITUTION,
                    vel.z * PhysicsConstants.GROUND_SLIDE_FRICTION
                )
                collisionEvent = BallCollisionEvent.GROUND_BOUNCE
            } else {
                vel = vel.copy(y = 0f)
            }
        }

        // Goalpost & crossbar collisions at both ends (x = -52.5 and x = +52.5)
        val postResult = resolveGoalFrameCollisions(pos, vel)
        pos = postResult.first
        vel = postResult.second
        if (postResult.third) {
            collisionEvent = BallCollisionEvent.POST_HIT
        }

        // Goal net containment & damping
        val netResult = resolveGoalNetCollisions(pos, vel)
        pos = netResult.first
        vel = netResult.second
        if (netResult.third && collisionEvent == BallCollisionEvent.NONE) {
            collisionEvent = BallCollisionEvent.NET_HIT
        }

        vel = clampVelocity(vel)
        val rollDelta = vel.horizontalLength() * stepDt / PitchConstants.BALL_RADIUS
        val nextTrail = when {
            vel.length() > 14f -> (state.trail + pos).takeLast(14)
            state.trail.isEmpty() -> state.trail
            else -> state.trail.drop(1)
        }

        state = state.copy(
            position = pos,
            velocity = vel,
            angularVelocity = spin,
            spinPitchAngle = state.spinPitchAngle + rollDelta,
            spinYawAngle = state.spinYawAngle + spin.y * stepDt,
            trail = nextTrail
        )
        return collisionEvent
    }

    private fun resolveGoalFrameCollisions(
        pos: Vec3,
        vel: Vec3
    ): Triple<Vec3, Vec3, Boolean> {
        var curPos = pos
        var curVel = vel
        var hit = false
        val combinedRadius = PitchConstants.BALL_RADIUS + PitchConstants.GOAL_POST_RADIUS

        // Fast early-out if ball is well away from either goal line
        if (abs(curPos.x) < PitchConstants.HALF_LENGTH - 1.0f) {
            return Triple(curPos, curVel, false)
        }

        var goalSign = -1f
        while (goalSign <= 1f) {
            val goalX = goalSign * PitchConstants.HALF_LENGTH
            // Two vertical posts
            var zSign = -1f
            while (zSign <= 1f) {
                val postZ = zSign * PitchConstants.GOAL_HALF_WIDTH
                if (curPos.y <= PitchConstants.GOAL_HEIGHT + combinedRadius) {
                    val dx = curPos.x - goalX
                    val dz = curPos.z - postZ
                    val distSq = dx * dx + dz * dz
                    if (distSq < combinedRadius * combinedRadius && distSq > 1e-6f) {
                        val dist = sqrt(distSq)
                        val nx = dx / dist
                        val nz = dz / dist
                        curPos = curPos.copy(
                            x = goalX + nx * combinedRadius,
                            z = postZ + nz * combinedRadius
                        )
                        val vn = curVel.x * nx + curVel.z * nz
                        if (vn < 0f) {
                            curVel = curVel.copy(
                                x = (curVel.x - (1f + PhysicsConstants.POST_RESTITUTION) * vn * nx),
                                z = (curVel.z - (1f + PhysicsConstants.POST_RESTITUTION) * vn * nz)
                            )
                            hit = true
                        }
                    }
                }
                zSign += 2f
            }

            // Horizontal crossbar (x = goalX, y = GOAL_HEIGHT, |z| <= GOAL_HALF_WIDTH)
            if (abs(curPos.z) <= PitchConstants.GOAL_HALF_WIDTH + PitchConstants.BALL_RADIUS) {
                val dx = curPos.x - goalX
                val dy = curPos.y - PitchConstants.GOAL_HEIGHT
                val distSq = dx * dx + dy * dy
                if (distSq < combinedRadius * combinedRadius && distSq > 1e-6f) {
                    val dist = sqrt(distSq)
                    val nx = dx / dist
                    val ny = dy / dist
                    curPos = curPos.copy(
                        x = goalX + nx * combinedRadius,
                        y = PitchConstants.GOAL_HEIGHT + ny * combinedRadius
                    )
                    val vn = curVel.x * nx + curVel.y * ny
                    if (vn < 0f) {
                        curVel = curVel.copy(
                            x = curVel.x - (1f + PhysicsConstants.POST_RESTITUTION) * vn * nx,
                            y = curVel.y - (1f + PhysicsConstants.POST_RESTITUTION) * vn * ny
                        )
                        hit = true
                    }
                }
            }
            goalSign += 2f
        }

        return Triple(curPos, curVel, hit)
    }

    private fun resolveGoalNetCollisions(
        pos: Vec3,
        vel: Vec3
    ): Triple<Vec3, Vec3, Boolean> {
        var curPos = pos
        var curVel = vel
        var hitNet = false

        val inGoalWidth = abs(curPos.z) <= PitchConstants.GOAL_HALF_WIDTH
        val underBar = curPos.y <= PitchConstants.GOAL_HEIGHT

        if (inGoalWidth && underBar) {
            val maxBackX = PitchConstants.HALF_LENGTH + PitchConstants.GOAL_DEPTH - PitchConstants.BALL_RADIUS
            if (curPos.x > maxBackX) {
                curPos = curPos.copy(x = maxBackX)
                curVel = Vec3(
                    -abs(curVel.x) * PhysicsConstants.NET_DAMPING,
                    curVel.y * 0.4f,
                    curVel.z * 0.4f
                )
                hitNet = true
            } else if (curPos.x < -maxBackX) {
                curPos = curPos.copy(x = -maxBackX)
                curVel = Vec3(
                    abs(curVel.x) * PhysicsConstants.NET_DAMPING,
                    curVel.y * 0.4f,
                    curVel.z * 0.4f
                )
                hitNet = true
            }

            // Side nets when ball is behind goal line
            if (abs(curPos.x) > PitchConstants.HALF_LENGTH) {
                val maxZ = PitchConstants.GOAL_HALF_WIDTH - PitchConstants.BALL_RADIUS
                if (curPos.z > maxZ) {
                    curPos = curPos.copy(z = maxZ)
                    curVel = curVel.copy(z = -abs(curVel.z) * PhysicsConstants.NET_DAMPING)
                    hitNet = true
                } else if (curPos.z < -maxZ) {
                    curPos = curPos.copy(z = -maxZ)
                    curVel = curVel.copy(z = abs(curVel.z) * PhysicsConstants.NET_DAMPING)
                    hitNet = true
                }
            }
        }

        return Triple(curPos, curVel, hitNet)
    }

    private fun clampVelocity(v: Vec3): Vec3 {
        val len = v.length()
        return if (len > PhysicsConstants.MAX_BALL_SPEED) {
            v * (PhysicsConstants.MAX_BALL_SPEED / len)
        } else {
            v
        }
    }

    private fun clampSpin(s: Vec3): Vec3 {
        val len = s.length()
        return if (len > PhysicsConstants.MAX_SPIN) {
            s * (PhysicsConstants.MAX_SPIN / len)
        } else {
            s
        }
    }

    fun predictGroundArrival(timeSec: Float): Vec3 {
        val s = state
        return Vec3(
            x = (s.position.x + s.velocity.x * timeSec).coerceIn(-PitchConstants.HALF_LENGTH, PitchConstants.HALF_LENGTH),
            y = 0f,
            z = (s.position.z + s.velocity.z * timeSec).coerceIn(-PitchConstants.HALF_WIDTH, PitchConstants.HALF_WIDTH)
        )
    }
}
