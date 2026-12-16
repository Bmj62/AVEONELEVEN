package com.example.core

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight 3D vector in SI meters for the football pitch coordinate system:
 * X: Pitch length (-52.5f to +52.5f, Home attacks +X, Away attacks -X)
 * Y: Vertical height above turf (0f = ground)
 * Z: Pitch width (-34.0f to +34.0f)
 */
data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
) {
    operator fun plus(other: Vec3): Vec3 = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3): Vec3 = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(scalar: Float): Vec3 = Vec3(x * scalar, y * scalar, z * scalar)
    operator fun div(scalar: Float): Vec3 =
        if (scalar == 0f) ZERO else Vec3(x / scalar, y / scalar, z / scalar)

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun cross(other: Vec3): Vec3 = Vec3(
        y * other.z - z * other.y,
        z * other.x - x * other.z,
        x * other.y - y * other.x
    )

    fun lengthSquared(): Float = x * x + y * y + z * z
    fun length(): Float = sqrt(lengthSquared())

    fun horizontalLengthSquared(): Float = x * x + z * z
    fun horizontalLength(): Float = sqrt(horizontalLengthSquared())

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-5f) this / len else ZERO
    }

    fun horizontalNormalized(): Vec3 {
        val len = horizontalLength()
        return if (len > 1e-5f) Vec3(x / len, 0f, z / len) else Vec3(1f, 0f, 0f)
    }

    fun distanceTo(other: Vec3): Float = (this - other).length()
    fun horizontalDistanceTo(other: Vec3): Float = (this - other).horizontalLength()

    fun flat(): Vec3 = Vec3(x, 0f, z)

    fun yawRadians(): Float = atan2(z, x)

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val UP = Vec3(0f, 1f, 0f)

        fun lerp(a: Vec3, b: Vec3, t: Float): Vec3 {
            val clamped = t.coerceIn(0f, 1f)
            return Vec3(
                a.x + (b.x - a.x) * clamped,
                a.y + (b.y - a.y) * clamped,
                a.z + (b.z - a.z) * clamped
            )
        }

        fun fromYaw(yawRad: Float, magnitude: Float = 1f): Vec3 =
            Vec3(cos(yawRad) * magnitude, 0f, sin(yawRad) * magnitude)
    }
}
