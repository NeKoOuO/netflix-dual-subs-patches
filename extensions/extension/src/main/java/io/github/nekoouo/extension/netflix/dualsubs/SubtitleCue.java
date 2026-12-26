package io.github.nekoouo.extension.netflix.dualsubs;

/**
 * Immutable subtitle cue spanning [startMs, endMs).
 */
public final class SubtitleCue implements Comparable<SubtitleCue> {
    public final long startMs;
    public final long endMs;
    public final String text;

    public SubtitleCue(long startMs, long endMs, String text) {
        this.startMs = startMs;
        this.endMs = endMs;
        this.text = text == null ? "" : text;
    }

    @Override
    public int compareTo(SubtitleCue other) {
        int cmp = Long.compare(this.startMs, other.startMs);
        if (cmp != 0) {
            return cmp;
        }
        return Long.compare(this.endMs, other.endMs);
    }

    @Override
    public String toString() {
        return "[" + startMs + ".." + endMs + "] " + text;
    }
}
