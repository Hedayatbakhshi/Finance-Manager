package com.financemanager.app.ui.tutorial;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;

import com.google.android.material.color.MaterialColors;

/**
 * Darkens the screen, cuts a spotlight around the view being explained and
 * draws an arrow from the speech bubble to that view.
 */
public class TutorialSpotlightView extends View {

    private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path scrimPath = new Path();

    private final RectF hole = new RectF();
    private final PointF arrowFrom = new PointF();
    private final PointF arrowTo = new PointF();
    private boolean configured;
    private boolean hasTarget;
    private boolean compact;

    public TutorialSpotlightView(Context context) {
        this(context, null);
    }

    public TutorialSpotlightView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);

        scrimPaint.setColor(Color.argb(185, 0, 0, 0));
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(dp(2));
        ringPaint.setColor(Color.WHITE);
        arrowPaint.setStyle(Paint.Style.STROKE);
        arrowPaint.setStrokeWidth(dp(3.5f));
        arrowPaint.setStrokeCap(Paint.Cap.ROUND);
        arrowPaint.setColor(MaterialColors.getColor(this,
                androidx.appcompat.R.attr.colorPrimary, Color.WHITE));
        headPaint.setStyle(Paint.Style.FILL);
        headPaint.setColor(arrowPaint.getColor());
    }

    /** Coordinates are relative to this view. */
    public void configure(RectF target, PointF from, PointF to) {
        configure(target, from, to, false);
    }

    /**
     * Compact mode keeps the ring inside the target bounds with a tighter
     * radius — used for small controls such as bottom navigation items.
     */
    public void configure(RectF target, PointF from, PointF to, boolean compactTarget) {
        hole.set(target);
        arrowFrom.set(from);
        arrowTo.set(to);
        compact = compactTarget;
        hasTarget = target.width() > 0 && target.height() > 0;
        configured = true;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!configured) {
            return;
        }

        float radius = compact ? dp(12) : dp(20);
        ringPaint.setStrokeWidth(compact ? dp(1.5f) : dp(2));
        scrimPath.reset();
        scrimPath.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW);
        if (hasTarget) {
            Path cutout = new Path();
            cutout.addRoundRect(hole, radius, radius, Path.Direction.CW);
            scrimPath.op(cutout, Path.Op.DIFFERENCE);
        }
        canvas.drawPath(scrimPath, scrimPaint);
        if (!hasTarget) {
            return;
        }

        // Compact rings are inset so they can never spill outside the dock.
        RectF ring = compact
                ? new RectF(hole.left + dp(1), hole.top + dp(1),
                        hole.right - dp(1), hole.bottom - dp(1))
                : new RectF(hole.left - dp(3), hole.top - dp(3),
                        hole.right + dp(3), hole.bottom + dp(3));
        canvas.drawRoundRect(ring, compact ? radius : radius + dp(3),
                compact ? radius : radius + dp(3), ringPaint);

        float dx = arrowTo.x - arrowFrom.x;
        float dy = arrowTo.y - arrowFrom.y;
        float length = (float) Math.hypot(dx, dy);
        if (length < 1f) {
            return;
        }
        float ux = dx / length;
        float uy = dy / length;
        float headLength = dp(12);
        float headHalf = dp(7);
        float baseX = arrowTo.x - ux * headLength;
        float baseY = arrowTo.y - uy * headLength;

        canvas.drawLine(arrowFrom.x, arrowFrom.y, baseX, baseY, arrowPaint);
        Path head = new Path();
        head.moveTo(arrowTo.x, arrowTo.y);
        head.lineTo(baseX - uy * headHalf, baseY + ux * headHalf);
        head.lineTo(baseX + uy * headHalf, baseY - ux * headHalf);
        head.close();
        canvas.drawPath(head, headPaint);
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }
}
