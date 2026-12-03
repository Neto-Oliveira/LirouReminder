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
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;

import com.liroureminder.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Heatmap de histórico estilo GitHub com colunas semanais, rótulos de mês no topo,
 * suporte a zoom suave (pinça e botões) com números dos dias em alto contraste e
 * alinhamento real por dia da semana (linha 0 = segunda-feira .. linha 6 = domingo).
 */
public final class HeatmapView extends View {
    public static final int DEFAULT_WEEKS = 26;
    public static final float MIN_ZOOM = 0.75f;
    public static final float DEFAULT_ZOOM = 1.0f;
    public static final float MAX_ZOOM = 2.0f;
    public static final float ZOOM_STEP = 0.25f;
    public static final float DAY_NUMBER_ZOOM_THRESHOLD = 1.35f;

    private static final int DAYS_PER_WEEK = 7;
    private static final float[] ZOOM_PRESET_STEPS = {0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f};
    private static final float ZOOM_EPSILON = 0.002f;
    private static final int CONTRAST_LIGHT_TEXT = 0xFFFFFFFF;
    private static final int CONTRAST_DARK_TEXT = 0xFF13102B;
    private static final String[] DAY_NUMBER_LABELS = {
            "", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10",
            "11", "12", "13", "14", "15", "16", "17", "18", "19", "20",
            "21", "22", "23", "24", "25", "26", "27", "28", "29", "30", "31"
    };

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

    public interface OnZoomChangeListener {
        /**
         * Notifica mudanças de zoom no heatmap.
         *
         * @param view      o heatmap que mudou
         * @param oldZoom   fator anterior
         * @param newZoom   novo fator já limitado entre {@link #MIN_ZOOM} e {@link #MAX_ZOOM}
         * @param focusX    coordenada X local do ponto focal (em px) quando originado de pinça
         * @param fromPinch {@code true} se originado de gesto de pinça do usuário
         */
        void onZoomChanged(
                HeatmapView view, float oldZoom, float newZoom, float focusX, boolean fromPinch
        );

        /** Notifica o fim de um gesto de pinça para persistir o zoom final. */
        default void onZoomGestureEnd(HeatmapView view, float finalZoom) {
        }
    }

    private final Paint cellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectedBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint monthLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dayNumberPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cellRect = new RectF();
    private final int[] statusColors = new int[Status.values().length];
    private final int[] statusDayNumberColors = new int[Status.values().length];
    private final List<WeekdayAxisView> attachedAxes = new ArrayList<>();
    private final ScaleGestureDetector scaleGestureDetector;

    private final float baseCellSizePx;
    private final float baseCellGapPx;
    private final float baseCornerRadiusPx;
    private final float baseMonthHeaderHeightPx;
    private final float baseMonthTextSizePx;
    private final float monthBaselineBottomOffsetPx;
    private final float monthLabelMinGapPx;
    private final float minDayNumberTextSizePx;
    private final int touchSlop;

    private float zoomFactor = DEFAULT_ZOOM;
    private int cellSizePx;
    private int cellGapPx;
    private float cornerRadiusPx;
    private int monthHeaderHeightPx;

    private Status[] days = new Status[0];
    private int[] dayNumbers = new int[0];
    private String[] monthLabels = new String[0];
    private int weeks = DEFAULT_WEEKS;
    private int endDayOfWeekIso = DAYS_PER_WEEK; // 1 = Seg .. 7 = Dom
    private OnDayClickListener onDayClickListener;
    private OnZoomChangeListener onZoomChangeListener;
    private boolean zoomEnabled = true;
    private String accessibilityTitle;
    private int pressedDayIndex = -1;
    private int selectedDayIndex = -1;
    private boolean pinchOccurredInGesture;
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

