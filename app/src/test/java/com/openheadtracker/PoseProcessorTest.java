package com.openheadtracker;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PoseProcessorTest {
    @Test
    public void firstSampleIsNeutral() {
        PoseProcessor processor = new PoseProcessor();
        HeadPose pose = processor.update(new FaceSample(100, 100, 200, 10, 20, 30));

        assertEquals(0, pose.getX(), 0.0001);
        assertEquals(0, pose.getY(), 0.0001);
        assertEquals(0, pose.getZ(), 0.0001);
        assertEquals(0, pose.getYaw(), 0.0001);
        assertEquals(0, pose.getPitch(), 0.0001);
        assertEquals(0, pose.getRoll(), 0.0001);
    }

    @Test
    public void rotationIsRelativeToCalibrationAndSmoothed() {
        PoseProcessor processor = new PoseProcessor();
        processor.calibrate(new FaceSample(100, 100, 200, 10, 20, 30));

        HeadPose pose = processor.update(new FaceSample(100, 100, 200, 20, 20, 30));

        assertEquals(3.5, pose.getYaw(), 0.0001);
        assertEquals(0, pose.getPitch(), 0.0001);
        assertEquals(0, pose.getRoll(), 0.0001);
    }

    @Test
    public void inversionAppliesToYaw() {
        PoseProcessor processor = new PoseProcessor();
        processor.setInvertYaw(true);
        processor.calibrate(new FaceSample(100, 100, 200, 0, 0, 0));

        HeadPose pose = processor.update(new FaceSample(100, 100, 200, 10, 0, 0));

        assertEquals(-3.5, pose.getYaw(), 0.0001);
    }

    @Test
    public void anglesWrapAround180Degrees() {
        assertEquals(10, PoseProcessor.normalizeAngle(370), 0.0001);
        assertEquals(-10, PoseProcessor.normalizeAngle(-370), 0.0001);
        assertEquals(170, PoseProcessor.normalizeAngle(530), 0.0001);
    }

    @Test
    public void translationsAreZeroWhenDisabled() {
        PoseProcessor processor = new PoseProcessor();
        processor.calibrate(new FaceSample(100, 100, 200, 0, 0, 0));

        HeadPose pose = processor.update(new FaceSample(180, 40, 100, 0, 0, 0));

        assertEquals(0, pose.getX(), 0.0001);
        assertEquals(0, pose.getY(), 0.0001);
        assertEquals(0, pose.getZ(), 0.0001);
    }

    @Test
    public void translationsAreEstimatedFromFaceSize() {
        PoseProcessor processor = new PoseProcessor();
        processor.setSendTranslations(true);
        processor.calibrate(new FaceSample(100, 100, 200, 0, 0, 0));

        HeadPose pose = null;
        for (int i = 0; i < 30; i++) {
            pose = processor.update(new FaceSample(100, 100, 100, 0, 0, 0));
        }

        assertEquals(0, pose.getX(), 0.01);
        assertEquals(0, pose.getY(), 0.01);
        assertEquals(50, pose.getZ(), 0.01);
    }
}
