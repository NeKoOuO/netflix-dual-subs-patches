/*
 * [INPUT]: 播放器與影片容器、裁切比例及安全邊距
 * [OUTPUT]: 黑邊內的副字幕頂距
 * [POS]: DualSubsOverlayViews 的影片邊界計算
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
package io.github.nekoouo.extension.netflix.dualsubs;

import android.content.Context;
import android.view.View;

import static io.github.nekoouo.extension.netflix.dualsubs.DualSubsDialogs.dp;
import static io.github.nekoouo.extension.netflix.dualsubs.ReflectionHelper.readObjectField;

final class LetterboxGeometry {
    private static final int ZOOM = 4;
    static final int NO_SPACE = -1;

    private LetterboxGeometry() {}

    static int topMargin(View host, View video, int[] safe, int height, int mode) {
        if (video == null || height <= 0 || host.getWidth() <= 0 || mode == DualSubsPrefs.POS_BOTTOM_ABOVE_PRIMARY) {
            return NO_SPACE;
        }
        Object scale = readObjectField(video, DualSubsConfig.videoMode());
        Object ratio = readObjectField(video, DualSubsConfig.videoRatio());
        if (!(scale instanceof Integer) || (int) scale == ZOOM || !(ratio instanceof Float) || (float) ratio <= 0) {
            return NO_SPACE;
        }
        int videoTop = Math.max(0, (int) ((host.getHeight() - host.getWidth() / (float) ratio) / 2f));
        int videoBottom = host.getHeight() - videoTop;
        Context ctx = host.getContext();
        int threshold = Math.max(height + dp(ctx, 8), dp(ctx, 48));
        int safeBottom = host.getHeight() - safe[3];
        if (mode == DualSubsPrefs.POS_BOTTOM_BELOW_PRIMARY && safeBottom - videoBottom >= threshold) {
            return Math.min(videoBottom + dp(ctx, 6), safeBottom - height - dp(ctx, 4));
        }
        if (mode == DualSubsPrefs.POS_TOP && videoTop - safe[1] >= threshold) {
            return Math.max(safe[1] + dp(ctx, 4), videoTop - height - dp(ctx, 6));
        }
        return NO_SPACE;
    }
}
