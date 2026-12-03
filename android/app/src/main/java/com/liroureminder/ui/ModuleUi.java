package com.liroureminder.ui;

import android.content.Context;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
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

    public static void applyInsets(View root, View content) {
        int side = dp(root.getContext(), 20);
        int top = dp(root.getContext(), 18);
        int bottom = dp(root.getContext(), 40);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int left;
            int topInset;
            int right;
            int bottomInset;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                Insets cutout = insets.getInsets(WindowInsets.Type.displayCutout());
                left = Math.max(bars.left, cutout.left);
                topInset = Math.max(bars.top, cutout.top);
                right = Math.max(bars.right, cutout.right);
                bottomInset = Math.max(bars.bottom, cutout.bottom);
            } else {
                left = insets.getSystemWindowInsetLeft();
                topInset = insets.getSystemWindowInsetTop();
                right = insets.getSystemWindowInsetRight();
                bottomInset = insets.getSystemWindowInsetBottom();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        left = Math.max(left, cutout.getSafeInsetLeft());
                        topInset = Math.max(topInset, cutout.getSafeInsetTop());
                        right = Math.max(right, cutout.getSafeInsetRight());
                        bottomInset = Math.max(bottomInset, cutout.getSafeInsetBottom());
                    }
                }
            }
            content.setPadding(side + left, top + topInset, side + right, bottom + bottomInset);
            return insets;
        });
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

    public static GradientDrawable rounded(Context context, int color, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, Math.round(radiusDp)));
        return drawable;
    }
}
