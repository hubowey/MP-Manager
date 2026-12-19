package io.github.abdurazaaqmohammed.ui.common.theme;

import android.app.Activity;
import android.content.res.Resources;
import android.content.res.loader.ResourcesLoader;
import android.os.Build;

import com.google.android.material.color.MaterialSchemeBridge;

import java.util.Map;

import io.github.abdurazaaqmohammed.i18n.LocalizedResources;

/**
 * Installs one host-owned exact-color loader per Resources (API 30+).
 *
 * <p>The color mapping is produced by Material's own scheme utilities and
 * targets the official {@code material_personalized_color_*} resources, so
 * the app no longer maintains a parallel table of color slots. A single
 * official overlay redirects {@code ?attr/color*} to those resources.
 */
final class ThemePackPalette {

    /** Per-Resources ownership state (pure, JVM-tested). Package-private so
     *  instrumented lifecycle tests can assert loader bookkeeping. */
    static final ThemePackPaletteState STATE = new ThemePackPaletteState();

    private ThemePackPalette() {
    }

    /**
     * Installs (or refreshes) the official color overrides on the activity.
     * The same map on the same Resources re-applies the overlay WITHOUT
     * creating a new loader; a changed map replaces the owned loader (the
     * previous one is uninstalled first); an empty map uninstalls it. Returns
     * false when the override cannot be provided (pre-R or factory failure)
     * so the caller keeps its base theme.
     */
    static boolean apply(Activity activity, Map<Integer, Integer> replacements) {
        Resources resources = unwrapResources(activity.getResources());
        if (STATE.isCurrent(resources, replacements)) {
            // Same palette: overrides already installed, no new loader.
            MaterialSchemeBridge.applyPersonalizedOverlay(activity);
            return true;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return replacements.isEmpty();
        }
        uninstallStale(resources, STATE.previous(resources));
        if (replacements.isEmpty()) {
            return true;
        }
        ResourcesLoader loader = MaterialSchemeBridge.createLoader(activity, replacements);
        if (loader == null) {
            return false;
        }
        try {
            resources.addLoaders(loader);
        } catch (Throwable t) {
            return false;
        }
        STATE.adopted(resources, loader, replacements);
        MaterialSchemeBridge.applyPersonalizedOverlay(activity);
        return true;
    }

    /**
     * Removes the palette-owned override loader from this activity's
     * resources. Call when no accent is active (the caller re-applies its
     * base theme styles afterwards). Loaders owned by anything else are never
     * touched.
     */
    public static void clear(Activity activity) {
        if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return;
        Resources resources = unwrapResources(activity.getResources());
        uninstallStale(resources, STATE.previous(resources));
    }

    private static Resources unwrapResources(Resources resources) {
        while (resources instanceof LocalizedResources lr) {
            resources = lr.getBase();
        }
        return resources;
    }

    @androidx.annotation.RequiresApi(30)
    private static void uninstallStale(Resources resources, Object stale) {
        if (stale instanceof ResourcesLoader loader) {
            try {
                resources.removeLoaders(loader);
            } catch (Throwable ignored) {
            }
        }
    }
}
