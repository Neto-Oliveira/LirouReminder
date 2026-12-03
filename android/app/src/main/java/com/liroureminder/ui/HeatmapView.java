package com.liroureminder.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.List;
import java.util.Objects;

/**
 * Heatmap de histórico com colunas semanais e linhas de segunda-feira a domingo.
 * Os dados são alinhados à direita para que o dia mais recente fique no último espaço.
 */
public final class HeatmapView extends View {
    public static final int DEFAULT_WEEKS = 12;

    private static final int DAYS_PER_WEEK = 7;
    private static final int COLOR_NOT_SCHEDULED = Color.rgb(0xF1, 0xF2, 0xF6);
    private static final int COLOR_NO_RECORD = Color.rgb(0xAE, 0xB8, 0xFE);
    private static final int COLOR_STARTED = Color.rgb(0x75, 0x8B, 0xFD);
    private static final int COLOR_COMPLETED = Color.rgb(0x27, 0x18, 0x7E);

    public enum Status {
        NOT_SCHEDULED,
        NO_RECORD,
        STARTED,
        COMPLETED
    }

    public interface OnDayClickListener {
        /** Recebe o índice original em setData e o estado correspondente. */
        void onDayClick(int dayIndex, Status status);
    }

    private final Paint cellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cellRect = new RectF();
    private final int[] statusColors = new int[Status.values().length];
    private final int cellSizePx;
    private final int cellGapPx;
    private final float cornerRadiusPx;
    private final int touchSlop;

    private Status[] days = new Status[0];
    private int weeks = DEFAULT_WEEKS;
    private OnDayClickListener onDayClickListener;
    private int pressedDayIndex = -1;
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
        cellGapPx = dimension(TypedValue.COMPLEX_UNIT_DIP, 3f);
        cornerRadiusPx = dimension(TypedValue.COMPLEX_UNIT_DIP, 3f);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        cellPaint.setStyle(Paint.Style.FILL);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dimension(TypedValue.COMPLEX_UNIT_DIP, 1f));
        borderPaint.setColor(COLOR_STARTED);

        statusColors[Status.NOT_SCHEDULED.ordinal()] = COLOR_NOT_SCHEDULED;
        statusColors[Status.NO_RECORD.ordinal()] = COLOR_NO_RECORD;
        statusColors[Status.STARTED.ordinal()] = COLOR_STARTED;
        statusColors[Status.COMPLETED.ordinal()] = COLOR_COMPLETED;

        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        updateAccessibilityDescription();
    }

    /**
     * Substitui todos os dados. A lista deve estar ordenada do dia mais antigo ao mais recente.
     * Se houver menos de weeks * 7 itens, os espaços iniciais aparecem como NOT_SCHEDULED.
     * O último item ocupa o canto inferior direito (domingo da última semana).
     */
    public void setData(List<Status> days, int weeks) {
        Objects.requireNonNull(days, "days == null");
        if (weeks <= 0 || weeks > Integer.MAX_VALUE / DAYS_PER_WEEK) {
            throw new IllegalArgumentException("weeks deve ser maior que zero e ter tamanho válido");
        }

        int capacity = weeks * DAYS_PER_WEEK;
        if (days.size() > capacity) {
            throw new IllegalArgumentException("days não pode exceder weeks * 7");
        }

        Status[] copy = new Status[days.size()];
        for (int i = 0; i < days.size(); i++) {
            copy[i] = Objects.requireNonNull(days.get(i), "days não pode conter null");
        }

        this.days = copy;
        this.weeks = weeks;
        pressedDayIndex = -1;
        updateAccessibilityDescription();
        requestLayout();
        invalidate();
    }

    /**
     * Define as quatro cores preenchidas. O chamador pode resolver atributos do tema e chamar
     * este método novamente ao alternar entre tema claro e escuro.
     */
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

    /** Define a cor do contorno usado para separar as células do fundo. */
    public void setCellBorderColor(int color) {
        borderPaint.setColor(color);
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

        // Não limitar AT_MOST à largura disponível: o HorizontalScrollView precisa da largura total.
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

        int leadingEmptySlots = leadingEmptySlots();
        int capacity = weeks * DAYS_PER_WEEK;
        int stride = cellSizePx + cellGapPx;
        float radius = Math.min(cornerRadiusPx, cellSizePx / 2f);
        float borderInset = borderPaint.getStrokeWidth() / 2f;

        for (int slot = 0; slot < capacity; slot++) {
            int dayIndex = slot - leadingEmptySlots;
            Status status = dayIndex >= 0 ? days[dayIndex] : Status.NOT_SCHEDULED;
            int column = slot / DAYS_PER_WEEK;
            int row = slot % DAYS_PER_WEEK;
            float left = getPaddingLeft() + column * stride;
            float top = getPaddingTop() + row * stride;

            cellRect.set(left, top, left + cellSizePx, top + cellSizePx);
            cellPaint.setColor(statusColors[status.ordinal()]);
            canvas.drawRoundRect(cellRect, radius, radius, cellPaint);

            if (borderPaint.getColor() != Color.TRANSPARENT) {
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
                    clearPressedDay();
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

    private int dimension(int unit, float value) {
        return Math.round(TypedValue.applyDimension(
                unit,
                value,
                getResources().getDisplayMetrics()
        ));
    }

    private int desiredGridWidth() {
        return getPaddingLeft() + getPaddingRight()
                + weeks * cellSizePx + (weeks - 1) * cellGapPx;
    }

    private int desiredGridHeight() {
        return getPaddingTop() + getPaddingBottom()
                + DAYS_PER_WEEK * cellSizePx + (DAYS_PER_WEEK - 1) * cellGapPx;
    }

    private int leadingEmptySlots() {
        return weeks * DAYS_PER_WEEK - days.length;
    }

    private int dayIndexAt(float x, float y) {
        float gridX = x - getPaddingLeft();
        float gridY = y - getPaddingTop();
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
        int dayIndex = slot - leadingEmptySlots();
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

        String description = "Histórico de medicamentos: " + weeks
                + (weeks == 1 ? " semana" : " semanas")
                + ", em linhas de segunda a domingo e colunas do mais antigo ao mais recente. "
                + "Dias informados: " + days.length + ". "
                + "Concluídos: " + counts[Status.COMPLETED.ordinal()]
                + "; iniciados: " + counts[Status.STARTED.ordinal()]
                + "; sem registro: " + counts[Status.NO_RECORD.ordinal()]
                + "; não agendados: " + counts[Status.NOT_SCHEDULED.ordinal()] + ". "
                + "Legenda: não agendado; sem registro; iniciado; concluído. "
                + "Sem registro é neutro e não indica falha.";
        setContentDescription(description);
    }
}
