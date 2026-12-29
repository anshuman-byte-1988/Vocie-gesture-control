package com.example.voicegesture;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

public class CursorOverlayView extends View {

    public enum Mode { IDLE, MOVING, LEFT_CLICK, RIGHT_DRAG }

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrowPath = new Path();
    private Mode mode = Mode.IDLE;

    public CursorOverlayView(Context context) {
        super(context);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setColor(Color.WHITE);
        strokePaint.setStrokeWidth(3.5f);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(4f);
    }

    public void setMode(Mode newMode) {
        if (this.mode != newMode) {
            this.mode = newMode;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float tipX = 6f;
        float tipY = 6f;

        int color;
        switch (mode) {
            case MOVING:
                color = 0xFF10B981;
                break;
            case LEFT_CLICK:
                color = 0xFF0EA5E9;
                break;
            case RIGHT_DRAG:
                color = 0xFFF59E0B;
                break;
            default:
                color = 0xFF4F46E5;
                break;
        }

        if (mode == Mode.LEFT_CLICK || mode == Mode.RIGHT_DRAG) {
            ringPaint.setColor(color);
            canvas.drawCircle(tipX + 6f, tipY + 6f, Math.min(w, h) * 0.28f, ringPaint);
        }

        arrowPath.reset();
        arrowPath.moveTo(tipX, tipY);
        arrowPath.lineTo(tipX, tipY + h * 0.62f);
        arrowPath.lineTo(tipX + w * 0.22f, tipY + h * 0.46f);
        arrowPath.lineTo(tipX + w * 0.36f, tipY + h * 0.72f);
        arrowPath.lineTo(tipX + w * 0.48f, tipY + h * 0.66f);
        arrowPath.lineTo(tipX + w * 0.34f, tipY + h * 0.40f);
        arrowPath.lineTo(tipX + w * 0.56f, tipY + h * 0.38f);
        arrowPath.close();

        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(color);
        canvas.drawPath(arrowPath, fillPaint);
        canvas.drawPath(arrowPath, strokePaint);
    }
}
