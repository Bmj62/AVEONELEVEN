package com.example.core

/**
 * Physical constants (SI units), graphics presets, AI difficulty profiles, and match rules config.
 */
object PitchConstants {
    const val HALF_LENGTH = 52.5f // 105m standard pitch
    const val HALF_WIDTH = 34.0f  // 68m standard pitch
    const val GOAL_HALF_WIDTH = 3.66f // 7.32m goal width
    const val GOAL_HEIGHT = 2.44f     // 2.44m crossbar height
    const val GOAL_DEPTH = 2.2f       // Net depth behind goal line
    const val GOAL_POST_RADIUS = 0.06f
    const val PENALTY_AREA_LENGTH = 16.5f
    const val PENALTY_AREA_HALF_WIDTH = 20.16f
    const val GOAL_AREA_LENGTH = 5.5f
    const val GOAL_AREA_HALF_WIDTH = 9.16f
    const val PENALTY_SPOT_X = 41.5f // 11m from goal line (52.5 - 11)
    const val CENTER_CIRCLE_RADIUS = 9.15f
    const val BALL_RADIUS = 0.11f // Size 5 football (~22cm diameter)
    const val PLAYER_RADIUS = 0.42f
}

object PhysicsConstants {
    const val FIXED_DT = 1f / 60f
    const val GRAVITY = 9.81f
    const val BALL_MASS = 0.43f
    const val AIR_DRAG_COEFF = 0.14f
    const val GROUND_ROLL_DECEL = 1.85f
    const val GROUND_SLIDE_FRICTION = 0.72f
    const val BOUNCE_RESTITUTION = 0.62f
    const val POST_RESTITUTION = 0.76f
    const val NET_DAMPING = 0.18f
    const val MAGNUS_COEFF = 0.032f
    const val SPIN_DECAY = 1.4f
    const val MAX_BALL_SPEED = 42.0f // ~151 km/h rocket shot cap
    const val MAX_SPIN = 35.0f

    // Kick profiles
    const val PASS_MIN_SPEED = 11.5f
    const val PASS_MAX_SPEED = 24.0f
    const val CROSS_MIN_SPEED = 16.0f
    const val CROSS_MAX_SPEED = 26.5f
    const val SHOT_MIN_SPEED = 18.0f
    const val SHOT_MAX_SPEED = 36.5f
    const val HEADER_SPEED = 19.5f
    const val GK_THROW_SPEED = 17.5f
    const val GK_PUNT_SPEED = 28.0f
}

enum class GraphicsPreset(
    val displayName: String,
    val crowdSegments: Int,
    val renderShadows: Boolean,
    val renderBallTrail: Boolean,
    val stadiumDetailLevel: Int
) {
    LOW("Low (Performance)", crowdSegments = 24, renderShadows = false, renderBallTrail = false, stadiumDetailLevel = 1),
    MEDIUM("Medium (Balanced)", crowdSegments = 56, renderShadows = true, renderBallTrail = true, stadiumDetailLevel = 2),
    HIGH("High (Enhanced)", crowdSegments = 112, renderShadows = true, renderBallTrail = true, stadiumDetailLevel = 3)
}

enum class AIDifficulty(
    val displayName: String,
    val reactionDelaySec: Float,
    val passAccuracy: Float,
    val shotAccuracy: Float,
    val defensiveAggression: Float,
    val tacticalAwareness: Float,
    val gkReactionSpeed: Float,
    val errorProbability: Float,
    val rewardMultiplier: Float
) {
    BEGINNER(
        displayName = "Beginner",
        reactionDelaySec = 0.48f,
        passAccuracy = 0.68f,
        shotAccuracy = 0.56f,
        defensiveAggression = 0.42f,
        tacticalAwareness = 0.45f,
        gkReactionSpeed = 0.58f,
        errorProbability = 0.24f,
        rewardMultiplier = 1.0f
    ),
    AMATEUR(
        displayName = "Amateur",
        reactionDelaySec = 0.32f,
        passAccuracy = 0.78f,
        shotAccuracy = 0.68f,
        defensiveAggression = 0.60f,
        tacticalAwareness = 0.65f,
        gkReactionSpeed = 0.72f,
        errorProbability = 0.14f,
        rewardMultiplier = 1.2f
    ),
    PROFESSIONAL(
        displayName = "Professional",
        reactionDelaySec = 0.18f,
        passAccuracy = 0.88f,
        shotAccuracy = 0.80f,
        defensiveAggression = 0.78f,
        tacticalAwareness = 0.84f,
        gkReactionSpeed = 0.86f,
        errorProbability = 0.07f,
        rewardMultiplier = 1.45f
    ),
    ELITE(
        displayName = "Elite",
        reactionDelaySec = 0.09f,
        passAccuracy = 0.94f,
        shotAccuracy = 0.89f,
        defensiveAggression = 0.90f,
        tacticalAwareness = 0.95f,
        gkReactionSpeed = 0.95f,
        errorProbability = 0.03f,
        rewardMultiplier = 1.75f
    )
}
