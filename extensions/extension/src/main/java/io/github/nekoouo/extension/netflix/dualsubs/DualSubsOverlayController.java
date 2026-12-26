package io.github.nekoouo.extension.netflix.dualsubs;

import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Coordinates lifecycle, polling, hydration, multi-CDN downloads, and track selection
 * for the fullscreen player's secondary subtitle overlay.
 */
final class DualSubsOverlayController {
    private static final long POLL_INTERVAL_MS = 120L;
    private static final long CAPSULE_HIDE_DELAY_MS = 4000L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final SubtitleDownloader downloader = new SubtitleDownloader();
    private final DualSubsOverlayViews views = new DualSubsOverlayViews();

    private WeakReference<FrameLayout> hostRef = new WeakReference<FrameLayout>(null);
    private WeakReference<Object> sessionRef = new WeakReference<Object>(null);
    private DualSubsPrefs prefs;

    private boolean polling = false;
    private long activePlayableId = -1L;
    private boolean autoLoadedForPlayable = false;
    private String activeTrackId = null;
    private String activeTrackCode = "";
    private SubtitleTimeline activeTimeline = SubtitleTimeline.EMPTY;
    private List<TrackSelector.TrackInfo> cachedTracks = new ArrayList<TrackSelector.TrackInfo>();

