package app.morphe.extension.newx.misc;

import app.morphe.extension.crimera.settings.SettingsRegistry;

/**
 * Swaps the player's "Zoom" video scale (crop to fill) for "Fit" (whole frame, letterboxed).
 *
 * <p>Called at the start of the PlayerConfiguration constructors with the videoScale argument.
 * The enum constant names (Zoom, Fill, FixedWidth, Fit) are kept by R8 because they are built
 * from string literals, so they are matched by name instead of by obfuscated field.
 */
public final class VideoFitOverride {
    static final String SETTING = "newx.post_actions_media.fit_video_to_screen";

    private VideoFitOverride() {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object apply(Object scale) {
        try {
            if (!(scale instanceof Enum)) return scale;
            Enum e = (Enum) scale;
            if (!"Zoom".equals(e.name())) return scale;
            if (!SettingsRegistry.isLoaded()) SettingsRegistry.load();
            if (!SettingsRegistry.getBooleanOrDefault(SETTING, true)) return scale;
            return Enum.valueOf(e.getDeclaringClass(), "Fit");
        } catch (Throwable ignored) {
            return scale;
        }
    }
}
