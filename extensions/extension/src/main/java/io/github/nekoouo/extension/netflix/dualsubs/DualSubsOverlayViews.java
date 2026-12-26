/*
 * [INPUT]: LetterboxGeometry、SubtitleLine、影片容器與字幕偏好
 * [OUTPUT]: 字幕 TextView、安全邊距與原廠字幕預留空間
 * [POS]: 播放器的副字幕繪製層
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
package io.github.nekoouo.extension.netflix.dualsubs;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextPaint;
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

    private static final int BOTTOM_GAP_DP = 4;
    private FrameLayout primaryLayer;
    private View primaryRenderer;
    private int originalBottomMargin;
    private TextView subtitleView;
    private FrameLayout attachedHost;
    private String lastRenderedText = "";
    private View videoContainer;
    private DualSubsPrefs lastPrefs;
    private final TextPaint measurePaint = new TextPaint();
    private final Runnable remeasure = () -> {
        if (attachedHost != null) attachedHost.requestLayout();
    };

    private final View.OnLayoutChangeListener hostLayoutListener = new View.OnLayoutChangeListener() {
        @Override
        public void onLayoutChange(
                View v, int left, int top, int right, int bottom,
                int oldLeft, int oldTop, int oldRight, int oldBottom) {
            updateLayout();
        }
    };

    void ensureAttached(FrameLayout host, DualSubsPrefs prefs) {
        if (attachedHost != host) {
            detach();
            attachedHost = host;
            host.addOnLayoutChangeListener(hostLayoutListener);
            Object video = ReflectionHelper.readObjectField(host, DualSubsConfig.videoContainer());
            if (video instanceof View) {
                videoContainer = (View) video;
                videoContainer.addOnLayoutChangeListener(hostLayoutListener);
            }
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

        Object layer = ReflectionHelper.readObjectField(host, DualSubsConfig.pvvSubtitleLayer());
        if (layer instanceof FrameLayout && ((FrameLayout) layer).getParent() == host) {
            primaryLayer = (FrameLayout) layer;
            primaryLayer.addOnLayoutChangeListener(hostLayoutListener);
        }
        subtitleView.addOnLayoutChangeListener(hostLayoutListener);
        applyStyle(host, prefs);
    }

    boolean isReady() {
        return subtitleView != null;
    }

    // klN measures itself against the video aspect ratio. Reserve space inside that layer
    // on the MATCH_PARENT renderer, leaving video size and Netflix's own padding intact.
    private void reserveBelowPrimary() {
        if (primaryLayer == null) {
            return;
        }
        boolean below = lastPrefs != null && lastPrefs.getPositionMode() == DualSubsPrefs.POS_BOTTOM_BELOW_PRIMARY;
        FrameLayout.LayoutParams position = (FrameLayout.LayoutParams) subtitleView.getLayoutParams();
        if (!below || (position.gravity & Gravity.VERTICAL_GRAVITY_MASK) != Gravity.BOTTOM ||
                subtitleView.getVisibility() != View.VISIBLE || subtitleView.getHeight() == 0) {
            restorePrimary();
            return;
        }
        View renderer = primaryLayer.getChildAt(0);
        if (renderer == null || !(renderer.getLayoutParams() instanceof FrameLayout.LayoutParams)) {
            return;
        }
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) renderer.getLayoutParams();
        if (renderer != primaryRenderer) {
            restorePrimary();
            primaryRenderer = renderer;
            originalBottomMargin = params.bottomMargin;
        }
        int gap = DualSubsDialogs.dp(attachedHost.getContext(), BOTTOM_GAP_DP);
        int availableBottom = primaryLayer.getBottom() - primaryLayer.getPaddingBottom();
        int margin = Math.max(originalBottomMargin, availableBottom - subtitleView.getTop() + gap);
        if (params.bottomMargin != margin) {
            params.bottomMargin = margin;
            renderer.setLayoutParams(params);
        }
    }

    private void restorePrimary() {
        if (primaryRenderer == null) {
            return;
        }
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) primaryRenderer.getLayoutParams();
        params.bottomMargin = originalBottomMargin;
        primaryRenderer.setLayoutParams(params);
        primaryRenderer = null;
    }

    void detach() {
        restorePrimary();
        if (videoContainer != null) {
            videoContainer.removeOnLayoutChangeListener(hostLayoutListener);
            videoContainer = null;
        }
        if (primaryLayer != null) {
            primaryLayer.removeOnLayoutChangeListener(hostLayoutListener);
            primaryLayer = null;
        }
        if (subtitleView != null) {
            subtitleView.removeOnLayoutChangeListener(hostLayoutListener);
        }
        if (attachedHost != null) {
            attachedHost.removeCallbacks(remeasure);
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
    }

    void applyStyle(FrameLayout host, DualSubsPrefs prefs) {
        if (host == null || prefs == null) {
            return;
        }
        if (subtitleView != null) {
            subtitleView.getBackground().setAlpha(prefs.getOpacity() * 255 / 100);
        }
        lastPrefs = prefs;
        updateLayout();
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
            restorePrimary();
            subtitleView.setVisibility(View.GONE);
            subtitleView.setText("");
        } else {
            subtitleView.setText(SubtitleLine.flatten(safe));
            subtitleView.setVisibility(View.VISIBLE);
            updateLayout();
        }
    }

    private void updateLayout() {
        if (subtitleView == null || attachedHost == null || lastPrefs == null) return;
        FrameLayout.LayoutParams next = createSubtitleLayoutParams(attachedHost, lastPrefs);
        FrameLayout.LayoutParams old = (FrameLayout.LayoutParams) subtitleView.getLayoutParams();
        if (old.gravity != next.gravity || old.topMargin != next.topMargin || old.bottomMargin != next.bottomMargin ||
                old.leftMargin != next.leftMargin || old.rightMargin != next.rightMargin) {
            subtitleView.setLayoutParams(next);
            // A child layout callback may run after FrameLayout has already placed it.
            if (attachedHost.isInLayout()) {
                attachedHost.removeCallbacks(remeasure);
                attachedHost.post(remeasure);
            }
        }
        int available = attachedHost.getWidth() - attachedHost.getPaddingLeft() - attachedHost.getPaddingRight()
                - next.leftMargin - next.rightMargin - subtitleView.getPaddingLeft() - subtitleView.getPaddingRight();
        float base = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, lastPrefs.getTextSizeSp(),
                subtitleView.getResources().getDisplayMetrics());
        measurePaint.set(subtitleView.getPaint());
        measurePaint.setTextSize(base);
        float scale = available > 0 ? SubtitleLine.scale(measurePaint, subtitleView.getText().toString(), available) : 1f;
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_PX, base * scale);
        reserveBelowPrimary();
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
        int height = subtitleView == null ? 0 : subtitleView.getMeasuredHeight();
        int margin = LetterboxGeometry.topMargin(host, videoContainer, insets, height, mode);
        if (margin != LetterboxGeometry.NO_SPACE) {
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.topMargin = margin;
        } else if (mode == DualSubsPrefs.POS_BOTTOM_BELOW_PRIMARY) {
            lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            lp.bottomMargin = insets[3] + DualSubsDialogs.dp(ctx, BOTTOM_GAP_DP);
        } else if (mode == DualSubsPrefs.POS_BOTTOM_ABOVE_PRIMARY) {
            lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            lp.bottomMargin = insets[3] + DualSubsDialogs.dp(ctx, SUB_BOTTOM_MARGIN_DP);
        } else {
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.topMargin = insets[1] + DualSubsDialogs.dp(ctx, SUB_TOP_MARGIN_DP);
        }
        return lp;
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
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    return new int[]{safe.left, safe.top, safe.right,
                            Math.max(safe.bottom, insets.getInsets(WindowInsets.Type.mandatorySystemGestures()).bottom)};
                }
                left = Math.max(left, insets.getSystemWindowInsetLeft());
                top = Math.max(top, insets.getSystemWindowInsetTop());
                right = Math.max(right, insets.getSystemWindowInsetRight());
                bottom = Math.max(bottom, insets.getSystemWindowInsetBottom());
                if (Build.VERSION.SDK_INT >= 29) {
                    bottom = Math.max(bottom, insets.getMandatorySystemGestureInsets().bottom);
                }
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
