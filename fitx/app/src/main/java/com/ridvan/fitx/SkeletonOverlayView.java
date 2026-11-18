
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

    private int displayRotation = Surface.ROTATION_0;

    // -----------------------------------------
    // SQUAT LANDMARKS
    // -----------------------------------------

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

    // -----------------------------------------
    // PUSH-UP AND PLANK LANDMARKS
    // Same five anatomical left-side joints.
    // -----------------------------------------

    private static final int[] LEFT_POINTS = {
            11, 13, 15, 23, 25
    };

    private static final int[][] LEFT_LINKS = {
            {11, 13},
            {13, 15},
            {11, 23},
            {23, 25}
    };

    // -----------------------------------------
    // CONSTRUCTORS
    // -----------------------------------------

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

    // -----------------------------------------
    // INITIALIZATION
    // -----------------------------------------

    private void init() {

        dot.setStyle(Paint.Style.FILL);

        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(8f);
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    // -----------------------------------------
    // SET LANDMARKS
    // -----------------------------------------

    public void setLandmarks(
            List<NormalizedLandmark> newLandmarks) {

        landmarks = newLandmarks;
        postInvalidate();
    }

    // -----------------------------------------
    // COLOR CONTROL
    // -----------------------------------------

    public void setCorrectForm(boolean correct) {

        correctForm = correct;
        postInvalidate();
    }

    // -----------------------------------------
    // PUSH-UP DISPLAY MODE
    // -----------------------------------------

    public void setLeftSideOnly(boolean enabled) {

        leftSideOnly = enabled;
        postInvalidate();
    }

    // -----------------------------------------
    // PLANK DISPLAY MODE
    // -----------------------------------------

    public void setPlankMode(boolean enabled) {

        plankMode = enabled;
        postInvalidate();
    }

    // -----------------------------------------
    // EXISTING COMPATIBILITY METHOD
    // -----------------------------------------


    // -----------------------------------------
    // DISPLAY ROTATION
    // -----------------------------------------

    public void setDisplayRotation(int rotation) {

        displayRotation = rotation;
        postInvalidate();
    }

    // -----------------------------------------
    // DRAW SKELETON
    // -----------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {

        super.onDraw(canvas);

        if (landmarks == null ||
                landmarks.isEmpty()) {
            return;
        }

        int color = correctForm
                ? Color.GREEN
                : Color.RED;

        dot.setColor(color);
        line.setColor(color);

        if (plankMode) {

            // Plank uses the same five landmarks
            // as push-ups.

            drawSkeleton(
                    canvas,
                    LEFT_LINKS,
                    LEFT_POINTS
            );

        } else if (leftSideOnly) {

            // Push-up skeleton.

            drawSkeleton(
                    canvas,
                    LEFT_LINKS,
                    LEFT_POINTS
            );

        } else {

            // Squat skeleton.

            drawSkeleton(
                    canvas,
                    SQUAT_LINKS,
                    SQUAT_POINTS
            );
        }
    }

    // -----------------------------------------
    // SHARED DRAWING FUNCTION
    // -----------------------------------------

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

            NormalizedLandmark p =
                    landmarks.get(index);

            canvas.drawCircle(
                    mapX(p),
                    mapY(p),
                    12f,
                    dot
            );
        }
    }

    // -----------------------------------------
    // X COORDINATE MAPPING
    // Existing working camera mapping.
    // -----------------------------------------

    private float mapX(NormalizedLandmark p) {

        switch (displayRotation) {

            case Surface.ROTATION_90:

                return (1f - p.x()) * getWidth();

            case Surface.ROTATION_270:

                return p.x() * getWidth();

            case Surface.ROTATION_180:

                return p.y() * getWidth();

            default:

                return (1f - p.y()) * getWidth();
        }
    }

    // -----------------------------------------
    // Y COORDINATE MAPPING
    // -----------------------------------------

    private float mapY(NormalizedLandmark p) {

        switch (displayRotation) {

            case Surface.ROTATION_90:

                return p.y() * getHeight();

            case Surface.ROTATION_270:

                return (1f - p.y()) * getHeight();

            case Surface.ROTATION_180:

                return p.x() * getHeight();

            default:

                return (1f - p.x()) * getHeight();
        }
    }

    // -----------------------------------------
    // LANDMARK VALIDATION
    // -----------------------------------------

    private boolean valid(int index) {

        if (landmarks == null ||
                index < 0 ||
                index >= landmarks.size()) {
            return false;
        }

        NormalizedLandmark p =
                landmarks.get(index);

        return Float.isFinite(p.x()) &&
                Float.isFinite(p.y());
    }

    // -----------------------------------------
    // DRAW CONNECTIONS
    // -----------------------------------------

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
