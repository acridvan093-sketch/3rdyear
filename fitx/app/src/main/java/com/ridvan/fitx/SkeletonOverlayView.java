package com.ridvan.fitx;



import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;

import java.util.List;

public class SkeletonOverlayView extends View {

    private Paint landmarkPaint;

    private List<NormalizedLandmark> landmarks;
    public SkeletonOverlayView(Context context) {
        super(context);
        setupPaint();
    }

    public SkeletonOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setupPaint();
    }

    private void setupPaint() {

        landmarkPaint = new Paint();

        landmarkPaint.setStyle(Paint.Style.STROKE);
        landmarkPaint.setStrokeWidth(6f);

        landmarkPaint.setAntiAlias(true);
    }

    public void setLandmarks(List<NormalizedLandmark> landmarks) {

        this.landmarks = landmarks;

        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {

        super.onDraw(canvas);

        if (landmarks == null) {
            return;
        }

        for (NormalizedLandmark landmark : landmarks) {

            float x = (1.0f - landmark.y()) * getWidth();
            float y =(1.0f- landmark.x() )* getHeight();

            canvas.drawCircle(x, y, 10f, landmarkPaint);
        }
    }
}