    private final View.OnClickListener capsuleClickListener = new View.OnClickListener() {
        @Override
        public void onClick(View v) {
            onControlsWoken();
            openTrackPicker();
        }
    };

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!polling) {
                return;
            }
            tick();
            if (polling) {
                mainHandler.postDelayed(this, POLL_INTERVAL_MS);
            }
        }
    };

    private final Runnable hideCapsuleRunnable = new Runnable() {
        @Override
        public void run() {
            views.fadeOutCapsule();
        }
    };

    void attach(FrameLayout host, Object session) {
        if (host == null) {
            release();
            return;
        }
        FrameLayout prevHost = hostRef.get();
        if (prevHost != host || !views.isReady()) {
            hostRef = new WeakReference<FrameLayout>(host);
            prefs = new DualSubsPrefs(host.getContext());
            views.bindPrefs(prefs);
            views.ensureAttached(host, capsuleClickListener, prefs);
        }

        Object prevSession = sessionRef.get();
        if (session == null) {
            stopSessionState();
            sessionRef = new WeakReference<Object>(null);
            return;
        }
        if (prevSession != session) {
            stopSessionState();
            sessionRef = new WeakReference<Object>(session);
        }

        views.bindPrefs(prefs);
        views.applyStyle(host, prefs);
        updateCapsuleLabel();
        onControlsWoken();
        startPolling();
    }

    void releaseIfHost(Object view) {
        FrameLayout current = hostRef.get();
        if (current == null || current != view) {
            return;
        }
        release();
    }

    void release() {
        stopSessionState();
        views.detach();
        hostRef = new WeakReference<FrameLayout>(null);
        sessionRef = new WeakReference<Object>(null);
    }

    void onControlsWoken() {
        if (!views.isReady() || sessionRef.get() == null) {
            return;
        }
        mainHandler.removeCallbacks(hideCapsuleRunnable);
        views.showCapsule();
        mainHandler.postDelayed(hideCapsuleRunnable, CAPSULE_HIDE_DELAY_MS);
    }

    private void stopSessionState() {
        polling = false;
        mainHandler.removeCallbacks(pollRunnable);
        mainHandler.removeCallbacks(hideCapsuleRunnable);
        downloader.cancelPending();
        activePlayableId = -1L;
        autoLoadedForPlayable = false;
        activeTrackId = null;
        activeTrackCode = "";
        activeTimeline = SubtitleTimeline.EMPTY;
        cachedTracks = new ArrayList<TrackSelector.TrackInfo>();
        views.renderText("");
        views.hideCapsuleImmediate();
    }

    private void startPolling() {
        if (!polling) {
            polling = true;
            mainHandler.removeCallbacks(pollRunnable);
            mainHandler.post(pollRunnable);
        }
    }

    private void tick() {
        FrameLayout host = hostRef.get();
        Object session = sessionRef.get();
        if (host == null || session == null) {
            stopSessionState();
            return;
        }

        long playableId = NetflixBridge.getPlayableId(session);
        if (playableId > 0L && playableId != activePlayableId) {
            resetForNewPlayable(playableId);
        }
        if (activePlayableId > 0L && !autoLoadedForPlayable) {
            Object manifest = NetflixBridge.getManifest(session, activePlayableId);
            if (manifest != null) {
                cachedTracks = TrackSelector.filterDisplayableTracks(NetflixBridge.readTracks(manifest));
                if (!cachedTracks.isEmpty()) {
                    autoLoadedForPlayable = true;
                    tryAutoSelect(session, activePlayableId);
                }
            }
        }
        if (prefs != null && prefs.isEnabled() && !activeTimeline.isEmpty()) {
            long posMs = NetflixBridge.getPositionMs(host, session);
            views.renderText(activeTimeline.getTextAt(posMs, prefs.getOffsetMs()));
        } else {
            views.renderText("");
        }
    }

    private void resetForNewPlayable(long newPlayableId) {
        downloader.cancelPending();
        activePlayableId = newPlayableId;
        autoLoadedForPlayable = false;
        activeTrackId = null;
        activeTrackCode = "";
        activeTimeline = SubtitleTimeline.EMPTY;
        cachedTracks = new ArrayList<TrackSelector.TrackInfo>();
        views.renderText("");
        updateCapsuleLabel();
    }

    private void tryAutoSelect(Object session, long playableId) {
        if (prefs == null || !prefs.isEnabled() || prefs.getPreferredLanguage().isEmpty()) {
            return;
        }
        TrackSelector.TrackInfo match = TrackSelector.selectPreferredTrack(
                cachedTracks, prefs.getPreferredLanguage(), prefs.isPreferSdh());
        if (match != null) {
            loadTrack(session, playableId, match, false);
        }
    }

    private void loadTrack(
            final Object session,
            final long playableId,
            final TrackSelector.TrackInfo track,
            final boolean showToast) {
        if (track == null || session == null || playableId <= 0L) {
            return;
        }
        final int gen = downloader.nextGeneration();
        activeTrackId = track.newTrackId;
        activeTrackCode = track.shortCode();
        activeTimeline = SubtitleTimeline.EMPTY;
        views.renderText("");
        updateCapsuleLabel();

        List<TrackSelector.DownloadCandidate> candidates = TrackSelector.pickDownloadCandidates(track);
        if (!candidates.isEmpty()) {
            startDownload(gen, candidates, showToast);
            return;
        }

        NetflixBridge.hydrateTrack(session, playableId, track.newTrackId, new NetflixBridge.HydrationCallback() {
            @Override
            public void onHydrated(List<TrackSelector.TrackInfo> tracks) {
                if (gen != downloader.currentGeneration() || playableId != activePlayableId) {
                    return;
                }
                mergeHydratedTracks(TrackSelector.filterDisplayableTracks(tracks));
                List<TrackSelector.DownloadCandidate> dlCandidates =
                        TrackSelector.pickDownloadCandidates(findTrackById(tracks, track.newTrackId));
                if (!dlCandidates.isEmpty()) {
                    startDownload(gen, dlCandidates, showToast);
                } else {
                    handleLoadFailure(gen, showToast, "No downloadable text track found");
                }
            }

            @Override
            public void onError(String reason) {
                handleLoadFailure(gen, showToast, reason);
            }
        });
    }

    private void startDownload(
            final int gen,
            final List<TrackSelector.DownloadCandidate> candidates,
            final boolean showToast) {
        downloader.download(gen, candidates, new SubtitleDownloader.Callback() {
            @Override
            public void onSuccess(final int cbGen, final String profile, final SubtitleTimeline timeline) {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (cbGen != downloader.currentGeneration()) {
                            return;
                        }
                        activeTimeline = timeline;
                        updateCapsuleLabel();
                        if (showToast) {
                            toast("2nd sub loaded (" + profile + ")");
                        }
                    }
                });
            }

            @Override
            public void onError(final int cbGen, final String reason) {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        handleLoadFailure(cbGen, showToast, reason);
                    }
                });
            }
        });
    }

    private void handleLoadFailure(int gen, boolean showToast, String reason) {
        if (gen != downloader.currentGeneration()) {
            return;
        }
        DualSubsLog.w("Dual subtitle load failed: " + reason);
        activeTimeline = SubtitleTimeline.EMPTY;
        activeTrackId = null;
        activeTrackCode = "";
        updateCapsuleLabel();
        if (showToast) {
            toast("2nd sub failed: " + reason);
        }
    }

    private void mergeHydratedTracks(List<TrackSelector.TrackInfo> hydrated) {
        for (int i = 0; i < hydrated.size(); i++) {
            TrackSelector.TrackInfo h = hydrated.get(i);
            if (!h.isHydrated) {
                continue;
            }
            boolean replaced = false;
            for (int j = 0; j < cachedTracks.size(); j++) {
                if (cachedTracks.get(j).newTrackId.equals(h.newTrackId)) {
                    cachedTracks.set(j, h);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                cachedTracks.add(h);
            }
        }
    }

    private static TrackSelector.TrackInfo findTrackById(List<TrackSelector.TrackInfo> tracks, String id) {
        if (tracks == null || id == null) {
            return null;
        }
        for (int i = 0; i < tracks.size(); i++) {
            TrackSelector.TrackInfo t = tracks.get(i);
            if (t != null && id.equals(t.newTrackId)) {
                return t;
            }
        }
        return null;
    }

    private void openTrackPicker() {
        final FrameLayout host = hostRef.get();
        final Object expectedSession = sessionRef.get();
        final long expectedPlayableId = activePlayableId;
        if (host == null || expectedSession == null) {
            return;
        }
        if (cachedTracks.isEmpty() && expectedPlayableId > 0L) {
            Object manifest = NetflixBridge.getManifest(expectedSession, expectedPlayableId);
            if (manifest != null) {
                cachedTracks = TrackSelector.filterDisplayableTracks(NetflixBridge.readTracks(manifest));
            }
        }
        DualSubsDialogs.showTrackPicker(
                host.getContext(),
                new ArrayList<TrackSelector.TrackInfo>(cachedTracks),
                prefs,
                activeTrackId == null ? "" : activeTrackId,
                new DualSubsDialogs.TrackPickerListener() {
                    @Override
                    public void onDisable() {
                        if (isStalePickerCallback(expectedSession, expectedPlayableId)) {
                            return;
                        }
                        disableSecondary();
                    }

                    @Override
                    public void onSelect(TrackSelector.TrackInfo track) {
                        if (isStalePickerCallback(expectedSession, expectedPlayableId)) {
                            return;
                        }
                        if (prefs != null) {
                            prefs.setPreferredTrack(track.language, track.isSdh());
                        }
                        loadTrack(expectedSession, expectedPlayableId, track, true);
                    }

                    @Override
                    public void onStyleChanged() {
                        FrameLayout currentHost = hostRef.get();
                        if (currentHost != null) {
                            views.applyStyle(currentHost, prefs);
                        }
                    }
                });
    }

    private boolean isStalePickerCallback(Object expectedSession, long expectedPlayableId) {
        return sessionRef.get() != expectedSession || activePlayableId != expectedPlayableId;
    }

    private void updateCapsuleLabel() {
        views.updateCapsuleLabel(prefs != null && prefs.isEnabled(), activeTrackCode);
    }

    private void disableSecondary() {
        downloader.cancelPending();
        if (prefs != null) {
            prefs.setEnabled(false);
        }
        activeTrackId = null;
        activeTrackCode = "";
        activeTimeline = SubtitleTimeline.EMPTY;
        views.renderText("");
        updateCapsuleLabel();
    }

    private void toast(String message) {
        FrameLayout host = hostRef.get();
        if (host == null) {
            return;
        }
        try {
            Toast.makeText(host.getContext(), message, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }
}
