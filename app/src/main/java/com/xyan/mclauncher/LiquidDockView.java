package com.xyan.mclauncher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

import java.util.ArrayList;
import java.util.List;

public class LiquidDockView extends View {

    public interface OnTabSelectedListener {
        void onTabSelected(int index);
    }

    private final List<Drawable> icons = new ArrayList<>();
    private final Paint dockBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dockBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint indicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dockRect = new RectF();

    private int selectedIndex = 0;
    private float indicatorX = 0f;
    private float indicatorScale = 1.0f;
    private boolean isDragging = false;
    private float touchOffsetX = 0f;

    private float dockHeight;
    private float dockPadding;
    private float baseCircleRadius;
    private float iconSize;

    private ValueAnimator posAnimator;
    private ValueAnimator scaleAnimator;
    private OnTabSelectedListener listener;

    public LiquidDockView(Context context) {
        this(context, null);
    }

    public LiquidDockView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public LiquidDockView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        dockHeight = 60 * density;
        dockPadding = 8 * density;
        baseCircleRadius = (dockHeight - dockPadding * 2) / 2f;
        iconSize = 22 * density;

        dockBgPaint.setColor(Color.BLACK);
        dockBgPaint.setStyle(Paint.Style.FILL);

        dockBorderPaint.setColor(Color.WHITE);
        dockBorderPaint.setStyle(Paint.Style.STROKE);
        dockBorderPaint.setStrokeWidth(1.5f * density);

        indicatorPaint.setColor(Color.WHITE);
        indicatorPaint.setStyle(Paint.Style.FILL);

