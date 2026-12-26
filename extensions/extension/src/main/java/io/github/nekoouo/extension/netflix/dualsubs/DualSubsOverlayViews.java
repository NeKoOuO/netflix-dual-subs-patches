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

/**
 * Creates, styles, positions (with WindowInsets / DisplayCutout avoidance),
 * and animates the independent secondary subtitle TextView and capsule button.
 */
final class DualSubsOverlayViews {
    private static final String TAG_SUBTITLE_VIEW = "neko_dual_subs_text";
    private static final String TAG_CAPSULE_VIEW = "neko_dual_subs_capsule";
    private static final int CAPSULE_TOP_OFFSET_DP = 12;
    private static final int CAPSULE_END_OFFSET_DP = 16;
    private static final int SUB_TOP_MIN_OFFSET_DP = 56;
    private static final int SUB_CAPSULE_GAP_DP = 8;
    private static final int SUB_SIDE_MARGIN_DP = 24;
    private static final int SUB_BOTTOM_MARGIN_DP = 84;

    private TextView subtitleView;
    private TextView capsuleView;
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

    void ensureAttached(FrameLayout host, View.OnClickListener onCapsuleClick, DualSubsPrefs prefs) {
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
            bg.setColor(0xAA000000);
            bg.setCornerRadius(DualSubsDialogs.dp(ctx, 6));
            tv.setBackground(bg);
            tv.setVisibility(View.GONE);
            host.addView(tv, createSubtitleLayoutParams(host, prefs));
            subtitleView = tv;
        }

        View existingCap = host.findViewWithTag(TAG_CAPSULE_VIEW);
        if (existingCap instanceof TextView) {
            capsuleView = (TextView) existingCap;
        } else {
            TextView cap = new TextView(ctx);
            cap.setTag(TAG_CAPSULE_VIEW);
            cap.setTextColor(Color.WHITE);
            cap.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            cap.setTypeface(Typeface.DEFAULT_BOLD);
            cap.setGravity(Gravity.CENTER);
            int padH = DualSubsDialogs.dp(ctx, 10);
            int padV = DualSubsDialogs.dp(ctx, 5);
            cap.setPadding(padH, padV, padH, padV);
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(0xB3000000);
            pill.setStroke(DualSubsDialogs.dp(ctx, 1), 0x66FFFFFF);
            pill.setCornerRadius(DualSubsDialogs.dp(ctx, 16));
            cap.setBackground(pill);
            cap.setVisibility(View.GONE);
            host.addView(cap, createCapsuleLayoutParams(host));
            capsuleView = cap;
        }
        capsuleView.setOnClickListener(onCapsuleClick);
        applyStyle(host, prefs);
    }

    boolean isReady() {
        return subtitleView != null && capsuleView != null;
    }

    void detach() {
        if (attachedHost != null) {
            attachedHost.removeOnLayoutChangeListener(hostLayoutListener);
            View sub = attachedHost.findViewWithTag(TAG_SUBTITLE_VIEW);
            if (sub != null) {
                attachedHost.removeView(sub);
            }
            View cap = attachedHost.findViewWithTag(TAG_CAPSULE_VIEW);
            if (cap != null) {
                attachedHost.removeView(cap);
            }
            attachedHost = null;
        }
        subtitleView = null;
        capsuleView = null;
        lastRenderedText = "";
        lastInsetsKey = Integer.MIN_VALUE;
    }

    void applyStyle(FrameLayout host, DualSubsPrefs prefs) {
        if (host == null || prefs == null) {
            return;
        }
        if (subtitleView != null) {
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, prefs.getTextSizeSp());
            subtitleView.setLayoutParams(createSubtitleLayoutParams(host, prefs));
        }
        if (capsuleView != null) {
            capsuleView.setLayoutParams(createCapsuleLayoutParams(host));
        }
        lastInsetsKey = computeInsetsKey(host);
    }

    void updateCapsuleLabel(boolean enabled, String activeTrackCode) {
        if (capsuleView == null) {
            return;
        }
        if (!enabled || activeTrackCode == null || activeTrackCode.isEmpty()) {
            capsuleView.setText("2nd: OFF");
        } else {
            capsuleView.setText("2nd: " + activeTrackCode);
        }
    }

    void showCapsule() {
        if (capsuleView == null) {
            return;
        }
        capsuleView.animate().cancel();
        capsuleView.setVisibility(View.VISIBLE);
        capsuleView.animate().alpha(1f).setDuration(180L).start();
    }

    void hideCapsuleImmediate() {
        if (capsuleView != null) {
            capsuleView.animate().cancel();
            capsuleView.setVisibility(View.GONE);
        }
    }

    void fadeOutCapsule() {
        final TextView cap = capsuleView;
        if (cap == null) {
            return;
        }
        cap.animate().cancel();
        cap.animate().alpha(0f).setDuration(300L).withEndAction(new Runnable() {
            @Override
            public void run() {
                if (capsuleView == cap && cap.getAlpha() == 0f) {
                    cap.setVisibility(View.GONE);
                }
            }
        }).start();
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

    void bindPrefs(DualSubsPrefs prefs) {
        this.lastPrefs = prefs;
    }

    private void refreshMarginsIfChanged(FrameLayout host) {
        int key = computeInsetsKey(host);
        if (key == lastInsetsKey || lastPrefs == null) {
            return;
        }
        lastInsetsKey = key;
        if (capsuleView != null) {
            capsuleView.setLayoutParams(createCapsuleLayoutParams(host));
        }
        if (subtitleView != null) {
            subtitleView.setLayoutParams(createSubtitleLayoutParams(host, lastPrefs));
        }
    }

    private FrameLayout.LayoutParams createCapsuleLayoutParams(FrameLayout host) {
        Context ctx = host.getContext();
        int[] insets = readSafeInsets(host);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        lp.topMargin = insets[1] + DualSubsDialogs.dp(ctx, CAPSULE_TOP_OFFSET_DP);
        lp.rightMargin = insets[2] + DualSubsDialogs.dp(ctx, CAPSULE_END_OFFSET_DP);
        return lp;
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
            // Keep POS_TOP strictly below the top-right capsule button so long cues never collide.
            int minOffset = DualSubsDialogs.dp(ctx, SUB_TOP_MIN_OFFSET_DP);
            int measuredCapHeight = capsuleView != null ? capsuleView.getHeight() : 0;
            int belowCapsule = measuredCapHeight > 0
                    ? DualSubsDialogs.dp(ctx, CAPSULE_TOP_OFFSET_DP) + measuredCapHeight + DualSubsDialogs.dp(ctx, SUB_CAPSULE_GAP_DP)
                    : minOffset;
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.topMargin = insets[1] + Math.max(minOffset, belowCapsule);
        }
        return lp;
    }

    private int computeInsetsKey(FrameLayout host) {
        int[] i = readSafeInsets(host);
        int capH = capsuleView != null ? capsuleView.getHeight() : 0;
        int hash = i[0];
        hash = 31 * hash + i[1];
        hash = 31 * hash + i[2];
        hash = 31 * hash + i[3];
        return 31 * hash + capH;
    }

    /**
     * Returns [left, top, right, bottom] safe insets combining system bars and API 28+ display cutout.
     */
    @SuppressWarnings("deprecation")
    private static int[] readSafeInsets(View host) {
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
