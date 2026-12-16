package com.example

import com.example.core.PhysicsConstants
import com.example.core.PitchConstants
import com.example.core.Vec3
import com.example.match.BallCollisionEvent
import com.example.match.BallPhysics
import com.example.ui.controls.TouchControlMath
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchPhysicsAndControlsTest {

    @Test
    fun `ball rolls and decelerates smoothly on ground`() {
        val physics = BallPhysics()
        physics.reset(Vec3(0f, PitchConstants.BALL_RADIUS, 0f))
        physics.applyKick("p1", true, Vec3(10f, 0f, 0f), isPass = true)
        val initialSpeed = physics.state.velocity.horizontalLength()

        repeat(60) { physics.step(PhysicsConstants.FIXED_DT) }

        val after1SecSpeed = physics.state.velocity.horizontalLength()
        assertTrue(physics.state.position.x > 4f)
        assertTrue(after1SecSpeed < initialSpeed)
        assertTrue(after1SecSpeed >= 0f)
    }

    @Test
    fun `ball bounces with realistic restitution damping`() {
        val physics = BallPhysics()
        physics.reset(Vec3(0f, 4.0f, 0f))
        var bounced = false
        repeat(120) {
            if (physics.step(PhysicsConstants.FIXED_DT) == BallCollisionEvent.GROUND_BOUNCE) {
                bounced = true
            }
        }
        assertTrue(
            "Ball dropped from 4m should bounce (y=${physics.state.position.y}, vy=${physics.state.velocity.y})",
            bounced
        )
        assertTrue(physics.state.position.y < 3.5f)
    }

    @Test
    fun `shot velocity stays clamped within physical limit`() {
        val physics = BallPhysics()
        physics.reset(Vec3(10f, PitchConstants.BALL_RADIUS, 0f))
        physics.applyKick("p1", true, Vec3(500f, 100f, 0f))
        assertTrue(physics.state.velocity.length() <= PhysicsConstants.MAX_BALL_SPEED + 0.01f)
    }

    @Test
    fun `curved shot with spin deflects laterally via Magnus effect`() {
        val physics = BallPhysics()
        physics.reset(Vec3(0f, 0.5f, 0f))
        physics.kickShot("p1", true, Vec3(1f, 0f, 0f), powerRatio = 0.85f, curveAmount = 1.0f)

        repeat(45) { physics.step(PhysicsConstants.FIXED_DT) }

        assertTrue("Magnus spin should curve ball laterally", abs(physics.state.position.z) > 0.35f)
    }

    @Test
    fun `ball rebounds off goalpost instead of passing through`() {
        val physics = BallPhysics()
        val postZ = PitchConstants.GOAL_HALF_WIDTH
        physics.reset(Vec3(PitchConstants.HALF_LENGTH - 1.5f, 1.0f, postZ))
        physics.applyKick("p1", true, Vec3(22f, 0f, 0f))

        var hitPost = false
        repeat(20) {
            if (physics.step(PhysicsConstants.FIXED_DT) == BallCollisionEvent.POST_HIT) {
                hitPost = true
            }
        }
        assertTrue("Ball aimed directly at goalpost should collide", hitPost)
        assertTrue("Ball should rebound backward or sideways, not tunnel deep through post", physics.state.velocity.x < 18f)
    }

    @Test
    fun `virtual joystick returns to neutral on zero displacement and clamps magnitude`() {
        val neutral = TouchControlMath.computeJoystickVector(100f, 100f, 102f, 101f, 110f, 1.0f)
        assertEquals(0f, neutral.x, 0.001f)
        assertEquals(0f, neutral.y, 0.001f)

        val maxed = TouchControlMath.computeJoystickVector(100f, 100f, 400f, 100f, 110f, 1.0f)
        assertEquals(1.0f, maxed.x, 0.001f)
        assertEquals(0.0f, maxed.y, 0.001f)

        val chargeMin = TouchControlMath.computeChargePower(0L)
        val chargeMax = TouchControlMath.computeChargePower(2000L)
        assertTrue(chargeMin in 0.2f..0.4f)
        assertEquals(1.0f, chargeMax, 0.001f)
    }
}
