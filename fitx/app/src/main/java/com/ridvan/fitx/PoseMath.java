package com.ridvan.fitx;

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;

public final class PoseMath {

    private PoseMath() {
        // Utility class
    }

    public static double calculateAngle(
            NormalizedLandmark point1,
            NormalizedLandmark point2,
            NormalizedLandmark point3) {

        double angle = Math.toDegrees(
                Math.atan2(
                        point3.y() - point2.y(),
                        point3.x() - point2.x()
                )
                        -
                        Math.atan2(
                                point1.y() - point2.y(),
                                point1.x() - point2.x()
                        )
        );

        angle = Math.abs(angle);

        if (angle > 180) {
            angle = 360 - angle;
        }

        return angle;
    }
}
