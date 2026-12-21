package com.openheadtracker;

public final class PoseProcessor {
    private static final double ALPHA = 0.35;
    private static final double FACE_WIDTH_CM = 14.0;
    private static final double NOMINAL_DISTANCE_CM = 50.0;

    private boolean calibrated;
    private boolean sendTranslations;
    private boolean invertYaw;
    private boolean invertPitch;
    private boolean invertRoll;
    private double referenceCenterX;
    private double referenceCenterY;
    private double referenceWidth;
    private double referenceYaw;
    private double referencePitch;
    private double referenceRoll;
    private HeadPose current = new HeadPose(0, 0, 0, 0, 0, 0);

    public void reset() {
        calibrated = false;
        current = new HeadPose(0, 0, 0, 0, 0, 0);
    }

    public void calibrate(FaceSample sample) {
        referenceCenterX = sample.getCenterX();
        referenceCenterY = sample.getCenterY();
        referenceWidth = Math.max(sample.getWidth(), 1.0);
        referenceYaw = sample.getYaw();
        referencePitch = sample.getPitch();
        referenceRoll = sample.getRoll();
        calibrated = true;
        current = new HeadPose(0, 0, 0, 0, 0, 0);
    }

    public HeadPose update(FaceSample sample) {
        if (!calibrated) {
            calibrate(sample);
        }

        double targetYaw = normalizeAngle(sample.getYaw() - referenceYaw);
        double targetPitch = normalizeAngle(sample.getPitch() - referencePitch);
        double targetRoll = normalizeAngle(sample.getRoll() - referenceRoll);
        if (invertYaw) {
            targetYaw = -targetYaw;
        }
        if (invertPitch) {
            targetPitch = -targetPitch;
        }
        if (invertRoll) {
            targetRoll = -targetRoll;
        }

        double targetX = 0;
        double targetY = 0;
        double targetZ = 0;
        if (sendTranslations) {
            double focalPixels = referenceWidth * NOMINAL_DISTANCE_CM / FACE_WIDTH_CM;
            double distance = focalPixels * FACE_WIDTH_CM / Math.max(sample.getWidth(), 1.0);
            targetX = clamp((sample.getCenterX() - referenceCenterX) * distance / focalPixels, -100, 100);
            targetY = clamp(-(sample.getCenterY() - referenceCenterY) * distance / focalPixels, -100, 100);
            targetZ = clamp(distance - NOMINAL_DISTANCE_CM, -100, 100);
        }

        current = new HeadPose(
                smooth(current.getX(), targetX),
                smooth(current.getY(), targetY),
                smooth(current.getZ(), targetZ),
                smoothAngle(current.getYaw(), targetYaw),
                smoothAngle(current.getPitch(), targetPitch),
                smoothAngle(current.getRoll(), targetRoll));
        return current;
    }

    public void setSendTranslations(boolean sendTranslations) {
        this.sendTranslations = sendTranslations;
    }

    public void setInvertYaw(boolean invertYaw) {
        this.invertYaw = invertYaw;
    }

    public void setInvertPitch(boolean invertPitch) {
        this.invertPitch = invertPitch;
    }

    public void setInvertRoll(boolean invertRoll) {
        this.invertRoll = invertRoll;
    }

    public static double normalizeAngle(double angle) {
        double normalized = angle % 360.0;
        if (normalized > 180.0) {
            normalized -= 360.0;
        } else if (normalized < -180.0) {
            normalized += 360.0;
        }
        return normalized;
    }

    private static double smooth(double previous, double target) {
        return previous + ALPHA * (target - previous);
    }

    private static double smoothAngle(double previous, double target) {
        return normalizeAngle(previous + ALPHA * normalizeAngle(target - previous));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
