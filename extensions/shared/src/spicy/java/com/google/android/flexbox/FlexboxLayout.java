package com.google.android.flexbox;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Android FlexboxLayout subset implementing ROW wrapping, wrapBefore,
 * JustifyContent (FLEX_START, FLEX_END, CENTER), and AlignItems (STRETCH, BASELINE,
 * FLEX_START, FLEX_END, CENTER) with zero external AAR dependency.
 */
public class FlexboxLayout extends ViewGroup {
    private int flexDirection = FlexDirection.ROW;
    private int flexWrap = FlexWrap.NOWRAP;
    private int justifyContent = JustifyContent.FLEX_START;
    private int alignItems = AlignItems.STRETCH;
    private final List<Line> lines = new ArrayList<>();

    public FlexboxLayout(Context context) {
        super(context);
    }

    public FlexboxLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public FlexboxLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public int getFlexDirection() {
        return flexDirection;
    }

    public void setFlexDirection(int flexDirection) {
        if (this.flexDirection != flexDirection) {
            this.flexDirection = flexDirection;
            requestLayout();
        }
    }

    public int getFlexWrap() {
        return flexWrap;
    }

    public void setFlexWrap(int flexWrap) {
        if (this.flexWrap != flexWrap) {
            this.flexWrap = flexWrap;
            requestLayout();
        }
    }

    public int getJustifyContent() {
        return justifyContent;
    }

    public void setJustifyContent(int justifyContent) {
        if (this.justifyContent != justifyContent) {
            this.justifyContent = justifyContent;
            requestLayout();
        }
    }

    public int getAlignItems() {
        return alignItems;
    }

