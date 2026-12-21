package com.openheadtracker;

public final class FaceSample {
    private final double centerX;
    private final double centerY;
    private final double width;
    private final double yaw;
    private final double pitch;
    private final double roll;

    public FaceSample(double centerX, double centerY, double width, double yaw, double pitch, double roll) {
        this.centerX = centerX;
        this.centerY = centerY;
        this.width = width;
        this.yaw = yaw;
        this.pitch = pitch;
        this.roll = roll;
    }

    public double getCenterX() {
        return centerX;
    }

    public double getCenterY() {
        return centerY;
    }

    public double getWidth() {
        return width;
    }

    public double getYaw() {
        return yaw;
    }

    public double getPitch() {
        return pitch;
    }

    public double getRoll() {
        return roll;
    }
}
