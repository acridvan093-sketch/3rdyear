
        package com.ridvan.fitx;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;

import java.util.List;

public class SkeletonOverlayView extends View {

    private Paint pointPaint;
    private Paint linePaint;

    private List<NormalizedLandmark> landmarks;

    // Form status
    private boolean correctForm = false;

    public SkeletonOverlayView(Context context) {
        super(context);
        init();
    }

    public SkeletonOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SkeletonOverlayView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {

        // Paint for joint dots
        pointPaint = new Paint();
        pointPaint.setStyle(Paint.Style.FILL);
        pointPaint.setAntiAlias(true);

        // Paint for skeleton lines
        linePaint = new Paint();
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(8f);
        linePaint.setAntiAlias(true);
    }

    public void setLandmarks(List<NormalizedLandmark> newLandmarks) {

        this.landmarks = newLandmarks;

        invalidate();
    }

    // Set whether the current exercise form is correct
    public void setCorrectForm(boolean correct) {

        correctForm = correct;

        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (landmarks == null || landmarks.isEmpty()) {
            return;
        }

        // Green if correct, red if incorrect
        if (correctForm) {
            pointPaint.setColor(android.graphics.Color.GREEN);
            linePaint.setColor(android.graphics.Color.GREEN);
        } else {
            pointPaint.setColor(android.graphics.Color.RED);
            linePaint.setColor(android.graphics.Color.RED);
        }

        // =========================
        // SKELETON LINES
        // =========================

        // Shoulders
        drawLine(canvas, 11, 12);

        // Left arm
        drawLine(canvas, 11, 13);
        drawLine(canvas, 13, 15);

        // Right arm
        drawLine(canvas, 12, 14);
        drawLine(canvas, 14, 16);

        // Torso
        drawLine(canvas, 11, 23);
        drawLine(canvas, 12, 24);
        drawLine(canvas, 23, 24);

        // Left leg
        drawLine(canvas, 23, 25);
        drawLine(canvas, 25, 27);

        // Right leg
        drawLine(canvas, 24, 26);
        drawLine(canvas, 26, 28);

        // Head → shoulders
        drawLine(canvas, 0, 11);
        drawLine(canvas, 0, 12);

        // =========================
        // JOINT DOTS
        // =========================

        int[] requiredLandmarks = {
                0, 11, 12, 13, 14, 15, 16,
                23, 24, 25, 26, 27, 28
        };

        for (int index : requiredLandmarks) {

            if (index >= landmarks.size()) {
                continue;
            }

            NormalizedLandmark landmark = landmarks.get(index);

            float x = (1 - landmark.y()) * getWidth();
            float y = (1 - landmark.x()) * getHeight();

            canvas.drawCircle(
                    x,
                    y,
                    12f,
                    pointPaint
            );
        }
    }

    private void drawLine(Canvas canvas, int startIndex, int endIndex) {

        if (startIndex >= landmarks.size()
                || endIndex >= landmarks.size()) {
            return;
        }

        NormalizedLandmark start = landmarks.get(startIndex);
        NormalizedLandmark end = landmarks.get(endIndex);

        float startX = (1 - start.y()) * getWidth();
        float startY = (1 - start.x()) * getHeight();

        float endX = (1 - end.y()) * getWidth();
        float endY = (1 - end.x()) * getHeight();

        canvas.drawLine(
                startX,
                startY,
                endX,
                endY,
                linePaint
        );
    }
}

