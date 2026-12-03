package com.liroureminder.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liroureminder.R;

public final class ModuleUi {
    private ModuleUi() {
    }

    public static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()
        ));
    }

    public static int[] extractSystemBarInsets(WindowInsets insets) {
        int left;
        int top;
        int right;
        int bottom;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            Insets cutout = insets.getInsets(WindowInsets.Type.displayCutout());
            left = Math.max(bars.left, cutout.left);
            top = Math.max(bars.top, cutout.top);
            right = Math.max(bars.right, cutout.right);
            bottom = Math.max(bars.bottom, cutout.bottom);
        } else {
            left = insets.getSystemWindowInsetLeft();
            top = insets.getSystemWindowInsetTop();
            right = insets.getSystemWindowInsetRight();
            bottom = insets.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                DisplayCutout cutout = insets.getDisplayCutout();
                if (cutout != null) {
                    left = Math.max(left, cutout.getSafeInsetLeft());
                    top = Math.max(top, cutout.getSafeInsetTop());
                    right = Math.max(right, cutout.getSafeInsetRight());
                    bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                }
            }
        }
        return new int[]{left, top, right, bottom};
    }

    /**
     * Aplica o inset inferior nas páginas internas (topo/laterais já são protegidos no shell).
     */
    public static void applyPageBottomInsets(View root, View scrollContent, int baseBottomDp) {
        int side = dp(root.getContext(), 20);
        int top = dp(root.getContext(), 18);
        int baseBottom = dp(root.getContext(), baseBottomDp);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int bottomInset = extractSystemBarInsets(insets)[3];
            scrollContent.setPadding(side, top, side, baseBottom + bottomInset);
            return insets;
        });
    }

    public static void applyInsets(View root, View content) {
        applyPageBottomInsets(root, content, 92);
    }

    public static void applyPageWithFabInsets(
            View root, View scrollContent, View fab, int baseScrollBottomDp, int baseFabMarginDp
    ) {
        int side = dp(root.getContext(), 20);
        int top = dp(root.getContext(), 18);
        int baseBottom = dp(root.getContext(), baseScrollBottomDp);
        int baseFabMargin = dp(root.getContext(), baseFabMarginDp);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int bottomInset = extractSystemBarInsets(insets)[3];
            scrollContent.setPadding(side, top, side, baseBottom + bottomInset);
            if (fab != null && fab.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) fab.getLayoutParams();
                params.bottomMargin = baseFabMargin + bottomInset;
                fab.setLayoutParams(params);
            }
            return insets;
        });
    }

    public static boolean areAnimationsEnabled(Context context) {
        return Settings.Global.getFloat(
                context.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ) > 0f;
    }

    public static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setElevation(dp(context, 1));
        int padding = dp(context, 16);
        card.setPadding(padding, padding, padding, padding);
        return card;
    }

    public static TextView text(Context context, int appearance, CharSequence value) {
        TextView view = new TextView(context);
        view.setTextAppearance(appearance);
        view.setText(value);
        return view;
    }

    public static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    public static LinearLayout.LayoutParams bottomMargin(Context context, int marginDp) {
        LinearLayout.LayoutParams params = matchWrap();
        params.bottomMargin = dp(context, marginDp);
        return params;
    }

    public static GradientDrawable rounded(Context context, int color, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, Math.round(radiusDp)));
        return drawable;
    }

    public static void styleChip(TextView chip, boolean selected) {
        Context context = chip.getContext();
        chip.setBackgroundResource(selected
                ? R.drawable.bg_chip_selected
                : R.drawable.bg_chip_unselected);
        chip.setTextColor(context.getColor(selected
                ? R.color.color_chip_selected_text
                : R.color.color_chip_unselected_text));
        chip.setSelected(selected);
    }

    public static TextView createChip(Context context, CharSequence label, boolean selected) {
        TextView chip = new TextView(context);
        chip.setText(label);
        chip.setAllCaps(false);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setGravity(Gravity.CENTER);
        chip.setSingleLine(true);
        chip.setMinHeight(dp(context, 44));
        chip.setMinimumWidth(dp(context, 48));
        chip.setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10));
        chip.setClickable(true);
        chip.setFocusable(true);
        styleChip(chip, selected);
        return chip;
    }

    public static TextView createBadge(
            Context context, CharSequence label, int bgColorRes, int textColorRes
    ) {
        TextView badge = new TextView(context);
        badge.setText(label);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 999));
        bg.setColor(context.getColor(bgColorRes));
        badge.setBackground(bg);
        badge.setTextColor(context.getColor(textColorRes));
        return badge;
    }

    public static View createCardActionPill(
            Context context, int iconRes, CharSequence label, boolean danger
    ) {
        LinearLayout pill = new LinearLayout(context);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER);
        pill.setBackgroundResource(danger ? R.drawable.bg_pill_danger : R.drawable.bg_pill_subtle);
        pill.setClickable(true);
        pill.setFocusable(true);
        pill.setMinimumHeight(dp(context, 44));
        pill.setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8));

        int tint = context.getColor(danger ? R.color.color_danger : R.color.color_pill_text);
        if (iconRes != 0) {
            ImageView icon = new ImageView(context);
            icon.setImageResource(iconRes);
            icon.setColorFilter(tint);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            int iconSize = dp(context, 16);
            pill.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));
        }

        TextView text = new TextView(context);
        text.setText(label);
        text.setAllCaps(false);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextColor(tint);
        text.setSingleLine(true);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        if (iconRes != 0) {
            textParams.setMarginStart(dp(context, 5));
        }
        pill.addView(text, textParams);
        return pill;
    }

    public static View createPrimaryActionPill(
            Context context, int iconRes, CharSequence label
    ) {
        LinearLayout pill = new LinearLayout(context);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER);
        pill.setBackgroundResource(R.drawable.bg_hero_btn_orange);
        pill.setClickable(true);
        pill.setFocusable(true);
        pill.setMinimumHeight(dp(context, 44));
        pill.setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8));

        int tint = context.getColor(R.color.hero_on_orange);
        if (iconRes != 0) {
            ImageView icon = new ImageView(context);
            icon.setImageResource(iconRes);
            icon.setColorFilter(tint);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            int iconSize = dp(context, 16);
            pill.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));
        }

        TextView text = new TextView(context);
        text.setText(label);
        text.setAllCaps(false);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextColor(tint);
        text.setSingleLine(true);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        if (iconRes != 0) {
            textParams.setMarginStart(dp(context, 5));
        }
        pill.addView(text, textParams);
        return pill;
    }

    public static LinearLayout createDialogShell(
            Context context, CharSequence titleText, CharSequence messageText
    ) {
        LinearLayout outer = new LinearLayout(context);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundResource(R.drawable.bg_dialog);
        int pad = dp(context, 20);
        outer.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(context);
        title.setText(titleText);
        title.setTextColor(context.getColor(R.color.color_text_primary));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        outer.addView(title, matchWrap());

        if (messageText != null) {
            TextView message = new TextView(context);
            message.setText(messageText);
            message.setTextAppearance(R.style.TextAppearance_Lirou_Secondary);
            LinearLayout.LayoutParams msgParams = matchWrap();
            msgParams.topMargin = dp(context, 8);
            outer.addView(message, msgParams);
        }
        return outer;
    }

    public static TextView addFormLabel(LinearLayout form, int textRes) {
        Context context = form.getContext();
        TextView label = new TextView(context);
        label.setText(textRes);
        label.setTextColor(context.getColor(R.color.color_text_secondary));
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        form.addView(label, bottomMargin(context, 6));
        return label;
    }

    public static EditText addFormInput(
            LinearLayout form, int labelRes, int hintRes, int inputType
    ) {
        Context context = form.getContext();
        addFormLabel(form, labelRes);
        EditText input = new EditText(context);
        input.setId(View.generateViewId());
        if (hintRes != 0) {
            input.setHint(hintRes);
        }
        input.setHintTextColor(context.getColor(R.color.color_text_secondary));
        input.setTextColor(context.getColor(R.color.color_text_primary));
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        input.setInputType(inputType);
        input.setSingleLine((inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0);
        input.setBackgroundResource(R.drawable.bg_input);
        input.setMinHeight(dp(context, 48));
        input.setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12));
        form.addView(input, bottomMargin(context, 12));
        return input;
    }

    public static TextView createPickerField(Context context) {
        TextView view = new TextView(context);
        view.setBackgroundResource(R.drawable.bg_input);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(context.getColor(R.color.color_text_primary));
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setMinHeight(dp(context, 48));
        view.setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    public static TextView createDialogActionButton(
            Context context, CharSequence text, boolean primary
    ) {
        TextView button = new TextView(context);
        button.setText(text);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setMinHeight(dp(context, 48));
        button.setClickable(true);
        button.setFocusable(true);
        if (primary) {
            button.setBackgroundResource(R.drawable.bg_hero_btn_orange);
            button.setTextColor(context.getColor(R.color.hero_on_orange));
        } else {
            button.setBackgroundResource(R.drawable.bg_pill_subtle);
            button.setTextColor(context.getColor(R.color.color_pill_text));
        }
        return button;
    }

    public static void styleDialogWindow(AlertDialog dialog) {
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
        }
    }

    public static void showConfirmDeleteDialog(
            Activity activity, String itemTitle, Runnable onConfirm
    ) {
        LinearLayout outer = createDialogShell(
                activity,
                activity.getString(R.string.delete_item_title),
                activity.getString(R.string.delete_item_message, itemTitle)
        );
        AlertDialog dialog = new AlertDialog.Builder(activity).setView(outer).create();
        styleDialogWindow(dialog);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = matchWrap();
        rowParams.topMargin = dp(activity, 18);

        TextView cancelBtn = createDialogActionButton(
                activity, activity.getString(R.string.cancel), false
        );
        cancelBtn.setOnClickListener(v -> dialog.dismiss());

        TextView deleteBtn = new TextView(activity);
        deleteBtn.setText(R.string.delete);
        deleteBtn.setAllCaps(false);
        deleteBtn.setGravity(Gravity.CENTER);
        deleteBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        deleteBtn.setTypeface(Typeface.DEFAULT_BOLD);
        deleteBtn.setMinHeight(dp(activity, 48));
        deleteBtn.setBackgroundResource(R.drawable.bg_pill_danger);
        deleteBtn.setTextColor(activity.getColor(R.color.color_danger));
        deleteBtn.setClickable(true);
        deleteBtn.setFocusable(true);
        deleteBtn.setOnClickListener(v -> {
            dialog.dismiss();
            onConfirm.run();
        });

        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, dp(activity, 48), 1f);
        p1.setMarginEnd(dp(activity, 6));
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, dp(activity, 48), 1f);
        p2.setMarginStart(dp(activity, 6));
        row.addView(cancelBtn, p1);
        row.addView(deleteBtn, p2);
        outer.addView(row, rowParams);
        dialog.show();
    }
}