        baseCellSizePx = dimensionFloat(TypedValue.COMPLEX_UNIT_DIP, 14f);
        baseCellGapPx = dimensionFloat(TypedValue.COMPLEX_UNIT_DIP, 3.5f);
        baseCornerRadiusPx = dimensionFloat(TypedValue.COMPLEX_UNIT_DIP, 3.5f);
        baseMonthHeaderHeightPx = dimensionFloat(TypedValue.COMPLEX_UNIT_DIP, 18f);
        baseMonthTextSizePx = dimensionFloat(TypedValue.COMPLEX_UNIT_SP, 10f);
        monthBaselineBottomOffsetPx = dimensionFloat(TypedValue.COMPLEX_UNIT_DIP, 5f);
        monthLabelMinGapPx = dimensionFloat(TypedValue.COMPLEX_UNIT_DIP, 4f);
        minDayNumberTextSizePx = dimensionFloat(TypedValue.COMPLEX_UNIT_DIP, 8f);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        cellPaint.setStyle(Paint.Style.FILL);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dimensionFloat(TypedValue.COMPLEX_UNIT_DIP, 0.75f));
        borderPaint.setColor(Color.TRANSPARENT);

        selectedBorderPaint.setStyle(Paint.Style.STROKE);
        selectedBorderPaint.setStrokeWidth(dimensionFloat(TypedValue.COMPLEX_UNIT_DIP, 1.8f));
        selectedBorderPaint.setColor(context.getColor(R.color.color_text_primary));

        monthLabelPaint.setTypeface(Typeface.DEFAULT_BOLD);
        monthLabelPaint.setColor(context.getColor(R.color.color_text_secondary));

        dayNumberPaint.setTypeface(Typeface.DEFAULT_BOLD);
        dayNumberPaint.setTextAlign(Paint.Align.CENTER);

        statusColors[Status.NOT_SCHEDULED.ordinal()] = context.getColor(R.color.heatmap_not_scheduled);
        statusColors[Status.NO_RECORD.ordinal()] = context.getColor(R.color.heatmap_no_record);
        statusColors[Status.SKIPPED.ordinal()] = context.getColor(R.color.heatmap_skipped);
        statusColors[Status.STARTED.ordinal()] = context.getColor(R.color.heatmap_started);
        statusColors[Status.RESCUE_COMPLETED.ordinal()] = context.getColor(R.color.heatmap_rescue);
        statusColors[Status.COMPLETED.ordinal()] = context.getColor(R.color.heatmap_completed);
        refreshDayNumberContrastColors();

        scaleGestureDetector = new ScaleGestureDetector(
                context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScaleBegin(ScaleGestureDetector detector) {
                        if (!zoomEnabled) {
                            return false;
                        }
                        pinchOccurredInGesture = true;
                        clearPressedDay();
                        disallowParentIntercept(true);
                        return true;
                    }

                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        if (!zoomEnabled) {
                            return false;
                        }
                        float nextZoom = clampZoom(zoomFactor * detector.getScaleFactor());
                        if (Math.abs(nextZoom - zoomFactor) >= ZOOM_EPSILON) {
                            applyZoomInternal(nextZoom, detector.getFocusX(), true);
                        }
                        return true;
                    }

                    @Override
                    public void onScaleEnd(ScaleGestureDetector detector) {
                        if (onZoomChangeListener != null) {
                            onZoomChangeListener.onZoomGestureEnd(HeatmapView.this, zoomFactor);
                        }
                    }
                }
        );
        scaleGestureDetector.setQuickScaleEnabled(false);

        updateScaledMetrics();
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        updateAccessibilityDescription();
    }

    /** Limita qualquer valor de zoom ao intervalo suportado [{@link #MIN_ZOOM}, {@link #MAX_ZOOM}]. */
    public static float clampZoom(float zoom) {
        if (Float.isNaN(zoom) || Float.isInfinite(zoom)) {
            return DEFAULT_ZOOM;
        }
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
    }

    /** Avança ou recua o zoom para o próximo degrau discreto de 25%. */
    public static float stepZoom(float currentZoom, int direction) {
        float clamped = clampZoom(currentZoom);
        if (direction > 0) {
            for (float step : ZOOM_PRESET_STEPS) {
                if (step > clamped + 0.01f) {
                    return step;
                }
            }
            return MAX_ZOOM;
        }
        if (direction < 0) {
            for (int i = ZOOM_PRESET_STEPS.length - 1; i >= 0; i--) {
                if (ZOOM_PRESET_STEPS[i] < clamped - 0.01f) {
                    return ZOOM_PRESET_STEPS[i];
                }
            }
            return MIN_ZOOM;
        }
        return clamped;
    }

    /** Converte o fator de zoom em porcentagem inteira (ex.: 1.25f -> 125). */
    public static int zoomPercent(float zoom) {
        return Math.round(clampZoom(zoom) * 100f);
    }

    /** Indica se o zoom atual é grande o suficiente para exibir o número do dia dentro do quadrado. */
    public static boolean shouldShowDayNumbers(float zoom) {
        return clampZoom(zoom) >= DAY_NUMBER_ZOOM_THRESHOLD;
    }

    /** Escala uma dimensão base pelo fator de zoom respeitando um tamanho mínimo em pixels. */
    public static int scaledDimension(float basePx, float zoom, int minPx) {
        return Math.max(minPx, Math.round(basePx * clampZoom(zoom)));
    }

    /**
     * Calcula o novo {@code scrollX} de um {@code HorizontalScrollView} após mudar o zoom,
     * preservando o ponto focal sob os dedos ou o centro/borda desejada.
     */
    public static int computeZoomedScrollX(
            int currentScrollX,
            float focalXInView,
            float oldScale,
            float newScale,
            int newContentWidth,
            int viewportWidth
    ) {
        int maxScroll = Math.max(0, newContentWidth - Math.max(0, viewportWidth));
        if (maxScroll == 0) {
            return 0;
        }
        float safeOld = Math.max(0.01f, clampZoom(oldScale));
        float safeNew = clampZoom(newScale);
        float ratio = safeNew / safeOld;
        float focalInViewport = focalXInView - currentScrollX;
        int desired = Math.round(focalXInView * ratio - focalInViewport);
        return Math.max(0, Math.min(maxScroll, desired));
    }

    /**
     * Escolhe entre texto claro e escuro aquele com maior contraste WCAG sobre {@code backgroundColor}.
     */
    public static int contrastingTextColor(int backgroundColor, int lightTextColor, int darkTextColor) {
        double lightContrast = contrastRatio(backgroundColor, lightTextColor);
        double darkContrast = contrastRatio(backgroundColor, darkTextColor);
        return lightContrast >= darkContrast ? lightTextColor : darkTextColor;
    }

    /** Calcula a razão de contraste WCAG 2.x (entre 1.0 e 21.0) para duas cores RGB opacas. */
    public static double contrastRatio(int colorA, int colorB) {
        double lumA = relativeLuminance(colorA);
        double lumB = relativeLuminance(colorB);
        double lighter = Math.max(lumA, lumB);
        double darker = Math.min(lumA, lumB);
        return (lighter + 0.05d) / (darker + 0.05d);
    }

    static double relativeLuminance(int argb) {
        double r = linearizeChannel(((argb >> 16) & 0xFF) / 255.0d);
        double g = linearizeChannel(((argb >> 8) & 0xFF) / 255.0d);
        double b = linearizeChannel((argb & 0xFF) / 255.0d);
        return 0.2126d * r + 0.7152d * g + 0.0722d * b;
    }

    private static double linearizeChannel(double channel) {
        return channel <= 0.03928d
                ? channel / 12.92d
                : Math.pow((channel + 0.055d) / 1.055d, 2.4d);
    }

    public float getZoomFactor() {
        return zoomFactor;
    }

    public void setZoomEnabled(boolean enabled) {
        this.zoomEnabled = enabled;
    }

    public void setOnZoomChangeListener(OnZoomChangeListener listener) {
        this.onZoomChangeListener = listener;
    }

    /**
     * Ajusta programaticamente o fator de zoom (sem disparar callback de pinça).
     * Atualiza layout, eixo de dias da semana vinculado e redesenha a grade.
     */
    public void setZoomFactor(float zoom) {
        float clamped = clampZoom(zoom);
        if (Math.abs(clamped - zoomFactor) < ZOOM_EPSILON) {
            return;
        }
        applyZoomInternal(clamped, 0f, false);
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

    public int getDesiredGridWidth() {
        return desiredGridWidth();
    }

    public void setAccessibilityTitle(String title) {
        this.accessibilityTitle = title;
        updateAccessibilityDescription();
    }

    /**
     * Compatibilidade retroativa: assume que o último item cai no domingo (ISO 7).
     */
    public void setData(List<Status> days, int weeks) {
        setData(days, weeks, DAYS_PER_WEEK, null, null);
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
        setData(days, weeks, endDayOfWeekIso, weekMonthLabels, null);
    }

    /**
     * Substitui os dados incluindo opcionalmente o número do dia do mês (1..31) de cada célula,
     * exibido dentro dos quadrados quando o zoom atinge {@link #DAY_NUMBER_ZOOM_THRESHOLD}.
     */
    public void setData(
            List<Status> days,
            int weeks,
            int endDayOfWeekIso,
            List<String> weekMonthLabels,
            List<Integer> dayOfMonthNumbers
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

        int[] copiedDayNumbers = new int[0];
        if (dayOfMonthNumbers != null && dayOfMonthNumbers.size() == days.size()) {
            copiedDayNumbers = new int[days.size()];
            for (int i = 0; i < days.size(); i++) {
                Integer val = dayOfMonthNumbers.get(i);
                copiedDayNumbers[i] = val != null ? val : 0;
            }
        }

        this.days = copy;
        this.dayNumbers = copiedDayNumbers;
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
        syncAttachedAxes();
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
        refreshDayNumberContrastColors();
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
        refreshDayNumberContrastColors();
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
        boolean drawDayNumbers = shouldShowDayNumbers(zoomFactor) && dayNumbers.length == days.length;
        float dayNumberTextCenterOffset = 0f;
        if (drawDayNumbers) {
            Paint.FontMetrics dayFm = dayNumberPaint.getFontMetrics();
            dayNumberTextCenterOffset = -(dayFm.ascent + dayFm.descent) / 2f;
        }

        // Rótulos de mês ao longo do topo das colunas (com proteção contra sobreposição em zoom compacto)
        if (headerHeight > 0) {
            Paint.FontMetrics fm = monthLabelPaint.getFontMetrics();
            float baseline = getPaddingTop() + headerHeight - monthBaselineBottomOffsetPx
                    - Math.max(0f, fm.bottom / 2f);
            int limit = Math.min(weeks, monthLabels.length);
            float lastRightX = Float.NEGATIVE_INFINITY;
            for (int col = 0; col < limit; col++) {
                String label = monthLabels[col];
                if (label != null && !label.isEmpty()) {
                    float x = getPaddingLeft() + col * stride;
                    if (x >= lastRightX + monthLabelMinGapPx) {
                        canvas.drawText(label, x, baseline, monthLabelPaint);
                        lastRightX = x + monthLabelPaint.measureText(label);
                    }
                }
            }
        }

        int lastSlot = lastOccupiedSlot();
        int firstDaySlot = firstDaySlot();

        for (int slot = 0; slot <= lastSlot; slot++) {
            int dayIndex = slot - firstDaySlot;
            Status status = dayIndex >= 0 ? days[dayIndex] : Status.NOT_SCHEDULED;
            int statusOrdinal = status.ordinal();
            int column = slot / DAYS_PER_WEEK;
            int row = slot % DAYS_PER_WEEK;
            float left = getPaddingLeft() + column * stride;
            float top = getPaddingTop() + headerHeight + row * stride;

            cellRect.set(left, top, left + cellSizePx, top + cellSizePx);
            cellPaint.setColor(statusColors[statusOrdinal]);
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

            if (drawDayNumbers && dayIndex >= 0) {
                int dayOfMonth = dayNumbers[dayIndex];
                if (dayOfMonth >= 1 && dayOfMonth < DAY_NUMBER_LABELS.length) {
                    dayNumberPaint.setColor(statusDayNumberColors[statusOrdinal]);
                    float centerX = left + cellSizePx / 2f;
                    float centerY = top + cellSizePx / 2f + dayNumberTextCenterOffset;
                    canvas.drawText(DAY_NUMBER_LABELS[dayOfMonth], centerX, centerY, dayNumberPaint);
                }
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled() || (!zoomEnabled && onDayClickListener == null)) {
            return super.onTouchEvent(event);
        }

        int action = event.getActionMasked();

        if (zoomEnabled) {
            if (event.getPointerCount() >= 2) {
                pinchOccurredInGesture = true;
                clearPressedDay();
                disallowParentIntercept(true);
            }
            scaleGestureDetector.onTouchEvent(event);
            if (scaleGestureDetector.isInProgress()) {
                pinchOccurredInGesture = true;
                clearPressedDay();
                disallowParentIntercept(true);
            }
        }

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                pinchOccurredInGesture = false;
                downX = event.getX();
                downY = event.getY();
                pressedDayIndex = onDayClickListener != null ? dayIndexAt(downX, downY) : -1;
                if (pressedDayIndex >= 0) {
                    setPressed(true);
                }
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                if (zoomEnabled) {
                    pinchOccurredInGesture = true;
                    clearPressedDay();
                    disallowParentIntercept(true);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (pinchOccurredInGesture
                        || (zoomEnabled && (event.getPointerCount() >= 2 || scaleGestureDetector.isInProgress()))) {
                    clearPressedDay();
                    disallowParentIntercept(true);
                    return true;
                }
                if (pressedDayIndex >= 0
                        && (Math.abs(event.getX() - downX) > touchSlop
                        || Math.abs(event.getY() - downY) > touchSlop)) {
                    clearPressedDay();
                }
                return pressedDayIndex >= 0 || zoomEnabled;

            case MotionEvent.ACTION_POINTER_UP:
                if (pinchOccurredInGesture) {
                    disallowParentIntercept(true);
                }
                return true;

            case MotionEvent.ACTION_UP: {
                disallowParentIntercept(false);
                boolean wasPinch = pinchOccurredInGesture;
                pinchOccurredInGesture = false;
                if (!wasPinch && onDayClickListener != null && pressedDayIndex >= 0) {
                    int clickedDayIndex = dayIndexAt(event.getX(), event.getY());
                    if (clickedDayIndex == pressedDayIndex) {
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
                        return true;
                    }
                }
                clearPressedDay();
                return true;
            }

            case MotionEvent.ACTION_CANCEL:
                disallowParentIntercept(false);
                pinchOccurredInGesture = false;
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
        WeekdayAxisView axis = new WeekdayAxisView(getContext(), this);
        attachedAxes.add(axis);
        return axis;
    }

    private void applyZoomInternal(float newZoom, float focusX, boolean fromPinch) {
        float oldZoom = zoomFactor;
        zoomFactor = newZoom;
        updateScaledMetrics();
        syncAttachedAxes();
        requestLayout();
        invalidate();
        if (onZoomChangeListener != null) {
            onZoomChangeListener.onZoomChanged(this, oldZoom, newZoom, focusX, fromPinch);
        }
    }

    private void updateScaledMetrics() {
        cellSizePx = scaledDimension(baseCellSizePx, zoomFactor, 1);
        cellGapPx = scaledDimension(baseCellGapPx, zoomFactor, 1);
        cornerRadiusPx = Math.max(1f, baseCornerRadiusPx * zoomFactor);
        float headerScale = Math.max(0.95f, Math.min(1.2f, 0.85f + 0.15f * zoomFactor));
        monthHeaderHeightPx = Math.max(1, Math.round(baseMonthHeaderHeightPx * headerScale));
        monthLabelPaint.setTextSize(baseMonthTextSizePx * headerScale);
        dayNumberPaint.setTextSize(Math.max(minDayNumberTextSizePx, cellSizePx * 0.48f));
    }

    private void syncAttachedAxes() {
        for (WeekdayAxisView axis : attachedAxes) {
            axis.syncWithHeatmap();
        }
    }

    private void refreshDayNumberContrastColors() {
        for (int i = 0; i < statusColors.length; i++) {
            statusDayNumberColors[i] = contrastingTextColor(
                    statusColors[i], CONTRAST_LIGHT_TEXT, CONTRAST_DARK_TEXT
            );
        }
    }

    private void disallowParentIntercept(boolean disallow) {
        ViewParent parent = getParent();
        if (parent != null) {
            parent.requestDisallowInterceptTouchEvent(disallow);
        }
    }

    private float dimensionFloat(int unit, float value) {
        return TypedValue.applyDimension(unit, value, getResources().getDisplayMetrics());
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
        private final float baseTextSizePx;
        private final float baseAxisWidthPx;
        private int axisWidthPx;

        WeekdayAxisView(Context context, HeatmapView heatmap) {
            super(context);
            this.heatmap = heatmap;
            baseTextSizePx = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP, 10f, getResources().getDisplayMetrics()
            );
            baseAxisWidthPx = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 18f, getResources().getDisplayMetrics()
            );
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(context.getColor(R.color.color_text_secondary));
            updateTypography();
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void syncWithHeatmap() {
            updateTypography();
            requestLayout();
            invalidate();
        }

        private void updateTypography() {
            float zoom = heatmap.getZoomFactor();
            float textScale = Math.max(0.92f, Math.min(1.25f, 0.8f + 0.2f * zoom));
            paint.setTextSize(baseTextSizePx * textScale);
            axisWidthPx = Math.max(
                    Math.round(baseAxisWidthPx),
                    Math.round(baseAxisWidthPx * textScale)
            );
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