        // 4 个默认槽位图标：启动主页 / 版本管理 / 模组配置 / 全局设置
        icons.add(context.getDrawable(android.R.drawable.ic_media_play));
        icons.add(context.getDrawable(android.R.drawable.ic_menu_sort_by_size));
        icons.add(context.getDrawable(android.R.drawable.ic_menu_manage));
        icons.add(context.getDrawable(android.R.drawable.ic_menu_preferences));
    }

    public void setIcons(List<Drawable> newIcons) {
        icons.clear();
        icons.addAll(newIcons);
        selectedIndex = 0;
        if (getWidth() > 0) {
            indicatorX = getSlotCenterX(0);
        }
        invalidate();
    }

    public void setOnTabSelectedListener(OnTabSelectedListener listener) {
        this.listener = listener;
    }

    private float getSlotWidth() {
        if (icons.isEmpty()) return 0;
        float contentWidth = dockRect.width() - dockPadding * 2;
        return contentWidth / icons.size();
    }

    private float getSlotCenterX(int index) {
        return dockRect.left + dockPadding + getSlotWidth() * (index + 0.5f);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float density = getResources().getDisplayMetrics().density;
        // 横屏下限制 Dock 最大宽度，居中显示更紧凑
        float maxDockWidth = 340 * density;
        float actualWidth = Math.min(w - 48 * density, maxDockWidth);
        float left = (w - actualWidth) / 2f;
        float bottomMargin = 16 * density;
        float top = h - dockHeight - bottomMargin;

        dockRect.set(left, top, left + actualWidth, top + dockHeight);
        if (!icons.isEmpty()) {
            indicatorX = getSlotCenterX(selectedIndex);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (icons.isEmpty()) return;

        float cornerRadius = dockHeight / 2f;
        canvas.drawRoundRect(dockRect, cornerRadius, cornerRadius, dockBgPaint);
        canvas.drawRoundRect(dockRect, cornerRadius, cornerRadius, dockBorderPaint);

        float centerY = dockRect.centerY();
        float currentRadius = baseCircleRadius * indicatorScale;

        // 圆形白底滑块（盖住图标）
        canvas.drawCircle(indicatorX, centerY, currentRadius, indicatorPaint);

        int halfIcon = (int) (iconSize / 2f);
        for (int i = 0; i < icons.size(); i++) {
            Drawable icon = icons.get(i);
            if (icon == null) continue;

            float slotX = getSlotCenterX(i);
            float dist = Math.abs(slotX - indicatorX);
            boolean isCovered = dist < currentRadius * 0.75f;

            float iconScale = isCovered ? (1.0f + (indicatorScale - 1.0f) * 0.4f) : 1.0f;
            int scaledHalf = (int) (halfIcon * iconScale);

            icon.setColorFilter(new PorterDuffColorFilter(
                    isCovered ? Color.BLACK : Color.WHITE,
                    PorterDuff.Mode.SRC_IN
            ));
            icon.setBounds(
                    (int) (slotX - scaledHalf),
                    (int) (centerY - scaledHalf),
                    (int) (slotX + scaledHalf),
                    (int) (centerY + scaledHalf)
            );
            icon.draw(canvas);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (icons.isEmpty()) return false;
        float x = event.getX();
        float y = event.getY();

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                // 适当放宽上下触摸热区，方便边缘按住放大
                RectF touchZone = new RectF(dockRect.left, dockRect.top - 20, dockRect.right, dockRect.bottom + 20);
                if (touchZone.contains(x, y)) {
                    if (posAnimator != null) posAnimator.cancel();
                    isDragging = true;

                    float distToCircle = Math.abs(x - indicatorX);
                    if (distToCircle <= baseCircleRadius * 1.25f) {
                        touchOffsetX = x - indicatorX;
                    } else {
                        touchOffsetX = 0f;
                        animateIndicatorTo(clampX(x), 120);
                    }
                    animateScaleTo(1.32f);
                    return true;
                }
                break;

            case MotionEvent.ACTION_MOVE:
                if (isDragging) {
                    if (posAnimator != null && posAnimator.isRunning()) {
                        posAnimator.cancel();
                    }
                    indicatorX = clampX(x - touchOffsetX);
                    invalidate();
                    return true;
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (isDragging) {
                    isDragging = false;
                    int nearest = findNearestIndex(indicatorX);
                    selectedIndex = nearest;
                    animateIndicatorTo(getSlotCenterX(nearest), 260);
                    animateScaleTo(1.0f);
                    if (listener != null) {
                        listener.onTabSelected(selectedIndex);
                    }
                    return true;
                }
                break;
        }
        return super.onTouchEvent(event);
    }

    private float clampX(float rawX) {
        float minX = dockRect.left + dockPadding + baseCircleRadius;
        float maxX = dockRect.right - dockPadding - baseCircleRadius;
        return Math.max(minX, Math.min(maxX, rawX));
    }

    private int findNearestIndex(float currentX) {
        int bestIndex = 0;
        float minDist = Float.MAX_VALUE;
        for (int i = 0; i < icons.size(); i++) {
            float d = Math.abs(getSlotCenterX(i) - currentX);
            if (d < minDist) {
                minDist = d;
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    private void animateIndicatorTo(float targetX, long duration) {
        if (posAnimator != null) posAnimator.cancel();
        posAnimator = ValueAnimator.ofFloat(indicatorX, targetX);
        posAnimator.setDuration(duration);
        posAnimator.setInterpolator(new OvershootInterpolator(1.1f));
        posAnimator.addUpdateListener(animation -> {
            indicatorX = (float) animation.getAnimatedValue();
            invalidate();
        });
        posAnimator.start();
    }

    private void animateScaleTo(float targetScale) {
        if (scaleAnimator != null) scaleAnimator.cancel();
        scaleAnimator = ValueAnimator.ofFloat(indicatorScale, targetScale);
        scaleAnimator.setDuration(200);
        scaleAnimator.setInterpolator(new OvershootInterpolator(1.4f));
        scaleAnimator.addUpdateListener(animation -> {
            indicatorScale = (float) animation.getAnimatedValue();
            invalidate();
        });
        scaleAnimator.start();
    }
}
