package com.google.android.material.color;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.loader.ResourcesLoader;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import com.google.android.material.color.utilities.DynamicScheme;

import java.util.Map;

/**
 * Thin bridge to Material's package-internal dynamic-color pipeline so the
 * host drives the official mechanism end to end instead of maintaining its
 * own color slot table:
 *
 * <ol>
 *   <li>{@link MaterialColorUtilitiesHelper} maps a {@link DynamicScheme} to
 *       the official {@code material_personalized_color_*} resource ids.</li>
 *   <li>{@link ColorResourcesLoaderCreator} builds a {@link ResourcesLoader}
 *       that overrides those ids at runtime (API 30+).</li>
 *   <li>{@link ThemeUtils#applyThemeOverlay} applies the official overlay that
 *       makes {@code ?attr/color*} read the personalized resources.</li>
 * </ol>
 *
 * <p>The host owns the returned loader and removes it before applying a new
 * palette, so loaders never stack across theme changes.
 */
@SuppressLint("RestrictedApi")
public final class MaterialSchemeBridge {

    private MaterialSchemeBridge() {
    }

    /** Resource id of the official overlay that redirects color attrs to the personalized resources. */
    public static int personalizedOverlayResId() {
        return com.google.android.material.R.style.ThemeOverlay_Material3_PersonalizedColors;
    }

    /**
     * Builds the official color-resource-id to ARGB map for a scheme. Values
     * target Material's {@code material_personalized_color_*} resources.
     */
    @NonNull
    public static Map<Integer, Integer> colorResourcesForScheme(
            @NonNull DynamicScheme scheme) {
        return MaterialColorUtilitiesHelper.createColorResourcesIdsToColorValues(scheme);
    }

    /**
     * Creates an unregistered loader that overrides the given official color
     * resources. Returns {@code null} when unavailable (API 30+ only; callers
     * gate on {@link Build.VERSION#SDK_INT}).
     */
    @RequiresApi(30)
    public static ResourcesLoader createLoader(
            @NonNull Context context, @NonNull Map<Integer, Integer> colorReplacements) {
        try {
            return ColorResourcesLoaderCreator.create(context, colorReplacements);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Applies the official personalized-colors overlay to a theme. */
    public static void applyPersonalizedOverlay(@NonNull Context context) {
        ThemeUtils.applyThemeOverlay(context, personalizedOverlayResId());
    }
}
