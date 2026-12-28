package com.haqu.settings;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class UiFactory {
    public static final int COLOR_TEXT_PRIMARY = 0xFFF3F6FC;
    public static final int COLOR_TEXT_SECONDARY = 0xFF94A3B8;
    public static final int COLOR_ACCENT = 0xFF60A5FA;
    public static final int COLOR_ACCENT_STRONG = 0xFF3B82F6;
    public static final int COLOR_DIVIDER = 0x1AFFFFFF;

    public static int dp(Context ctx, int dp) {
        return Math.round(dp * ctx.getResources().getDisplayMetrics().density);
    }

    public static void attachFocusScale(View v, float scale) {
        v.setOnFocusChangeListener((view, hasFocus) -> {
            view.animate()
                    .scaleX(hasFocus ? scale : 1.0f)
                    .scaleY(hasFocus ? scale : 1.0f)
                    .setDuration(110)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        });
    }

    public static TextView createSectionHeader(Context ctx, String title) {
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextSize(12);
        tv.setTextColor(0xFF7FA6DC);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(ctx, 14);
        lp.bottomMargin = dp(ctx, 6);
        lp.leftMargin = dp(ctx, 4);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static View createQuickCard(Context ctx, int iconRes, int badgeColor, String title, String subtitle, Runnable onClick) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setFocusable(true);
        card.setClickable(true);
        card.setBackgroundResource(R.drawable.bg_quick_card);
        int pH = dp(ctx, 16);
        int pV = dp(ctx, 14);
        card.setPadding(pH, pV, pH, pV);

        FrameLayout iconWrap = new FrameLayout(ctx);
        int iconBox = dp(ctx, 42);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconBox, iconBox);
        iconLp.rightMargin = dp(ctx, 14);
        iconWrap.setLayoutParams(iconLp);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(badgeColor);
        iconWrap.setBackground(circle);

        ImageView iv = new ImageView(ctx);
        iv.setImageResource(iconRes);
        int ivSize = dp(ctx, 22);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(ivSize, ivSize, Gravity.CENTER);
        iv.setLayoutParams(ivLp);
        iconWrap.addView(iv);
        card.addView(iconWrap);

        LinearLayout texts = new LinearLayout(ctx);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(ctx);
        tvTitle.setText(title);
        tvTitle.setTextSize(15);
        tvTitle.setTextColor(COLOR_TEXT_PRIMARY);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(tvTitle);

        TextView tvSub = new TextView(ctx);
        tvSub.setText(subtitle);
        tvSub.setTextSize(11);
        tvSub.setTextColor(COLOR_TEXT_SECONDARY);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(ctx, 2);
        tvSub.setLayoutParams(subLp);
        texts.addView(tvSub);

        card.addView(texts);
        attachFocusScale(card, 1.025f);
        card.setOnClickListener(v -> onClick.run());
        return card;
    }

    public static class SwitchRow {
        public final LinearLayout root;
        private final FrameLayout track;
        private final View thumb;
        private boolean checked;

        public SwitchRow(Context ctx, String title, String subtitle, boolean initial, OnToggleListener listener) {
            this.checked = initial;
            root = buildBaseRow(ctx, title, subtitle);

            track = new FrameLayout(ctx);
            int w = dp(ctx, 44);
            int h = dp(ctx, 24);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(w, h);
            tLp.leftMargin = dp(ctx, 12);
            track.setLayoutParams(tLp);

            thumb = new View(ctx);
            int knob = dp(ctx, 18);
            FrameLayout.LayoutParams kLp = new FrameLayout.LayoutParams(knob, knob, Gravity.CENTER_VERTICAL);
            thumb.setLayoutParams(kLp);
            GradientDrawable knobBg = new GradientDrawable();
            knobBg.setShape(GradientDrawable.OVAL);
            knobBg.setColor(Color.WHITE);
            thumb.setBackground(knobBg);
            track.addView(thumb);

            root.addView(track);
            updateVisual(ctx);

            root.setOnClickListener(v -> {
                setChecked(ctx, !checked);
                if (listener != null) listener.onToggle(checked);
            });
        }

        public void setChecked(Context ctx, boolean val) {
            this.checked = val;
            updateVisual(ctx);
        }

        private void updateVisual(Context ctx) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(dp(ctx, 99));
            bg.setColor(checked ? COLOR_ACCENT_STRONG : 0x33FFFFFF);
            track.setBackground(bg);

            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) thumb.getLayoutParams();
            lp.leftMargin = checked ? dp(ctx, 23) : dp(ctx, 3);
            thumb.setLayoutParams(lp);
        }

        public interface OnToggleListener {
            void onToggle(boolean newValue);
        }
    }

    public static class ValueRow {
        public final LinearLayout root;
        public final TextView valueView;
        public final TextView subtitleView;

        public ValueRow(Context ctx, String title, String subtitle, String initialValue, Runnable onClick,
                        Runnable onLeft, Runnable onRight) {
            root = buildBaseRow(ctx, title, subtitle);
            subtitleView = (TextView) ((LinearLayout) root.getChildAt(0)).getChildAt(1);

            valueView = new TextView(ctx);
            valueView.setText(initialValue);
            valueView.setTextSize(13);
            valueView.setTextColor(0xFF93C5FD);
            valueView.setTypeface(Typeface.DEFAULT_BOLD);
            valueView.setPadding(dp(ctx, 10), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4));
            GradientDrawable pill = new GradientDrawable();
            pill.setShape(GradientDrawable.RECTANGLE);
            pill.setCornerRadius(dp(ctx, 10));
            pill.setColor(0x1E60A5FA);
            valueView.setBackground(pill);
            root.addView(valueView);

            root.setOnClickListener(v -> {
                if (onClick != null) onClick.run();
            });
            if (onLeft != null || onRight != null) {
                root.setOnKeyListener((v, keyCode, event) -> {
                    if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && onLeft != null) {
                        onLeft.run();
                        return true;
                    }
                    if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && onRight != null) {
                        onRight.run();
                        return true;
                    }
                    return false;
                });
            }
        }

        public void setValue(String text) {
            valueView.setText(text);
        }
    }

    public static class SliderRow {
        public final LinearLayout root;
        private final TextView valueText;
        private final View fillBar;
        private final FrameLayout barBg;
        private int min, max, step, value;
        private final String unit;

        public SliderRow(Context ctx, String title, String subtitle, int min, int max, int step, int initial,
                         String unit, OnChangeListener listener) {
            this.min = min;
            this.max = max;
            this.step = step;
            this.value = Math.max(min, Math.min(max, initial));
            this.unit = unit;

            root = buildBaseRow(ctx, title, subtitle);

            LinearLayout rightBox = new LinearLayout(ctx);
            rightBox.setOrientation(LinearLayout.HORIZONTAL);
            rightBox.setGravity(Gravity.CENTER_VERTICAL);

            TextView leftHint = new TextView(ctx);
            leftHint.setText("◀");
            leftHint.setTextSize(11);
            leftHint.setTextColor(0x8894A3B8);
            leftHint.setPadding(0, 0, dp(ctx, 8), 0);
            rightBox.addView(leftHint);

            barBg = new FrameLayout(ctx);
            int barW = dp(ctx, 130);
            int barH = dp(ctx, 6);
            barBg.setLayoutParams(new LinearLayout.LayoutParams(barW, barH));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(ctx, 4));
            bg.setColor(0x2BFFFFFF);
            barBg.setBackground(bg);

            fillBar = new View(ctx);
            GradientDrawable fg = new GradientDrawable();
            fg.setCornerRadius(dp(ctx, 4));
            fg.setColor(COLOR_ACCENT);
            fillBar.setBackground(fg);
            fillBar.setLayoutParams(new FrameLayout.LayoutParams(0, barH));
            barBg.addView(fillBar);
            rightBox.addView(barBg);

            TextView rightHint = new TextView(ctx);
            rightHint.setText("▶");
            rightHint.setTextSize(11);
            rightHint.setTextColor(0x8894A3B8);
            rightHint.setPadding(dp(ctx, 8), 0, dp(ctx, 10), 0);
            rightBox.addView(rightHint);

            valueText = new TextView(ctx);
            valueText.setTextSize(13);
            valueText.setTextColor(COLOR_TEXT_PRIMARY);
            valueText.setTypeface(Typeface.DEFAULT_BOLD);
            valueText.setMinWidth(dp(ctx, 44));
            valueText.setGravity(Gravity.END);
            rightBox.addView(valueText);

            root.addView(rightBox);
            updateVisual(ctx);

            root.setOnClickListener(v -> {
                int next = value + step;
                if (next > max) next = min;
                setValue(ctx, next);
                if (listener != null) listener.onChange(value);
            });
            root.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    int next = Math.max(min, value - step);
                    if (next != value) {
                        setValue(ctx, next);
                        if (listener != null) listener.onChange(value);
                    }
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    int next = Math.min(max, value + step);
                    if (next != value) {
                        setValue(ctx, next);
                        if (listener != null) listener.onChange(value);
                    }
                    return true;
                }
                return false;
            });
        }

        public void setValue(Context ctx, int val) {
            this.value = Math.max(min, Math.min(max, val));
            updateVisual(ctx);
        }

        private void updateVisual(Context ctx) {
            valueText.setText(value + unit);
            float ratio = (max > min) ? (float) (value - min) / (float) (max - min) : 0f;
            int barW = dp(ctx, 130);
            int fillW = Math.max(dp(ctx, 4), Math.round(barW * ratio));
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) fillBar.getLayoutParams();
            lp.width = fillW;
            fillBar.setLayoutParams(lp);
        }

        public interface OnChangeListener {
            void onChange(int newVal);
        }
    }

    public static LinearLayout buildBaseRow(Context ctx, String title, String subtitle) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackgroundResource(R.drawable.bg_row_item);
        int pH = dp(ctx, 16);
        int pV = dp(ctx, 12);
        row.setPadding(pH, pV, pH, pV);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.bottomMargin = dp(ctx, 8);
        row.setLayoutParams(rLp);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(ctx);
        tvTitle.setText(title);
        tvTitle.setTextSize(14);
        tvTitle.setTextColor(COLOR_TEXT_PRIMARY);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(tvTitle);

        TextView tvSub = new TextView(ctx);
        tvSub.setText(subtitle == null ? "" : subtitle);
        tvSub.setTextSize(11);
        tvSub.setTextColor(COLOR_TEXT_SECONDARY);
        if (subtitle == null || subtitle.isEmpty()) {
            tvSub.setVisibility(View.GONE);
        } else {
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(ctx, 2);
            tvSub.setLayoutParams(sLp);
        }
        textCol.addView(tvSub);

        row.addView(textCol);
        attachFocusScale(row, 1.012f);
        return row;
    }
}
