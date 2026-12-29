package com.vud.standalone;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Parcelable;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * Material Design 3 风格开关（52x32dp 轨道 + 可伸缩滑块，带状态过渡动画）。
 */
public class MdSwitch extends View {

    public interface OnCheckedChangeListener {
        void onCheckedChanged(MdSwitch view, boolean isChecked);
    }

    private static final int COLOR_TRACK_ON = 0xFF415F91;
    private static final int COLOR_TRACK_OFF = 0xFFE0E2EC;
    private static final int COLOR_OUTLINE = 0xFF74777F;
    private static final int COLOR_THUMB_ON = 0xFFFFFFFF;
    private static final int COLOR_THUMB_OFF = 0xFF74777F;

    // 轨道尺寸与内边距（dp）
    private static final float VIEW_W = 64f;
    private static final float VIEW_H = 40f;
    private static final float TRACK_W = 52f;
    private static final float TRACK_H = 32f;
    private static final float PAD_X = 6f;
    private static final float PAD_Y = 4f;
    private static final float THUMB_OFF = 16f;
    private static final float THUMB_ON = 24f;
    private static final float THUMB_MARGIN = 4f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;

    private boolean checked = false;
    private float fraction = 0f; // 0 = 关，1 = 开
    private ValueAnimator animator;
    private OnCheckedChangeListener listener;

    public MdSwitch(Context context) {
        this(context, null);
    }

    public MdSwitch(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public MdSwitch(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        density = getResources().getDisplayMetrics().density;
        setClickable(true);
        setFocusable(true);
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                toggle();
            }
        });
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener l) {
        listener = l;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean value) {
        if (checked == value) return;
        checked = value;
        animateTo(value ? 1f : 0f);
        if (listener != null) listener.onCheckedChanged(this, checked);
    }

    public void toggle() {
        if (!isEnabled()) return;
        setChecked(!checked);
    }

    private void animateTo(float target) {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (!isAttachedToWindow()) {
            fraction = target;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(fraction, target);
        animator.setDuration(180);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                fraction = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        animator.start();
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        setAlpha(enabled ? 1f : 0.4f);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = Math.round(VIEW_W * density);
        int h = Math.round(VIEW_H * density);
        setMeasuredDimension(resolveSize(w, widthMeasureSpec), resolveSize(h, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        // 以视图中心为准放置 52x32dp 轨道，保证滑块的按压态不被裁切
        float trackLeft = (w - TRACK_W * density) / 2f;
        float trackTop = (h - TRACK_H * density) / 2f;
        float trackRight = trackLeft + TRACK_W * density;
        float trackBottom = trackTop + TRACK_H * density;
        float radius = (TRACK_H * density) / 2f;
        float t = fraction;

        // 轨道
        rect.set(trackLeft, trackTop, trackRight, trackBottom);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(blend(COLOR_TRACK_OFF, COLOR_TRACK_ON, t));
        canvas.drawRoundRect(rect, radius, radius, paint);

        // 关闭时保留描边
        if (t < 1f) {
            float inset = 1f * density;
            rect.set(trackLeft + inset, trackTop + inset, trackRight - inset, trackBottom - inset);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f * density);
            paint.setColor(COLOR_OUTLINE);
            paint.setAlpha(Math.round(255 * (1f - t)));
            canvas.drawRoundRect(rect, radius - inset, radius - inset, paint);
            paint.setAlpha(255);
        }

        // 滑块位置与大小
        float thumbOff = THUMB_OFF * density;
        float thumbOn = THUMB_ON * density;
        float d = thumbOff + (thumbOn - thumbOff) * t;
        float margin = THUMB_MARGIN * density;
        float cxOff = trackLeft + margin + thumbOff / 2f;
        float cxOn = trackRight - margin - thumbOn / 2f;
        float cx = cxOff + (cxOn - cxOff) * t;
        float cy = (trackTop + trackBottom) / 2f;

        // 按压态光圈
        if (isPressed()) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(COLOR_TRACK_ON);
            paint.setAlpha(28);
            canvas.drawCircle(cx, cy, 18f * density, paint);
            paint.setAlpha(255);
        }

        // 滑块
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(blend(COLOR_THUMB_OFF, COLOR_THUMB_ON, t));
        canvas.drawCircle(cx, cy, d / 2f, paint);
    }

    private static int blend(int from, int to, float t) {
        int a = Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t);
        int r = Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.argb(a, r, g, b);
    }

    @Override
    protected Parcelable onSaveInstanceState() {
        Bundle b = new Bundle();
        b.putParcelable("super", super.onSaveInstanceState());
        b.putBoolean("checked", checked);
        return b;
    }

    @Override
    protected void onRestoreInstanceState(Parcelable state) {
        if (state instanceof Bundle) {
            Bundle b = (Bundle) state;
            super.onRestoreInstanceState(b.getParcelable("super"));
            checked = b.getBoolean("checked");
            fraction = checked ? 1f : 0f;
            invalidate();
        } else {
            super.onRestoreInstanceState(state);
        }
    }
}
