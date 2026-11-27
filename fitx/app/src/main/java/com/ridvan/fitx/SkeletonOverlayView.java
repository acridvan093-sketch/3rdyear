package com.ridvan.fitx;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.Surface;
import android.view.View;

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;

import java.util.List;

public class SkeletonOverlayView extends View {

    private final Paint dot =
            new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint line =
            new Paint(Paint.ANTI_ALIAS_FLAG);

    private List<NormalizedLandmark> landmarks;

    private boolean correctForm = false;

    private boolean leftSideOnly = false;

    private boolean plankMode = false;

    private int displayRotation =
            Surface.ROTATION_0;

    // =====================================
    // SQUAT LANDMARKS
    // =====================================

    private static final int[] SQUAT_POINTS = {

            11, 12,
            23, 24,
            25, 26,
            27, 28
    };

    private static final int[][] SQUAT_LINKS = {

            {11, 12},
            {11, 23},
            {12, 24},
            {23, 24},
            {23, 25},
            {25, 27},
            {24, 26},
            {26, 28}
    };

    // =====================================
    // PUSH-UP AND PLANK LANDMARKS
    // =====================================

    private static final int[] LEFT_POINTS = {

            11, 13, 15, 23, 25, 27
    };

    private static final int[][] LEFT_LINKS = {

            {11, 13},
            {13, 15},
            {11, 23},
            {23, 25},
            {25, 27}
    };

    // =====================================
    // CONSTRUCTORS
    // =====================================

    public SkeletonOverlayView(Context context) {

        super(context);

        init();
    }

    public SkeletonOverlayView(
            Context context,
            AttributeSet attrs) {

        super(context, attrs);

        init();
    }

    public SkeletonOverlayView(
            Context context,
            AttributeSet attrs,
            int defStyleAttr) {

        super(context, attrs, defStyleAttr);

        init();
    }

    private void init() {

        dot.setStyle(Paint.Style.FILL);

        line.setStyle(Paint.Style.STROKE);

        line.setStrokeWidth(8f);

        line.setStrokeCap(Paint.Cap.ROUND);
    }

    // =====================================
    // SET LANDMARKS
    // =====================================

    public void setLandmarks(
            List<NormalizedLandmark> newLandmarks) {

        landmarks = newLandmarks;

        postInvalidate();
    }

    // =====================================
    // COLOR
    // =====================================

    public void setCorrectForm(boolean correct) {

        correctForm = correct;

        postInvalidate();
    }

    // =====================================
    // EXERCISE DISPLAY MODES
    // =====================================

    public void setLeftSideOnly(boolean enabled) {

        leftSideOnly = enabled;

        postInvalidate();
    }

    public void setPlankMode(boolean enabled) {

        plankMode = enabled;

        postInvalidate();
    }

    // =====================================
    // ROTATION
    // =====================================

    public void setDisplayRotation(int rotation) {

        displayRotation = rotation;

        postInvalidate();
    }

    // =====================================
    // DRAW SKELETON
    // =====================================

    @Override
    protected void onDraw(Canvas canvas) {

        super.onDraw(canvas);

        if (landmarks == null ||

                landmarks.isEmpty()) {

            return;
        }

        int color =
                correctForm

                        ? Color.GREEN

                        : Color.RED;

        dot.setColor(color);

        line.setColor(color);

        if (plankMode || leftSideOnly) {

            drawSkeleton(

                    canvas,

                    LEFT_LINKS,

                    LEFT_POINTS
            );

        } else {

            drawSkeleton(

                    canvas,

                    SQUAT_LINKS,

                    SQUAT_POINTS
            );
        }
    }

    // =====================================
    // SHARED DRAWING FUNCTION
    // =====================================

    private void drawSkeleton(
            Canvas canvas,
            int[][] links,
            int[] points) {

        for (int[] link : links) {

            drawSegment(

                    canvas,

                    link[0],

                    link[1]
            );
        }

        for (int index : points) {

            if (!valid(index)) {

                continue;
            }

            NormalizedLandmark point =
                    landmarks.get(index);

            canvas.drawCircle(

                    mapX(point),

                    mapY(point),

                    12f,

                    dot
            );
        }
    }

    // =====================================
    // EXISTING X COORDINATE MAPPING
    // =====================================

    private float mapX(NormalizedLandmark point) {

        switch (displayRotation) {

            case Surface.ROTATION_90:

                return (1f - point.x()) * getWidth();

            case Surface.ROTATION_270:

                return point.x() * getWidth();

            case Surface.ROTATION_180:

                return point.y() * getWidth();

            default:

                return (1f - point.y()) * getWidth();
        }
    }

    // =====================================
    // EXISTING Y COORDINATE MAPPING
    // =====================================

    private float mapY(NormalizedLandmark point) {

        switch (displayRotation) {

            case Surface.ROTATION_90:

                return point.y() * getHeight();

            case Surface.ROTATION_270:

                return (1f - point.y()) * getHeight();

            case Surface.ROTATION_180:

                return point.x() * getHeight();

            default:

                return (1f - point.x()) * getHeight();
        }
    }

    // =====================================
    // VALIDATE LANDMARK
    // =====================================

    private boolean valid(int index) {

        if (landmarks == null ||

                index < 0 ||

                index >= landmarks.size()) {

            return false;
        }

        NormalizedLandmark point =
                landmarks.get(index);

        return Float.isFinite(point.x()) &&

                Float.isFinite(point.y());
    }

    // =====================================
    // DRAW CONNECTION
    // =====================================

    private void drawSegment(
            Canvas canvas,
            int startIndex,
            int endIndex) {

        if (!valid(startIndex) ||

                !valid(endIndex)) {

            return;
        }

        NormalizedLandmark start =
                landmarks.get(startIndex);

        NormalizedLandmark end =
                landmarks.get(endIndex);

        canvas.drawLine(

                mapX(start),

                mapY(start),

                mapX(end),

                mapY(end),

                line
        );
    }
}