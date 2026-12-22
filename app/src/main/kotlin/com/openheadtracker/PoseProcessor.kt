package com.openheadtracker

import kotlin.math.max

class PoseProcessor {
    var sendTranslations: Boolean = false
    var invertYaw: Boolean = false
    var invertPitch: Boolean = false
    var invertRoll: Boolean = false

    private var calibrated = false
    private var referenceCenterX = 0.0
    private var referenceCenterY = 0.0
    private var referenceWidth = 0.0
    private var referenceYaw = 0.0
    private var referencePitch = 0.0
    private var referenceRoll = 0.0
    private var current = HeadPose()

    fun reset() {
        calibrated = false
        current = HeadPose()
    }

    fun calibrate(sample: FaceSample) {
        referenceCenterX = sample.centerX
        referenceCenterY = sample.centerY
        referenceWidth = max(sample.width, 1.0)
        referenceYaw = sample.yaw
        referencePitch = sample.pitch
        referenceRoll = sample.roll
        calibrated = true
        current = HeadPose()
    }

    fun update(sample: FaceSample): HeadPose {
        if (!calibrated) {
            calibrate(sample)
        }

        var targetYaw = normalizeAngle(sample.yaw - referenceYaw)
        var targetPitch = normalizeAngle(sample.pitch - referencePitch)
        var targetRoll = normalizeAngle(sample.roll - referenceRoll)
        if (invertYaw) {
            targetYaw = -targetYaw
        }
        if (invertPitch) {
            targetPitch = -targetPitch
        }
        if (invertRoll) {
            targetRoll = -targetRoll
        }

        var targetX = 0.0
        var targetY = 0.0
        var targetZ = 0.0
        if (sendTranslations) {
            val focalPixels = referenceWidth * NOMINAL_DISTANCE_CM / FACE_WIDTH_CM
            val distance = focalPixels * FACE_WIDTH_CM / max(sample.width, 1.0)
            targetX = ((sample.centerX - referenceCenterX) * distance / focalPixels).coerceIn(-100.0, 100.0)
            targetY = (-(sample.centerY - referenceCenterY) * distance / focalPixels).coerceIn(-100.0, 100.0)
            targetZ = (distance - NOMINAL_DISTANCE_CM).coerceIn(-100.0, 100.0)
        }

        current = HeadPose(
            smooth(current.x, targetX),
            smooth(current.y, targetY),
            smooth(current.z, targetZ),
            smoothAngle(current.yaw, targetYaw),
            smoothAngle(current.pitch, targetPitch),
            smoothAngle(current.roll, targetRoll)
        )
        return current
    }

    companion object {
        private const val ALPHA = 0.35
        private const val FACE_WIDTH_CM = 14.0
        private const val NOMINAL_DISTANCE_CM = 50.0

        @JvmStatic
        fun normalizeAngle(angle: Double): Double {
            var normalized = angle % 360.0
            if (normalized > 180.0) {
                normalized -= 360.0
            } else if (normalized < -180.0) {
                normalized += 360.0
            }
            return normalized
        }

        private fun smooth(previous: Double, target: Double): Double {
            return previous + ALPHA * (target - previous)
        }

        private fun smoothAngle(previous: Double, target: Double): Double {
            return normalizeAngle(previous + ALPHA * normalizeAngle(target - previous))
        }
    }
}
