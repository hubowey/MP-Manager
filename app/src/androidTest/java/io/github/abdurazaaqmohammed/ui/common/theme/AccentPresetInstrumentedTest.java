package io.github.abdurazaaqmohammed.ui.common.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;

/**
 * Accent-preset checks (§8.115): the eight {@code ThemeOverlay.Accent.*} styles
 * are the pre-API-30 fallback for a user-picked accent. Each preset must
 * resolve a real (non-transparent) primary, keep on-colors readable, and expose
 * a tonal hierarchy where the secondary container differs from primary — the
 * same M3 TonalSpot relationship the loader path provides on API 30+.
 */
public class AccentPresetInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity host;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    @Test public void presetsResolveReadableTonalHierarchy() {
        assertPreset(R.style.ThemeOverlay_Accent_Purple);
        assertPreset(R.style.ThemeOverlay_Accent_Blue);
        assertPreset(R.style.ThemeOverlay_Accent_Teal);
        assertPreset(R.style.ThemeOverlay_Accent_Green);
        assertPreset(R.style.ThemeOverlay_Accent_Amber);
        assertPreset(R.style.ThemeOverlay_Accent_Orange);
        assertPreset(R.style.ThemeOverlay_Accent_Red);
        assertPreset(R.style.ThemeOverlay_Accent_Pink);
    }

    private void assertPreset(int styleRes) {
        Context themed = new ContextThemeWrapper(host, styleRes);
        int primary = resolve(themed, com.google.android.material.R.attr.colorPrimary);
        int accent = resolve(themed, android.R.attr.colorAccent);
        int onPrimary = resolve(themed, com.google.android.material.R.attr.colorOnPrimary);
        int container = resolve(themed, com.google.android.material.R.attr.colorPrimaryContainer);
        int secondaryContainer = resolve(themed, com.google.android.material.R.attr.colorSecondaryContainer);
        assertTrue("colorPrimary resolves to a real color for " + styleRes,
                primary != Color.TRANSPARENT);
        assertEquals("colorAccent tracks colorPrimary for " + styleRes, primary, accent);
        assertTrue("onPrimary is readable on primary for " + styleRes,
                androidx.core.graphics.ColorUtils.calculateContrast(onPrimary, primary) >= 4.5);
        assertTrue("primary container differs from primary for " + styleRes,
                container != primary);
        assertTrue("secondary container keeps a tonal hierarchy for " + styleRes,
                secondaryContainer != primary);
    }

    private static int resolve(Context context, int attr) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(attr, value, true);
        return value.data;
    }
}
