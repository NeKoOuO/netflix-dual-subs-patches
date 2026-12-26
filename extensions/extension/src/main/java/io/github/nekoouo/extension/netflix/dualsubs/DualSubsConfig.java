/*
 * [INPUT]: Patch 解析的 DEX 符號
 * [OUTPUT]: 反射名稱
 * [POS]: NetflixBridge 的符號表
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
package io.github.nekoouo.extension.netflix.dualsubs;

/**
 * Runtime symbol configuration injected at patch time from verified APK fingerprints.
 * Each getter intentionally returns an empty string placeholder so the patcher can replace
 * instruction 0 (const-string) and fail fast if the method shape changes.
 */
@SuppressWarnings("unused")
public final class DualSubsConfig {
    private DualSubsConfig() {}

    public static String pvvSessionField() {
        return "";
    }

    public static String pvvGetPositionMsMethod() {
        return "";
    }

    public static String sessionGetPlayableIdMethod() {
        return "";
    }

    public static String sessionGetPositionMsMethod() {
        return "";
    }

    public static String sessionManifestCacheField() {
        return "";
    }

    public static String manifestCacheGetMethod() {
        return "";
    }

    public static String sessionManifestOptionsFactoryMethod() {
        return "";
    }

    public static String manifestOptionsMapField() {
        return "";
    }

    public static String hydrationRequestClass() {
        return "";
    }

    public static String sessionManifestClientField() {
        return "";
    }

    public static String manifestClientMethod() {
        return "";
    }

    public static String manifestClientCallbackInterface() {
        return "";
    }

    public static String callbackSuccessMethod() {
        return "";
    }

    public static String callbackErrorMethod() {
        return "";
    }

    public static String manifestGetTextTracksMethod() {
        return "";
    }

    public static String manifestGetPbcIdMethod() {
        return "";
    }

    public static String manifestGetVersionMethod() {
        return "";
    }

    public static String sessionGetAudioTrackIdV3Method() {
        return "";
    }

    public static String sessionGetCurrentAudioTrackMethod() {
        return "";
    }

    public static String audioTrackIdField() {
        return "";
    }

    public static String sessionVideoTrackMapField() {
        return "";
    }

    public static String sessionVideoCacheField() {
        return "";
    }

    public static String videoCacheGetMethod() {
        return "";
    }

    public static String videoSelectionField() {
        return "";
    }

    public static String videoTrackIdField() {
        return "";
    }
}
