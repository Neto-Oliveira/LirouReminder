package com.liroureminder.ui;

import android.content.Context;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.OverScroller;

import java.util.ArrayList;
import java.util.List;

/**
 * Pager horizontal estilo Stories em Android SDK puro (sem dependências externas).
 * Suporta arraste 1:1 acompanhando o dedo, snap suave sem wrap-around circular e
 * desambiguação inteligente com HorizontalScrollView internos.
 */
public final class HorizontalSwipePager extends ViewGroup {
    public interface OnPageChangeListener {
        void onDragStarted();
        void onPageScrolled(int position, float positionOffset);
        void onPageSelected(int position);
        void onPageSettled(int position);
    }

    private static final int INVALID_POINTER = -1;
    private static final float OVERSCROLL_RESISTANCE = 0.24f;
    private static final float MAX_OVERSCROLL_FRACTION = 0.14f;
    private static final int MIN_SETTLE_DURATION_MS = 200;
    private static final int MAX_SETTLE_DURATION_MS = 360;

    private final List<Integer> activeChildIndices = new ArrayList<>();
    private final OverScroller scroller;
    private final int touchSlop;
    private final int minimumFlingVelocity;
    private final int maximumFlingVelocity;

    private VelocityTracker velocityTracker;
    private OnPageChangeListener listener;

    private int currentItem = 0;
    private int activePointerId = INVALID_POINTER;
    private float downX;
    private float downY;
    private float lastX;
    private boolean isBeingDragged;
    private boolean isUnableToDrag;
    private boolean isSettling;
    private boolean activeIndicesConfigured;

    public HorizontalSwipePager(Context context) {
        this(context, null);
    }

