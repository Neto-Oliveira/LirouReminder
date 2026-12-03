package com.liroureminder.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.liroureminder.R;

import java.util.List;
import java.util.Objects;

/**
 * Heatmap de histórico estilo GitHub com colunas semanais, rótulos de mês no topo e
 * alinhamento real por dia da semana (linha 0 = segunda-feira .. linha 6 = domingo).
 */
public final class HeatmapView extends View {
    public static final int DEFAULT_WEEKS = 26;
    private static final int DAYS_PER_WEEK = 7;

    public enum Status {
        NOT_SCHEDULED,
        NO_RECORD,
        SKIPPED,
        STARTED,
        RESCUE_COMPLETED,
        COMPLETED
    }

    public interface OnDayClickListener {
        /** Recebe o índice original em setData e o estado correspondente. */
        void onDayClick(int dayIndex, Status status);
    }

    private final Paint cellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectedBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint monthLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cellRect = new RectF();
    private final int[] statusColors = new int[Status.values().length];

    private final int cellSizePx;
    private final int cellGapPx;
    private final float cornerRadiusPx;
    private final int monthHeaderHeightPx;
    private final int touchSlop;

    private Status[] days = new Status[0];
    private String[] monthLabels = new String[0];
    private int weeks = DEFAULT_WEEKS;
    private int endDayOfWeekIso = DAYS_PER_WEEK; // 1 = Seg .. 7 = Dom
    private OnDayClickListener onDayClickListener;
    private String accessibilityTitle;
    private int pressedDayIndex = -1;
    private int selectedDayIndex = -1;
    private float downX;
    private float downY;

    public HeatmapView(Context context) {
        this(context, null);
    }

