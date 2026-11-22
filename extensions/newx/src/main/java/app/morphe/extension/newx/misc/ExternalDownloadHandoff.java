package app.morphe.extension.newx.misc;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import app.morphe.extension.crimera.settings.SettingsRegistry;
import app.morphe.extension.newx.settings.NewXLogger;
import app.morphe.extension.newx.utils.NewXUtils;

/**
 * Hands a post link to an external downloader (for example YTDLnis) instead of running the
 * built-in inline download flow.
 *
 * <p>The target is either a package name ({@code com.deniscerri.ytdl}) or a flattened component
 * ({@code com.deniscerri.ytdl/.receiver.ShareActivity}). A component skips Android's "open with"
 * prompt when the target app exposes more than one text share target.
 *
 * <p>No installed-package check is done: on Android 11+ that check needs a manifest
 * {@code <queries>} entry. The launch is attempted and a missing target is reported instead.
 */
public final class ExternalDownloadHandoff {
    static final String ENABLED_SETTING = "newx.content.inline_download.external_enabled";
    static final String TARGET_SETTING = "newx.content.inline_download.external_target";
    static final String DEFAULT_TARGET = "com.deniscerri.ytdl";

    private ExternalDownloadHandoff() {
    }

    static boolean isEnabled() {
        if (!SettingsRegistry.isLoaded()) SettingsRegistry.load();
        return SettingsRegistry.getBooleanOrDefault(ENABLED_SETTING, false);
    }

    private static String target() {
        String value = SettingsRegistry.getStringOrDefault(TARGET_SETTING, DEFAULT_TARGET);
        value = value == null ? "" : value.trim();
        return value.isEmpty() ? DEFAULT_TARGET : value;
    }

    /** Builds the canonical post link from the post model's source identity. */
    static String postLink(Object post) {
        String id = NewXUtils.rawSourcePostId(post);
        if (id == null || id.isEmpty()) return null;
        String user = NewXUtils.rawSourceScreenName(post);
        // x.com/i/status/<id> resolves without a username, so it is a safe fallback.
        if (user == null || user.isEmpty()) user = "i";
        return "https://x.com/" + user + "/status/" + id;
    }

    /**
     * Sends the post link to the configured downloader.
     *
     * @return true when the event was handled (sent, or a failure was reported to the user)
     */
    static boolean send(Context context, Object post) {
        String link;
        try {
            link = postLink(post);
        } catch (RuntimeException exception) {
            NewXLogger.printException(() -> "External downloader: could not resolve post link", exception);
            link = null;
        }
        if (link == null) {
            NewXInAppNotification.show("Could not resolve the post link");
            return true;
        }

        String target = target();
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, link);
        if (target.contains("/")) {
            ComponentName component = ComponentName.unflattenFromString(target);
            if (component == null) {
                NewXInAppNotification.show("Invalid external downloader target");
                return true;
            }
            intent.setComponent(component);
        } else {
            intent.setPackage(target);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException exception) {
            NewXInAppNotification.show("External downloader not found: " + target);
        } catch (RuntimeException exception) {
            NewXLogger.printException(() -> "External downloader launch failed", exception);
            NewXInAppNotification.show("Could not open the external downloader");
        }
        return true;
    }
}
