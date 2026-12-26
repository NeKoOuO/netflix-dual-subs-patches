/*
 * [INPUT]: 影片容器、樣式、底色透明度與時間軸文字
 * [OUTPUT]: 字幕 TextView 與安全邊距
 * [POS]: 播放器的副字幕繪製層
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
package io.github.nekoouo.extension.netflix.dualsubs;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.TextView;

final class DualSubsOverlayViews {
    private static final String TAG_SUBTITLE_VIEW = "neko_dual_subs_text";
    private static final int SUB_TOP_MARGIN_DP = 16;
    private static final int SUB_SIDE_MARGIN_DP = 24;
    private static final int SUB_BOTTOM_MARGIN_DP = 84;

    private TextView subtitleView;
    private FrameLayout attachedHost;
    private String lastRenderedText = "";
    private int lastInsetsKey = Integer.MIN_VALUE;

    private final View.OnLayoutChangeListener hostLayoutListener = new View.OnLayoutChangeListener() {
        @Override
        public void onLayoutChange(
                View v, int left, int top, int right, int bottom,
                int oldLeft, int oldTop, int oldRight, int oldBottom) {
            if (v instanceof FrameLayout) {
                refreshMarginsIfChanged((FrameLayout) v);
            }
        }
    };

    void ensureAttached(FrameLayout host, DualSubsPrefs prefs) {
        if (attachedHost != host) {
            detach();
            attachedHost = host;
            host.addOnLayoutChangeListener(hostLayoutListener);
        }
        Context ctx = host.getContext();

        View existingSub = host.findViewWithTag(TAG_SUBTITLE_VIEW);
        if (existingSub instanceof TextView) {
            subtitleView = (TextView) existingSub;
        } else {
            TextView tv = new TextView(ctx);
            tv.setTag(TAG_SUBTITLE_VIEW);
            tv.setClickable(false);
            tv.setFocusable(false);
            tv.setFocusableInTouchMode(false);
            tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tv.setGravity(Gravity.CENTER_HORIZONTAL);
            tv.setTextColor(Color.WHITE);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setShadowLayer(4f, 1f, 1f, Color.BLACK);
            tv.setLineSpacing(DualSubsDialogs.dp(ctx, 2), 1.0f);
            int padH = DualSubsDialogs.dp(ctx, 10);
            int padV = DualSubsDialogs.dp(ctx, 4);
            tv.setPadding(padH, padV, padH, padV);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.BLACK);
            bg.setCornerRadius(DualSubsDialogs.dp(ctx, 6));
            tv.setBackground(bg);
            tv.setVisibility(View.GONE);
            host.addView(tv, createSubtitleLayoutParams(host, prefs));
            subtitleView = tv;
        }

        applyStyle(host, prefs);
    }

    boolean isReady() {
        return subtitleView != null;
    }

    void detach() {
        if (attachedHost != null) {
            attachedHost.removeOnLayoutChangeListener(hostLayoutListener);
            View sub = attachedHost.findViewWithTag(TAG_SUBTITLE_VIEW);
            if (sub != null) {
                attachedHost.removeView(sub);
            }
            attachedHost = null;
        }
        subtitleView = null;
        lastPrefs = null;
        lastRenderedText = "";
        lastInsetsKey = Integer.MIN_VALUE;
    }

    void applyStyle(FrameLayout host, DualSubsPrefs prefs) {
        if (host == null || prefs == null) {
            return;
        }
        if (subtitleView != null) {
            subtitleView.getBackground().setAlpha(prefs.getOpacity() * 255 / 100);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, prefs.getTextSizeSp());
            subtitleView.setLayoutParams(createSubtitleLayoutParams(host, prefs));
        }
        lastPrefs = prefs;
        lastInsetsKey = computeInsetsKey(host);
    }

    void renderText(String text) {
        String safe = text == null ? "" : text;
        if (safe.equals(lastRenderedText)) {
            return;
        }
        lastRenderedText = safe;
        if (subtitleView == null) {
            return;
        }
        if (safe.isEmpty()) {
            subtitleView.setVisibility(View.GONE);
            subtitleView.setText("");
        } else {
            subtitleView.setText(safe);
            subtitleView.setVisibility(View.VISIBLE);
        }
    }

    private DualSubsPrefs lastPrefs;

    private void refreshMarginsIfChanged(FrameLayout host) {
        int key = computeInsetsKey(host);
        if (key == lastInsetsKey || lastPrefs == null) {
            return;
        }
        lastInsetsKey = key;
        if (subtitleView != null) {
            subtitleView.setLayoutParams(createSubtitleLayoutParams(host, lastPrefs));
        }
    }

    private FrameLayout.LayoutParams createSubtitleLayoutParams(FrameLayout host, DualSubsPrefs prefs) {
        Context ctx = host.getContext();
        int[] insets = readSafeInsets(host);
        int mode = prefs != null ? prefs.getPositionMode() : DualSubsPrefs.POS_TOP;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = insets[0] + DualSubsDialogs.dp(ctx, SUB_SIDE_MARGIN_DP);
        lp.rightMargin = insets[2] + DualSubsDialogs.dp(ctx, SUB_SIDE_MARGIN_DP);
        if (mode == DualSubsPrefs.POS_BOTTOM_ABOVE_PRIMARY) {
            lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            lp.bottomMargin = insets[3] + DualSubsDialogs.dp(ctx, SUB_BOTTOM_MARGIN_DP);
        } else {
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.topMargin = insets[1] + DualSubsDialogs.dp(ctx, SUB_TOP_MARGIN_DP);
        }
        return lp;
    }

    private int computeInsetsKey(FrameLayout host) {
        int[] i = readSafeInsets(host);
        int hash = i[0];
        hash = 31 * hash + i[1];
        hash = 31 * hash + i[2];
        return 31 * hash + i[3];
    }

    /**
     * Returns [left, top, right, bottom] safe insets combining system bars and API 28+ display cutout.
     */
    @SuppressWarnings("deprecation")
    static int[] readSafeInsets(View host) {
        int left = 0;
        int top = 0;
        int right = 0;
        int bottom = 0;
        if (host == null) {
            return new int[]{0, 0, 0, 0};
        }
        try {
            WindowInsets insets = host.getRootWindowInsets();
            if (insets != null) {
                left = Math.max(left, insets.getSystemWindowInsetLeft());
                top = Math.max(top, insets.getSystemWindowInsetTop());
                right = Math.max(right, insets.getSystemWindowInsetRight());
                bottom = Math.max(bottom, insets.getSystemWindowInsetBottom());
                if (Build.VERSION.SDK_INT >= 28) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        left = Math.max(left, cutout.getSafeInsetLeft());
                        top = Math.max(top, cutout.getSafeInsetTop());
                        right = Math.max(right, cutout.getSafeInsetRight());
                        bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return new int[]{left, top, right, bottom};
    }
}