    public HorizontalSwipePager(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public HorizontalSwipePager(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        scroller = new OverScroller(context, new DecelerateInterpolator(1.6f));
        ViewConfiguration config = ViewConfiguration.get(context);
        touchSlop = config.getScaledPagingTouchSlop();
        minimumFlingVelocity = Math.max(config.getScaledMinimumFlingVelocity() * 4, 400);
        maximumFlingVelocity = config.getScaledMaximumFlingVelocity();
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        setWillNotDraw(true);
    }

    public void setOnPageChangeListener(OnPageChangeListener listener) {
        this.listener = listener;
    }

    public int getCurrentItem() {
        return currentItem;
    }

    public int getPageCount() {
        ensureDefaultActiveIndices();
        return activeChildIndices.size();
    }

    /**
     * Define quais filhos XML estão ativos na paginação horizontal e preserva a posição alvo.
     */
    public void setActiveChildIndices(List<Integer> indices, int targetActiveIndex) {
        activeIndicesConfigured = true;
        activeChildIndices.clear();
        int totalChildren = getChildCount();
        for (int index : indices) {
            if (index >= 0 && index < totalChildren && !activeChildIndices.contains(index)) {
                activeChildIndices.add(index);
            }
        }
        for (int i = 0; i < totalChildren; i++) {
            View child = getChildAt(i);
            child.setVisibility(activeChildIndices.contains(i) ? VISIBLE : GONE);
        }

        int count = activeChildIndices.size();
        int clamped = count == 0 ? 0 : clamp(targetActiveIndex, 0, count - 1);
        currentItem = clamped;
        if (!scroller.isFinished()) {
            scroller.abortAnimation();
        }
        isBeingDragged = false;
        isUnableToDrag = false;
        isSettling = false;
        recycleVelocityTracker();

        if (getWidth() > 0) {
            scrollTo(currentItem * getWidth(), 0);
        }
        requestLayout();
    }

    public void setCurrentItem(int index, boolean smooth) {
        ensureDefaultActiveIndices();
        int count = activeChildIndices.size();
        if (count == 0) {
            return;
        }
        int target = clamp(index, 0, count - 1);
        boolean changed = target != currentItem;
        currentItem = target;

        int width = getWidth();
        if (width <= 0) {
            if (listener != null) {
                listener.onPageSelected(currentItem);
                listener.onPageSettled(currentItem);
            }
            return;
        }

        int targetX = currentItem * width;
        if (!scroller.isFinished()) {
            scroller.abortAnimation();
        }

        boolean animate = smooth && areAnimationsEnabled() && Math.abs(targetX - getScrollX()) > 1;
        if (animate) {
            int dx = targetX - getScrollX();
            int duration = computeSettleDuration(dx, 0);
            isSettling = true;
            scroller.startScroll(getScrollX(), 0, dx, 0, duration);
            if (listener != null && changed) {
                listener.onPageSelected(currentItem);
            }
            postInvalidateOnAnimation();
        } else {
            isSettling = false;
            scrollTo(targetX, 0);
            dispatchPageScrolled();
            if (listener != null) {
                listener.onPageSelected(currentItem);
                listener.onPageSettled(currentItem);
            }
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        ensureDefaultActiveIndices();
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(width, height);

        int childWidthSpec = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
        int childHeightSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY);
        for (int childIndex : activeChildIndices) {
            View child = getChildAt(childIndex);
            if (child != null && child.getVisibility() != GONE) {
                child.measure(childWidthSpec, childHeightSpec);
            }
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        ensureDefaultActiveIndices();
        int width = r - l;
        int height = b - t;
        for (int i = 0; i < activeChildIndices.size(); i++) {
            View child = getChildAt(activeChildIndices.get(i));
            if (child != null && child.getVisibility() != GONE) {
                int left = i * width;
                child.layout(left, 0, left + width, height);
            }
        }
        if (!isBeingDragged && !isSettling && width > 0) {
            int desiredX = currentItem * width;
            if (getScrollX() != desiredX) {
                scrollTo(desiredX, 0);
            }
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        ensureDefaultActiveIndices();
        if (activeChildIndices.size() <= 1) {
            return false;
        }

        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) {
            resetTouchState();
            return false;
        }
        if (action != MotionEvent.ACTION_DOWN) {
            if (isBeingDragged) {
                return true;
            }
            if (isUnableToDrag) {
                return false;
            }
        }

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                activePointerId = ev.getPointerId(0);
                downX = ev.getX();
                downY = ev.getY();
                lastX = downX;
                isUnableToDrag = false;
                initOrResetVelocityTracker();
                velocityTracker.addMovement(ev);

                scroller.computeScrollOffset();
                if (isSettling && Math.abs(scroller.getFinalX() - scroller.getCurrX()) > touchSlop) {
                    scroller.abortAnimation();
                    isSettling = false;
                    isBeingDragged = true;
                    requestParentDisallowIntercept(true);
                    if (listener != null) {
                        listener.onDragStarted();
                    }
                } else {
                    isBeingDragged = false;
                }
                break;

            case MotionEvent.ACTION_MOVE:
                int pointerIndex = ev.findPointerIndex(activePointerId);
                if (pointerIndex < 0) {
                    break;
                }
                float x = ev.getX(pointerIndex);
                float y = ev.getY(pointerIndex);
                float dx = x - downX;
                float dy = y - downY;
                float absDx = Math.abs(dx);
                float absDy = Math.abs(dy);

                if (absDx > touchSlop && absDx > absDy * 1.15f) {
                    if (canChildScrollHorizontally(this, false, dx, x, y)) {
                        // Deixa o HorizontalScrollView filho rolar primeiro; atualiza âncora para
                        // permitir troca de página assim que o filho alcançar a borda.
                        downX = x;
                        lastX = x;
                        return false;
                    }
                    isBeingDragged = true;
                    lastX = x;
                    requestParentDisallowIntercept(true);
                    if (listener != null) {
                        listener.onDragStarted();
                    }
                } else if (absDy > touchSlop && absDy > absDx * 1.15f) {
                    isUnableToDrag = true;
                }
                if (velocityTracker != null) {
                    velocityTracker.addMovement(ev);
                }
                break;

            case MotionEvent.ACTION_POINTER_UP:
                onSecondaryPointerUp(ev);
                break;

            default:
                break;
        }
        return isBeingDragged;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        ensureDefaultActiveIndices();
        int count = activeChildIndices.size();
        if (count <= 1) {
            return false;
        }

        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain();
        }
        velocityTracker.addMovement(ev);

        int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                if (!scroller.isFinished()) {
                    scroller.abortAnimation();
                }
                isSettling = false;
                activePointerId = ev.getPointerId(0);
                downX = ev.getX();
                downY = ev.getY();
                lastX = downX;
                return true;

            case MotionEvent.ACTION_MOVE: {
                int pointerIndex = ev.findPointerIndex(activePointerId);
                if (pointerIndex < 0) {
                    return true;
                }
                float x = ev.getX(pointerIndex);
                float y = ev.getY(pointerIndex);
                if (!isBeingDragged) {
                    float absDx = Math.abs(x - downX);
                    float absDy = Math.abs(y - downY);
                    if (absDx > touchSlop && absDx > absDy) {
                        isBeingDragged = true;
                        lastX = x;
                        requestParentDisallowIntercept(true);
                        if (listener != null) {
                            listener.onDragStarted();
                        }
                    }
                }
                if (isBeingDragged) {
                    performDrag(lastX - x);
                    lastX = x;
                }
                return true;
            }

            case MotionEvent.ACTION_UP: {
                if (isBeingDragged) {
                    velocityTracker.computeCurrentVelocity(1000, maximumFlingVelocity);
                    int velocityX = (int) velocityTracker.getXVelocity(activePointerId);
                    int pointerIndex = ev.findPointerIndex(activePointerId);
                    float endX = pointerIndex >= 0 ? ev.getX(pointerIndex) : lastX;
                    int target = determineTargetPage(endX - downX, velocityX);
                    smoothSettleTo(target, velocityX);
                } else {
                    performClick();
                }
                resetTouchState();
                return true;
            }

            case MotionEvent.ACTION_CANCEL:
                if (isBeingDragged) {
                    int target = nearestPage();
                    smoothSettleTo(target, 0);
                }
                resetTouchState();
                return true;

            case MotionEvent.ACTION_POINTER_DOWN: {
                int index = ev.getActionIndex();
                lastX = ev.getX(index);
                activePointerId = ev.getPointerId(index);
                return true;
            }

            case MotionEvent.ACTION_POINTER_UP:
                onSecondaryPointerUp(ev);
                return true;

            default:
                return super.onTouchEvent(ev);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), scroller.getCurrY());
            dispatchPageScrolled();
            postInvalidateOnAnimation();
        } else if (isSettling) {
            isSettling = false;
            int width = getWidth();
            if (width > 0) {
                scrollTo(currentItem * width, 0);
            }
            dispatchPageScrolled();
            if (listener != null) {
                listener.onPageSettled(currentItem);
            }
        }
    }

    private void performDrag(float deltaX) {
        int width = getWidth();
        if (width <= 0) {
            return;
        }
        int maxScrollX = Math.max(0, (activeChildIndices.size() - 1) * width);
        int maxOverscroll = Math.round(width * MAX_OVERSCROLL_FRACTION);
        float currentScroll = getScrollX();
        float targetScroll = currentScroll + deltaX;

        if (targetScroll < 0f) {
            float damped = currentScroll < 0f
                    ? currentScroll + deltaX * OVERSCROLL_RESISTANCE
                    : targetScroll * OVERSCROLL_RESISTANCE;
            targetScroll = Math.max(-maxOverscroll, damped);
        } else if (targetScroll > maxScrollX) {
            float damped = currentScroll > maxScrollX
                    ? currentScroll + deltaX * OVERSCROLL_RESISTANCE
                    : maxScrollX + (targetScroll - maxScrollX) * OVERSCROLL_RESISTANCE;
            targetScroll = Math.min(maxScrollX + maxOverscroll, damped);
        }

        scrollTo(Math.round(targetScroll), 0);
        dispatchPageScrolled();
    }

    private int determineTargetPage(float totalDragX, int velocityX) {
        int count = activeChildIndices.size();
        if (count <= 1 || getWidth() <= 0) {
            return 0;
        }
        int target;
        if (Math.abs(velocityX) >= minimumFlingVelocity && Math.abs(totalDragX) > touchSlop) {
            target = velocityX < 0 ? currentItem + 1 : currentItem - 1;
        } else {
            target = nearestPage();
        }
        return clamp(target, 0, count - 1);
    }

    private int nearestPage() {
        int count = activeChildIndices.size();
        int width = getWidth();
        if (count <= 1 || width <= 0) {
            return 0;
        }
        return clamp(Math.round((float) getScrollX() / (float) width), 0, count - 1);
    }

    private void smoothSettleTo(int targetPage, int velocityX) {
        int width = getWidth();
        boolean changed = targetPage != currentItem;
        currentItem = targetPage;
        if (width <= 0) {
            if (listener != null) {
                listener.onPageSelected(currentItem);
                listener.onPageSettled(currentItem);
            }
            return;
        }
        int targetX = currentItem * width;
        int dx = targetX - getScrollX();
        if (dx == 0 || !areAnimationsEnabled()) {
            isSettling = false;
            scrollTo(targetX, 0);
            dispatchPageScrolled();
            if (listener != null) {
                if (changed) {
                    listener.onPageSelected(currentItem);
                }
                listener.onPageSettled(currentItem);
            }
            return;
        }

        int duration = computeSettleDuration(dx, velocityX);
        isSettling = true;
        scroller.startScroll(getScrollX(), 0, dx, 0, duration);
        if (listener != null && changed) {
            listener.onPageSelected(currentItem);
        }
        postInvalidateOnAnimation();
    }

    private int computeSettleDuration(int dx, int velocityX) {
        int width = Math.max(1, getWidth());
        float distanceRatio = Math.min(1f, Math.abs(dx) / (float) width);
        int absVelocity = Math.abs(velocityX);
        int duration;
        if (absVelocity > 0) {
            duration = Math.round(1000f * Math.abs(dx) / Math.max(absVelocity, minimumFlingVelocity));
            duration = Math.max(MIN_SETTLE_DURATION_MS, Math.min(MAX_SETTLE_DURATION_MS, duration));
        } else {
            duration = Math.round(
                    MIN_SETTLE_DURATION_MS
                            + (MAX_SETTLE_DURATION_MS - MIN_SETTLE_DURATION_MS) * distanceRatio
            );
        }
        return duration;
    }

    private void dispatchPageScrolled() {
        if (listener == null) {
            return;
        }
        int width = getWidth();
        int count = activeChildIndices.size();
        if (width <= 0 || count == 0) {
            return;
        }
        float maxScroll = Math.max(0, (count - 1) * width);
        float clamped = Math.max(0f, Math.min(maxScroll, getScrollX()));
        int position = Math.min(count - 1, (int) (clamped / width));
        float offset = (clamped - position * width) / width;
        listener.onPageScrolled(position, offset);
    }

    private boolean canChildScrollHorizontally(
            View view, boolean checkSelf, float dx, float x, float y
    ) {
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int scrollX = view.getScrollX();
            int scrollY = view.getScrollY();
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View child = group.getChildAt(i);
                if (child.getVisibility() != VISIBLE) {
                    continue;
                }
                float childX = x + scrollX - child.getLeft();
                float childY = y + scrollY - child.getTop();
                if (childX >= 0f && childX < child.getWidth()
                        && childY >= 0f && childY < child.getHeight()) {
                    if (canChildScrollHorizontally(child, true, dx, childX, childY)) {
                        return true;
                    }
                }
            }
        }
        return checkSelf && view.canScrollHorizontally(dx > 0f ? -1 : 1);
    }

    private void onSecondaryPointerUp(MotionEvent ev) {
        int pointerIndex = ev.getActionIndex();
        int pointerId = ev.getPointerId(pointerIndex);
        if (pointerId == activePointerId) {
            int newIndex = pointerIndex == 0 ? 1 : 0;
            lastX = ev.getX(newIndex);
            activePointerId = ev.getPointerId(newIndex);
            if (velocityTracker != null) {
                velocityTracker.clear();
            }
        }
    }

    private void initOrResetVelocityTracker() {
        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain();
        } else {
            velocityTracker.clear();
        }
    }

    private void recycleVelocityTracker() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    private void resetTouchState() {
        isBeingDragged = false;
        isUnableToDrag = false;
        activePointerId = INVALID_POINTER;
        recycleVelocityTracker();
    }

    private void requestParentDisallowIntercept(boolean disallow) {
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(disallow);
        }
    }

    private void ensureDefaultActiveIndices() {
        if (activeIndicesConfigured) {
            return;
        }
        activeChildIndices.clear();
        for (int i = 0; i < getChildCount(); i++) {
            activeChildIndices.add(i);
        }
    }

    private boolean areAnimationsEnabled() {
        float scale = Settings.Global.getFloat(
                getContext().getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
        );
        return scale > 0f;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
