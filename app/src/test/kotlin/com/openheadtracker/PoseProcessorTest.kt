package com.openheadtracker

import org.junit.Assert.assertEquals
import org.junit.Test

class PoseProcessorTest {
    @Test
    fun firstSampleIsNeutral() {
        val processor = PoseProcessor()
        val pose = processor.update(FaceSample(100.0, 100.0, 200.0, 10.0, 20.0, 30.0))

        assertEquals(0.0, pose.x, 0.0001)
        assertEquals(0.0, pose.y, 0.0001)
        assertEquals(0.0, pose.z, 0.0001)
        assertEquals(0.0, pose.yaw, 0.0001)
        assertEquals(0.0, pose.pitch, 0.0001)
        assertEquals(0.0, pose.roll, 0.0001)
    }

    @Test
    fun rotationIsRelativeToCalibrationAndSmoothed() {
        val processor = PoseProcessor()
        processor.calibrate(FaceSample(100.0, 100.0, 200.0, 10.0, 20.0, 30.0))

        val pose = processor.update(FaceSample(100.0, 100.0, 200.0, 20.0, 20.0, 30.0))

        assertEquals(3.5, pose.yaw, 0.0001)
        assertEquals(0.0, pose.pitch, 0.0001)
        assertEquals(0.0, pose.roll, 0.0001)
    }

    @Test
    fun inversionAppliesToYaw() {
        val processor = PoseProcessor()
        processor.invertYaw = true
        processor.calibrate(FaceSample(100.0, 100.0, 200.0, 0.0, 0.0, 0.0))

        val pose = processor.update(FaceSample(100.0, 100.0, 200.0, 10.0, 0.0, 0.0))

        assertEquals(-3.5, pose.yaw, 0.0001)
    }

    @Test
    fun anglesWrapAround180Degrees() {
        assertEquals(10.0, PoseProcessor.normalizeAngle(370.0), 0.0001)
        assertEquals(-10.0, PoseProcessor.normalizeAngle(-370.0), 0.0001)
        assertEquals(170.0, PoseProcessor.normalizeAngle(530.0), 0.0001)
    }

    @Test
    fun translationsAreZeroWhenDisabled() {
        val processor = PoseProcessor()
        processor.calibrate(FaceSample(100.0, 100.0, 200.0, 0.0, 0.0, 0.0))

        val pose = processor.update(FaceSample(180.0, 40.0, 100.0, 0.0, 0.0, 0.0))

        assertEquals(0.0, pose.x, 0.0001)
        assertEquals(0.0, pose.y, 0.0001)
        assertEquals(0.0, pose.z, 0.0001)
    }

    @Test
    fun translationsAreEstimatedFromFaceSize() {
        val processor = PoseProcessor()
        processor.sendTranslations = true
        processor.calibrate(FaceSample(100.0, 100.0, 200.0, 0.0, 0.0, 0.0))

        var pose = HeadPose()
        repeat(30) {
            pose = processor.update(FaceSample(100.0, 100.0, 100.0, 0.0, 0.0, 0.0))
        }

        assertEquals(0.0, pose.x, 0.01)
        assertEquals(0.0, pose.y, 0.01)
        assertEquals(50.0, pose.z, 0.01)
    }
}