    public void setAlignItems(int alignItems) {
        if (this.alignItems != alignItems) {
            this.alignItems = alignItems;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        lines.clear();
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int maxWidth = widthMode == MeasureSpec.UNSPECIFIED
                ? Integer.MAX_VALUE : MeasureSpec.getSize(widthMeasureSpec);
        int padH = getPaddingLeft() + getPaddingRight();
        int padV = getPaddingTop() + getPaddingBottom();
        int availableWidth = maxWidth == Integer.MAX_VALUE
                ? Integer.MAX_VALUE : Math.max(0, maxWidth - padH);

        int childCount = getChildCount();
        Line current = new Line();
        int maxLineWidth = 0;

        for (int i = 0; i < childCount; i++) {
            View child = getChildAt(i);
            if (child == null || child.getVisibility() == GONE) continue;
            LayoutParams lp = ensureLayoutParams(child.getLayoutParams());
            child.setLayoutParams(lp);
            int childWidthSpec = getChildMeasureSpec(widthMeasureSpec,
                    padH + lp.leftMargin + lp.rightMargin, lp.width);
            int childHeightSpec = getChildMeasureSpec(heightMeasureSpec,
                    padV + lp.topMargin + lp.bottomMargin, lp.height);
            child.measure(childWidthSpec, childHeightSpec);

            int outerW = child.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
            int outerH = child.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
            int baseline = child.getBaseline();

            boolean forceWrap = flexWrap != FlexWrap.NOWRAP && lp.isWrapBefore() && !current.views.isEmpty();
            boolean overflowWrap = flexWrap != FlexWrap.NOWRAP
                    && availableWidth != Integer.MAX_VALUE
                    && !current.views.isEmpty()
                    && current.width + outerW > availableWidth;
            if (forceWrap || overflowWrap) {
                lines.add(current);
                maxLineWidth = Math.max(maxLineWidth, current.width);
                current = new Line();
            }
            current.views.add(child);
            current.width += outerW;
            if (alignItems == AlignItems.BASELINE && baseline >= 0) {
                int ascent = lp.topMargin + baseline;
                int descent = Math.max(0, child.getMeasuredHeight() - baseline) + lp.bottomMargin;
                current.maxAscent = Math.max(current.maxAscent, ascent);
                current.maxDescent = Math.max(current.maxDescent, descent);
                current.height = Math.max(current.height, current.maxAscent + current.maxDescent);
            } else {
                current.height = Math.max(current.height, outerH);
            }
        }
        if (!current.views.isEmpty()) {
            lines.add(current);
            maxLineWidth = Math.max(maxLineWidth, current.width);
        }

        // Re-measure STRETCH children to fill line cross size when height is WRAP_CONTENT.
        int totalHeight = padV;
        for (Line line : lines) {
            if (alignItems == AlignItems.STRETCH) {
                for (View child : line.views) {
                    LayoutParams lp = ensureLayoutParams(child.getLayoutParams());
                    if (lp.height == LayoutParams.MATCH_PARENT || lp.height == LayoutParams.WRAP_CONTENT) {
                        int targetH = Math.max(0, line.height - lp.topMargin - lp.bottomMargin);
                        if (child.getMeasuredHeight() != targetH && lp.height == LayoutParams.MATCH_PARENT) {
                            child.measure(
                                    MeasureSpec.makeMeasureSpec(child.getMeasuredWidth(), MeasureSpec.EXACTLY),
                                    MeasureSpec.makeMeasureSpec(targetH, MeasureSpec.EXACTLY));
                        }
                    }
                }
            } else if (alignItems == AlignItems.BASELINE && line.maxAscent > 0) {
                line.height = Math.max(line.height, line.maxAscent + line.maxDescent);
            }
            totalHeight += line.height;
        }

        int desiredWidth = Math.max(getSuggestedMinimumWidth(), maxLineWidth + padH);
        int desiredHeight = Math.max(getSuggestedMinimumHeight(), totalHeight);
        setMeasuredDimension(
                resolveSizeAndState(desiredWidth, widthMeasureSpec, 0),
                resolveSizeAndState(desiredHeight, heightMeasureSpec, 0));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int contentWidth = Math.max(0, (r - l) - getPaddingLeft() - getPaddingRight());
        int y = getPaddingTop();
        for (Line line : lines) {
            int remaining = Math.max(0, contentWidth - line.width);
            int x = getPaddingLeft();
            if (justifyContent == JustifyContent.FLEX_END) {
                x += remaining;
            } else if (justifyContent == JustifyContent.CENTER) {
                x += remaining / 2;
            }
            for (View child : line.views) {
                LayoutParams lp = ensureLayoutParams(child.getLayoutParams());
                int cw = child.getMeasuredWidth();
                int ch = child.getMeasuredHeight();
                int childLeft = x + lp.leftMargin;
                int childTop = y + lp.topMargin;
                int baseline = child.getBaseline();
                if (alignItems == AlignItems.BASELINE && line.maxAscent > 0 && baseline >= 0) {
                    childTop = y + (line.maxAscent - baseline);
                } else if (alignItems == AlignItems.CENTER) {
                    childTop = y + (line.height - ch - lp.topMargin - lp.bottomMargin) / 2 + lp.topMargin;
                } else if (alignItems == AlignItems.FLEX_END) {
                    childTop = y + line.height - ch - lp.bottomMargin;
                }
                child.layout(childLeft, childTop, childLeft + cw, childTop + ch);
                x += cw + lp.leftMargin + lp.rightMargin;
            }
            y += line.height;
        }
    }

    @Override
    protected boolean checkLayoutParams(ViewGroup.LayoutParams p) {
        return p instanceof LayoutParams;
    }

    @Override
    public LayoutParams generateLayoutParams(AttributeSet attrs) {
        return new LayoutParams(getContext(), attrs);
    }

    @Override
    protected LayoutParams generateLayoutParams(ViewGroup.LayoutParams p) {
        return ensureLayoutParams(p);
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }

    private static LayoutParams ensureLayoutParams(ViewGroup.LayoutParams p) {
        if (p instanceof LayoutParams) return (LayoutParams) p;
        if (p instanceof MarginLayoutParams) return new LayoutParams((MarginLayoutParams) p);
        if (p != null) return new LayoutParams(p);
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }

    private static final class Line {
        final List<View> views = new ArrayList<>();
        int width;
        int height;
        int maxAscent;
        int maxDescent;
    }

    public static class LayoutParams extends MarginLayoutParams {
        private boolean wrapBefore;
        private float flexGrow;
        private float flexShrink = 1f;
        private int alignSelf = -1;

        public LayoutParams(Context c, AttributeSet attrs) {
            super(c, attrs);
        }

        public LayoutParams(int width, int height) {
            super(width, height);
        }

        public LayoutParams(ViewGroup.LayoutParams source) {
            super(source);
        }

        public LayoutParams(MarginLayoutParams source) {
            super(source);
        }

        public LayoutParams(LayoutParams source) {
            super((MarginLayoutParams) source);
            this.wrapBefore = source.wrapBefore;
            this.flexGrow = source.flexGrow;
            this.flexShrink = source.flexShrink;
            this.alignSelf = source.alignSelf;
        }

        public boolean isWrapBefore() {
            return wrapBefore;
        }

        public void setWrapBefore(boolean wrapBefore) {
            this.wrapBefore = wrapBefore;
        }

        public float getFlexGrow() {
            return flexGrow;
        }

        public void setFlexGrow(float flexGrow) {
            this.flexGrow = flexGrow;
        }

        public float getFlexShrink() {
            return flexShrink;
        }

        public void setFlexShrink(float flexShrink) {
            this.flexShrink = flexShrink;
        }

        public int getAlignSelf() {
            return alignSelf;
        }

        public void setAlignSelf(int alignSelf) {
            this.alignSelf = alignSelf;
        }
    }
}