    public HeatmapView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public HeatmapView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        cellSizePx = dimension(TypedValue.COMPLEX_UNIT_DIP, 14f);
        cellGapPx = dimension(TypedValue.COMPLEX_UNIT_DIP, 3.5f);
        cornerRadiusPx = dimension(TypedValue.COMPLEX_UNIT_DIP, 3.5f);
        monthHeaderHeightPx = dimension(TypedValue.COMPLEX_UNIT_DIP, 18f);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        cellPaint.setStyle(Paint.Style.FILL);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dimension(TypedValue.COMPLEX_UNIT_DIP, 0.75f));
        borderPaint.setColor(Color.TRANSPARENT);

        selectedBorderPaint.setStyle(Paint.Style.STROKE);
        selectedBorderPaint.setStrokeWidth(dimension(TypedValue.COMPLEX_UNIT_DIP, 1.8f));
        selectedBorderPaint.setColor(context.getColor(R.color.color_text_primary));

        monthLabelPaint.setTextSize(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 10f, getResources().getDisplayMetrics()
        ));
        monthLabelPaint.setTypeface(Typeface.DEFAULT_BOLD);
        monthLabelPaint.setColor(context.getColor(R.color.color_text_secondary));

        statusColors[Status.NOT_SCHEDULED.ordinal()] = context.getColor(R.color.heatmap_not_scheduled);
        statusColors[Status.NO_RECORD.ordinal()] = context.getColor(R.color.heatmap_no_record);
        statusColors[Status.SKIPPED.ordinal()] = context.getColor(R.color.heatmap_skipped);
        statusColors[Status.STARTED.ordinal()] = context.getColor(R.color.heatmap_started);
        statusColors[Status.RESCUE_COMPLETED.ordinal()] = context.getColor(R.color.heatmap_rescue);
        statusColors[Status.COMPLETED.ordinal()] = context.getColor(R.color.heatmap_completed);

        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        updateAccessibilityDescription();
    }

    public int getCellSizePx() {
        return cellSizePx;
    }

    public int getCellGapPx() {
        return cellGapPx;
    }

    public int getMonthHeaderHeightPx() {
        return monthLabels.length > 0 ? monthHeaderHeightPx : 0;
    }

    public void setAccessibilityTitle(String title) {
        this.accessibilityTitle = title;
        updateAccessibilityDescription();
    }

    /**
     * Compatibilidade retroativa: assume que o último item cai no domingo (ISO 7).
     */
    public void setData(List<Status> days, int weeks) {
        setData(days, weeks, DAYS_PER_WEEK, null);
    }

    /**
     * Substitui os dados alinhando o último dia no {@code endDayOfWeekIso} (1 = segunda .. 7 = domingo)
     * da última coluna semanal, sem deslocar os dias da semana quando hoje não é domingo.
     */
    public void setData(
            List<Status> days,
            int weeks,
            int endDayOfWeekIso,
            List<String> weekMonthLabels
    ) {
        Objects.requireNonNull(days, "days == null");
        if (weeks <= 0 || weeks > Integer.MAX_VALUE / DAYS_PER_WEEK) {
            throw new IllegalArgumentException("weeks deve ser maior que zero e ter tamanho válido");
        }
        if (endDayOfWeekIso < 1 || endDayOfWeekIso > DAYS_PER_WEEK) {
            throw new IllegalArgumentException("endDayOfWeekIso deve estar entre 1 e 7");
        }

        int maxSlots = (weeks - 1) * DAYS_PER_WEEK + endDayOfWeekIso;
        if (days.size() > maxSlots) {
            throw new IllegalArgumentException("days excede a capacidade da grade alinhada");
        }

        Status[] copy = new Status[days.size()];
        for (int i = 0; i < days.size(); i++) {
            copy[i] = Objects.requireNonNull(days.get(i), "days não pode conter null");
        }

        this.days = copy;
        this.weeks = weeks;
        this.endDayOfWeekIso = endDayOfWeekIso;
        if (weekMonthLabels != null && !weekMonthLabels.isEmpty()) {
            this.monthLabels = weekMonthLabels.toArray(new String[0]);
        } else {
            this.monthLabels = new String[0];
        }
        pressedDayIndex = -1;
        selectedDayIndex = -1;
        updateAccessibilityDescription();
        requestLayout();
        invalidate();
    }

    public void setStatusColors(
            int notScheduledColor,
            int noRecordColor,
            int startedColor,
            int completedColor
    ) {
        statusColors[Status.NOT_SCHEDULED.ordinal()] = notScheduledColor;
        statusColors[Status.NO_RECORD.ordinal()] = noRecordColor;
        statusColors[Status.STARTED.ordinal()] = startedColor;
        statusColors[Status.COMPLETED.ordinal()] = completedColor;
        invalidate();
    }

    public void setStatusColors(
            int notScheduledColor,
            int noRecordColor,
            int skippedColor,
            int startedColor,
            int rescueCompletedColor,
            int completedColor
    ) {
        statusColors[Status.NOT_SCHEDULED.ordinal()] = notScheduledColor;
        statusColors[Status.NO_RECORD.ordinal()] = noRecordColor;
        statusColors[Status.SKIPPED.ordinal()] = skippedColor;
        statusColors[Status.STARTED.ordinal()] = startedColor;
        statusColors[Status.RESCUE_COMPLETED.ordinal()] = rescueCompletedColor;
        statusColors[Status.COMPLETED.ordinal()] = completedColor;
        invalidate();
    }

    public void setCellBorderColor(int color) {
        borderPaint.setColor(color);
        invalidate();
    }

    public void setSelectedBorderColor(int color) {
        selectedBorderPaint.setColor(color);
        invalidate();
    }

    public void setLabelTextColor(int color) {
        monthLabelPaint.setColor(color);
        invalidate();
    }

    public void setSelectedDayIndex(int index) {
        selectedDayIndex = (index >= 0 && index < days.length) ? index : -1;
        invalidate();
    }

    public void setOnDayClickListener(OnDayClickListener listener) {
        onDayClickListener = listener;
        pressedDayIndex = -1;
        setClickable(listener != null || hasOnClickListeners());
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredWidth = Math.max(getSuggestedMinimumWidth(), desiredGridWidth());
        int desiredHeight = Math.max(getSuggestedMinimumHeight(), desiredGridHeight());

        int measuredWidth = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(widthMeasureSpec)
                : desiredWidth;
        int measuredHeight = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(heightMeasureSpec)
                : desiredHeight;
        setMeasuredDimension(measuredWidth, measuredHeight);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int stride = cellSizePx + cellGapPx;
        int headerHeight = getMonthHeaderHeightPx();
        float radius = Math.min(cornerRadiusPx, cellSizePx / 2f);
        float borderInset = borderPaint.getStrokeWidth() / 2f;
        float selectedInset = selectedBorderPaint.getStrokeWidth() / 2f;

        // Rótulos de mês ao longo do topo das colunas
        if (headerHeight > 0) {
            Paint.FontMetrics fm = monthLabelPaint.getFontMetrics();
            float baseline = getPaddingTop() + headerHeight - dimension(TypedValue.COMPLEX_UNIT_DIP, 5f)
                    - Math.max(0f, fm.bottom / 2f);
            int limit = Math.min(weeks, monthLabels.length);
            for (int col = 0; col < limit; col++) {
                String label = monthLabels[col];
                if (label != null && !label.isEmpty()) {
                    float x = getPaddingLeft() + col * stride;
                    canvas.drawText(label, x, baseline, monthLabelPaint);
                }
            }
        }

        int lastSlot = lastOccupiedSlot();
        int firstDaySlot = firstDaySlot();

        for (int slot = 0; slot <= lastSlot; slot++) {
            int dayIndex = slot - firstDaySlot;
            Status status = dayIndex >= 0 ? days[dayIndex] : Status.NOT_SCHEDULED;
            int column = slot / DAYS_PER_WEEK;
            int row = slot % DAYS_PER_WEEK;
            float left = getPaddingLeft() + column * stride;
            float top = getPaddingTop() + headerHeight + row * stride;

            cellRect.set(left, top, left + cellSizePx, top + cellSizePx);
            cellPaint.setColor(statusColors[status.ordinal()]);
            canvas.drawRoundRect(cellRect, radius, radius, cellPaint);

            if (dayIndex >= 0 && dayIndex == selectedDayIndex) {
                cellRect.inset(selectedInset, selectedInset);
                canvas.drawRoundRect(
                        cellRect,
                        Math.max(0f, radius - selectedInset),
                        Math.max(0f, radius - selectedInset),
                        selectedBorderPaint
                );
            } else if (borderPaint.getColor() != Color.TRANSPARENT) {
                cellRect.inset(borderInset, borderInset);
                canvas.drawRoundRect(
                        cellRect,
                        Math.max(0f, radius - borderInset),
                        Math.max(0f, radius - borderInset),
                        borderPaint
                );
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (onDayClickListener == null || !isEnabled()) {
            return super.onTouchEvent(event);
        }

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                pressedDayIndex = dayIndexAt(downX, downY);
                if (pressedDayIndex >= 0) {
                    setPressed(true);
                    return true;
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                if (pressedDayIndex >= 0
                        && (Math.abs(event.getX() - downX) > touchSlop
                        || Math.abs(event.getY() - downY) > touchSlop)) {
                    clearPressedDay();
                }
                return pressedDayIndex >= 0;
            case MotionEvent.ACTION_UP:
                int clickedDayIndex = dayIndexAt(event.getX(), event.getY());
                if (pressedDayIndex >= 0 && clickedDayIndex == pressedDayIndex) {
                    int dayIndex = pressedDayIndex;
                    Status status = days[dayIndex];
                    OnDayClickListener listener = onDayClickListener;
                    selectedDayIndex = dayIndex;
                    clearPressedDay();
                    invalidate();
                    performClick();
                    if (listener != null) {
                        listener.onDayClick(dayIndex, status);
                    }
                } else {
                    clearPressedDay();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                clearPressedDay();
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    /**
     * Cria uma coluna fixa alinhada com as 7 linhas (S T Q Q S S D) para ficar à esquerda do
     * HorizontalScrollView sem sumir ao rolar as semanas.
     */
    public View createWeekdayAxisView() {
        return new WeekdayAxisView(getContext(), this);
    }

    private int dimension(int unit, float value) {
        return Math.round(TypedValue.applyDimension(
                unit, value, getResources().getDisplayMetrics()
        ));
    }

    private int desiredGridWidth() {
        return getPaddingLeft() + getPaddingRight()
                + weeks * cellSizePx + (weeks - 1) * cellGapPx;
    }

    private int desiredGridHeight() {
        return getPaddingTop() + getPaddingBottom()
                + getMonthHeaderHeightPx()
                + DAYS_PER_WEEK * cellSizePx + (DAYS_PER_WEEK - 1) * cellGapPx;
    }

    private int lastOccupiedSlot() {
        return (weeks - 1) * DAYS_PER_WEEK + (endDayOfWeekIso - 1);
    }

    private int firstDaySlot() {
        return lastOccupiedSlot() - (days.length - 1);
    }

    private int dayIndexAt(float x, float y) {
        float gridX = x - getPaddingLeft();
        float gridY = y - getPaddingTop() - getMonthHeaderHeightPx();
        if (gridX < 0f || gridY < 0f) {
            return -1;
        }

        int stride = cellSizePx + cellGapPx;
        int column = (int) (gridX / stride);
        int row = (int) (gridY / stride);
        if (column >= weeks || row >= DAYS_PER_WEEK) {
            return -1;
        }

        float xInsideColumn = gridX - column * stride;
        float yInsideRow = gridY - row * stride;
        if (xInsideColumn >= cellSizePx || yInsideRow >= cellSizePx) {
            return -1;
        }

        int slot = column * DAYS_PER_WEEK + row;
        if (slot > lastOccupiedSlot()) {
            return -1;
        }
        int dayIndex = slot - firstDaySlot();
        return dayIndex >= 0 && dayIndex < days.length ? dayIndex : -1;
    }

    private void clearPressedDay() {
        pressedDayIndex = -1;
        setPressed(false);
    }

    private void updateAccessibilityDescription() {
        int[] counts = new int[Status.values().length];
        for (Status day : days) {
            counts[day.ordinal()]++;
        }
        int showedUp = counts[Status.COMPLETED.ordinal()]
                + counts[Status.RESCUE_COMPLETED.ordinal()]
                + counts[Status.STARTED.ordinal()];
        String heading = (accessibilityTitle == null || accessibilityTitle.trim().isEmpty())
                ? getContext().getString(R.string.module_history_title)
                : accessibilityTitle;
        String description = heading + ": " + weeks
                + (weeks == 1 ? " semana" : " semanas")
                + ", de segunda a domingo. "
                + showedUp + " dias em que você apareceu. "
                + "Concluídos: " + counts[Status.COMPLETED.ordinal()]
                + "; modo leve: " + counts[Status.RESCUE_COMPLETED.ordinal()]
                + "; iniciados: " + counts[Status.STARTED.ordinal()]
                + "; não deu hoje: " + counts[Status.SKIPPED.ordinal()]
                + "; sem registro: " + counts[Status.NO_RECORD.ordinal()] + ".";
        setContentDescription(description);
    }

    private static final class WeekdayAxisView extends View {
        private static final String[] INITIALS = {"S", "T", "Q", "Q", "S", "S", "D"};
        private final HeatmapView heatmap;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int axisWidthPx;

        WeekdayAxisView(Context context, HeatmapView heatmap) {
            super(context);
            this.heatmap = heatmap;
            paint.setTextSize(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP, 10f, getResources().getDisplayMetrics()
            ));
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(context.getColor(R.color.color_text_secondary));
            axisWidthPx = Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 18f, getResources().getDisplayMetrics()
            ));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int height = heatmap.getPaddingTop() + heatmap.getPaddingBottom()
                    + heatmap.getMonthHeaderHeightPx()
                    + DAYS_PER_WEEK * heatmap.getCellSizePx()
                    + (DAYS_PER_WEEK - 1) * heatmap.getCellGapPx();
            setMeasuredDimension(axisWidthPx, height);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int stride = heatmap.getCellSizePx() + heatmap.getCellGapPx();
            int headerHeight = heatmap.getMonthHeaderHeightPx();
            Paint.FontMetrics fm = paint.getFontMetrics();
            float textCenterOffset = -(fm.ascent + fm.descent) / 2f;
            float centerX = axisWidthPx / 2f;
            for (int row = 0; row < DAYS_PER_WEEK; row++) {
                float cellCenterY = heatmap.getPaddingTop() + headerHeight
                        + row * stride + heatmap.getCellSizePx() / 2f;
                canvas.drawText(INITIALS[row], centerX, cellCenterY + textCenterOffset, paint);
            }
        }
    }
}
