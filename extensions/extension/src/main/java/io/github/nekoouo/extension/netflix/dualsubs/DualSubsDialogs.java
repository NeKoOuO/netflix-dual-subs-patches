package io.github.nekoouo.extension.netflix.dualsubs;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * AlertDialog builders for track selection and overlay settings using a device-default
 * dialog theme safe inside Netflix's fullscreen landscape player.
 */
final class DualSubsDialogs {
    private static final String TAG = "NetflixDualSubs";

    interface TrackPickerListener {
        void onDisable();
        void onSelect(TrackSelector.TrackInfo track);
        void onStyleChanged();
    }

    private DualSubsDialogs() {}

    static void showTrackPicker(
            final Context ctx,
            final List<TrackSelector.TrackInfo> tracks,
            final DualSubsPrefs prefs,
            final String activeTrackId,
            final TrackPickerListener listener) {
        CharSequence[] items = new CharSequence[tracks.size() + 1];
        items[0] = "OFF (關閉副字幕)";
        int checked = 0;
        boolean enabled = prefs != null && prefs.isEnabled();
        for (int i = 0; i < tracks.size(); i++) {
            TrackSelector.TrackInfo t = tracks.get(i);
            items[i + 1] = t.displayLabel();
            if (enabled && t.newTrackId.equals(activeTrackId)) {
                checked = i + 1;
            }
        }
        try {
            new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Dual Official Subtitles")
                    .setSingleChoiceItems(items, checked, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            dialog.dismiss();
                            if (which == 0) {
                                listener.onDisable();
                            } else {
                                listener.onSelect(tracks.get(which - 1));
                            }
                        }
                    })
                    .setNeutralButton("設定", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            dialog.dismiss();
                            showSettings(ctx, prefs, listener);
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
        } catch (Throwable t) {
            Log.w(TAG, "showTrackPicker failed: " + t.getMessage());
        }
    }

    static void showSettings(final Context ctx, final DualSubsPrefs prefs, final TrackPickerListener listener) {
        if (prefs == null) {
            return;
        }
        LinearLayout layout = new LinearLayout(ctx);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(ctx, 16);
        layout.setPadding(pad, pad, pad, pad);

        final TextView posBtn = makeOption(ctx, "位置: " + positionLabel(prefs.getPositionMode()));
        posBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int next = prefs.getPositionMode() == DualSubsPrefs.POS_TOP
                        ? DualSubsPrefs.POS_BOTTOM_ABOVE_PRIMARY
                        : DualSubsPrefs.POS_TOP;
                prefs.setPositionMode(next);
                posBtn.setText("位置: " + positionLabel(next));
                listener.onStyleChanged();
            }
        });
        layout.addView(posBtn);

        final TextView sizeBtn = makeOption(ctx, "字體大小: " + sizeLabel(prefs.getTextSizeSp()));
        sizeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int cur = prefs.getTextSizeSp();
                int next = cur == DualSubsPrefs.SIZE_SMALL_SP
                        ? DualSubsPrefs.SIZE_MEDIUM_SP
                        : (cur == DualSubsPrefs.SIZE_MEDIUM_SP ? DualSubsPrefs.SIZE_LARGE_SP : DualSubsPrefs.SIZE_SMALL_SP);
                prefs.setTextSizeSp(next);
                sizeBtn.setText("字體大小: " + sizeLabel(next));
                listener.onStyleChanged();
            }
        });
        layout.addView(sizeBtn);

        final TextView offsetLabel = makeOption(ctx, "時間微調: " + formatOffset(prefs.getOffsetMs()));
        LinearLayout offsetRow = new LinearLayout(ctx);
        offsetRow.setOrientation(LinearLayout.HORIZONTAL);
        offsetRow.setGravity(Gravity.CENTER);
        offsetRow.addView(makeOffsetButton(ctx, "-250ms", -DualSubsPrefs.OFFSET_STEP_MS, false, prefs, offsetLabel));
        offsetRow.addView(makeOffsetButton(ctx, "0ms", 0L, true, prefs, offsetLabel));
        offsetRow.addView(makeOffsetButton(ctx, "+250ms", DualSubsPrefs.OFFSET_STEP_MS, false, prefs, offsetLabel));
        layout.addView(offsetLabel);
        layout.addView(offsetRow);

        try {
            new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Dual Subtitles 設定")
                    .setView(layout)
                    .setPositiveButton("完成", null)
                    .show();
        } catch (Throwable t) {
            Log.w(TAG, "showSettings failed: " + t.getMessage());
        }
    }

    private static TextView makeOffsetButton(
            Context ctx,
            String label,
            final long deltaOrZero,
            final boolean reset,
            final DualSubsPrefs prefs,
            final TextView offsetLabel) {
        TextView btn = new TextView(ctx);
        btn.setText(label);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        int ph = dp(ctx, 14);
        int pv = dp(ctx, 8);
        btn.setPadding(ph, pv, ph, pv);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                long next = reset ? 0L : (prefs.getOffsetMs() + deltaOrZero);
                prefs.setOffsetMs(next);
                offsetLabel.setText("時間微調: " + formatOffset(next));
            }
        });
        return btn;
    }

    private static TextView makeOption(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        int p = dp(ctx, 10);
        tv.setPadding(p, p, p, p);
        return tv;
    }

    private static String positionLabel(int mode) {
        return mode == DualSubsPrefs.POS_TOP ? "頂部" : "底部主字幕上方";
    }

    private static String sizeLabel(int sp) {
        if (sp == DualSubsPrefs.SIZE_SMALL_SP) {
            return "小 (14sp)";
        }
        if (sp == DualSubsPrefs.SIZE_LARGE_SP) {
            return "大 (22sp)";
        }
        return "中 (18sp)";
    }

    private static String formatOffset(long offsetMs) {
        return (offsetMs >= 0 ? "+" : "") + offsetMs + "ms";
    }

    static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }
}
