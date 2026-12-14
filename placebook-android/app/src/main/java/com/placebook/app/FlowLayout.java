package com.placebook.app;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** 简单的自动换行容器，用于标签芯片排版。 */
public class FlowLayout extends ViewGroup {

    private int gapX = 0;
    private int gapY = 0;

    public FlowLayout(Context context) {
        super(context);
    }

    public FlowLayout(Context context, android.util.AttributeSet attrs) {
        super(context, attrs);
    }

    public FlowLayout(Context context, android.util.AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setGap(int x, int y) {
        gapX = x;
        gapY = y;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int maxWidth = widthSize - getPaddingLeft() - getPaddingRight();
        int lineWidth = 0;
        int lineHeight = 0;
        int totalHeight = 0;
        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            measureChild(child, widthMeasureSpec, heightMeasureSpec);
            int cw = child.getMeasuredWidth();
            int ch = child.getMeasuredHeight();
            if (lineWidth > 0 && lineWidth + gapX + cw > maxWidth) {
                totalHeight += lineHeight + gapY;
                lineWidth = 0;
                lineHeight = 0;
            }
            lineWidth += (lineWidth > 0 ? gapX : 0) + cw;
            if (ch > lineHeight) lineHeight = ch;
        }
        totalHeight += lineHeight + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(widthSize, totalHeight);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int maxWidth = getWidth() - getPaddingLeft() - getPaddingRight();
        int x = getPaddingLeft();
        int y = getPaddingTop();
        int lineHeight = 0;
        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            int cw = child.getMeasuredWidth();
            int ch = child.getMeasuredHeight();
            if (x > getPaddingLeft() && x + cw > getPaddingLeft() + maxWidth) {
                x = getPaddingLeft();
                y += lineHeight + gapY;
                lineHeight = 0;
            }
            child.layout(x, y, x + cw, y + ch);
            x += cw + gapX;
            if (ch > lineHeight) lineHeight = ch;
        }
    }
}
