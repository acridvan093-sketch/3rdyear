
package com.ridvan.fitx;

import android.content.Context;
import android.graphics.Canvas;

import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;


public class WeeklyActivityChartView extends View {

    private final Paint paint = new Paint(
            Paint.ANTI_ALIAS_FLAG
    );

    private final String[] dayLabels = {
            "Mon", "Tue", "Wed", "Thu",
            "Fri", "Sat", "Sun"
    };

    private int[] values = new int[7];

    private final int greenColor;
    private final int secondaryTextColor;

    public WeeklyActivityChartView(Context context) {
        this(context, null);
    }

    public WeeklyActivityChartView(
            Context context,
            AttributeSet attrs
    ) {

        super(context, attrs);

        greenColor = ContextCompat.getColor(
                context,
                R.color.fitx_green
        );

        secondaryTextColor = ContextCompat.getColor(
                context,
                R.color.fitx_text_secondary
        );
    }

    public void setData(int[] newValues) {

        values = new int[7];

        if (newValues != null) {

            System.arraycopy(
                    newValues,
                    0,
                    values,
                    0,
                    Math.min(7, newValues.length)
            );
        }

        invalidate();
    }

    private float dp(float value) {

        return value * getResources()
                .getDisplayMetrics().density;
    }

    private float sp(float value) {

        return value * getResources()
                .getDisplayMetrics().scaledDensity;
    }

    @Override
    protected void onDraw(Canvas canvas) {

        super.onDraw(canvas);

        float width = getWidth();
        float height = getHeight();

        float left = dp(12);
        float right = width - dp(12);

        float top = dp(18);
        float bottom = height - dp(35);

        float chartWidth = right - left;
        float chartHeight = bottom - top;

        if (chartWidth <= 0 || chartHeight <= 0) {
            return;
        }

        // =====================================
        // GRID LINES
        // =====================================

        paint.setColor(
                ContextCompat.getColor(
                        getContext(),
                        R.color.fitx_glass_border
                )
        );

        paint.setAlpha(60);
        paint.setStrokeWidth(dp(1));
        paint.setStyle(Paint.Style.STROKE);

        for (int i = 0; i <= 4; i++) {

            float y = top + chartHeight * i / 4f;

            canvas.drawLine(
                    left,
                    y,
                    right,
                    y,
                    paint
            );
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);

        // =====================================
        // FIND MAX VALUE
        // =====================================

        int maxValue = 0;

        for (int value : values) {

            maxValue = Math.max(
                    maxValue,
                    Math.max(0, value)
            );
        }

        float columnWidth = chartWidth / 7f;

        float barWidth = Math.min(
                dp(29),
                columnWidth * 0.58f
        );

        // =====================================
        // DRAW BARS
        // =====================================

        if (maxValue > 0) {

            for (int i = 0; i < 7; i++) {

                int value = Math.max(0, values[i]);

                if (value == 0) {
                    continue;
                }

                float barHeight =
                        (value / (float) maxValue)
                                * (chartHeight - dp(9));

                float centreX =
                        left + (i + 0.5f) * columnWidth;

                float barLeft =
                        centreX - barWidth / 2f;

                float barTop =
                        bottom - barHeight;

                paint.setColor(greenColor);

                paint.setShader(
                        new android.graphics.LinearGradient(
                                centreX,
                                barTop,
                                centreX,
                                bottom,
                                ContextCompat.getColor(
                                        getContext(),
                                        R.color.fitx_green_bright
                                ),
                                ContextCompat.getColor(
                                        getContext(),
                                        R.color.fitx_green_dark
                                ),
                                android.graphics.Shader.TileMode.CLAMP
                        )
                );

                paint.setAlpha(
                        value == maxValue ? 255 : 210
                );

                canvas.drawRoundRect(
                        barLeft,
                        barTop,
                        barLeft + barWidth,
                        bottom,
                        dp(6),
                        dp(6),
                        paint
                );
                paint.setShader(null);

            }

        } else {

            paint.setColor(secondaryTextColor);
            paint.setAlpha(220);

            paint.setTextSize(sp(13));
            paint.setTextAlign(Paint.Align.CENTER);

            canvas.drawText(
                    "No activity recorded this week",
                    width / 2f,
                    top + chartHeight / 2f,
                    paint
            );
        }

        // =====================================
        // DAY LABELS
        // =====================================

        paint.setColor(secondaryTextColor);
        paint.setAlpha(255);
        paint.setTextSize(sp(12));
        paint.setTextAlign(Paint.Align.CENTER);

        for (int i = 0; i < 7; i++) {

            float centreX =
                    left + (i + 0.5f) * columnWidth;

            canvas.drawText(
                    dayLabels[i],
                    centreX,
                    height - dp(10),
                    paint
            );
        }

        paint.setAlpha(255);
    }
}
