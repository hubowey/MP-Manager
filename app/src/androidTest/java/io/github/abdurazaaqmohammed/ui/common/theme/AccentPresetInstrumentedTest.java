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
 * Accent-preset regression: the eight {@code ThemeOverlay.Accent.*} styles
 * define the light Material 3 scheme produced by each seed in
 * ThemeRegistry.ACCENT_PRESETS. These literals are the
 * definition source for pre-API 30 devices. The test guards each preset's
 * primary/on-primary/secondary-container roles against accidental edits so
 * the static overlay path stays consistent with the runtime loader path.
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

    @Test public void presetsResolveDefinedSchemeRoles() {
        // Values are the light baseline roles for each seed in
        // ThemeRegistry.ACCENT_PRESETS (primary / secondaryContainer).
        assertPreset(R.style.ThemeOverlay_Accent_Purple, 0xFF65558F, 0xFFE8DEF8);
        assertPreset(R.style.ThemeOverlay_Accent_Blue, 0xFF495D92, 0xFFDCE2F9);
        assertPreset(R.style.ThemeOverlay_Accent_Teal, 0xFF006A6A, 0xFFCCE8E7);
        assertPreset(R.style.ThemeOverlay_Accent_Green, 0xFF37693D, 0xFFD4E8D0);
        assertPreset(R.style.ThemeOverlay_Accent_Amber, 0xFF865319, 0xFFFFDCBE);
        assertPreset(R.style.ThemeOverlay_Accent_Orange, 0xFF8C4E28, 0xFFFFDBC9);
        assertPreset(R.style.ThemeOverlay_Accent_Red, 0xFF904A42, 0xFFFFDAD5);
        assertPreset(R.style.ThemeOverlay_Accent_Pink, 0xFF8C4A5D, 0xFFFFD9E1);
    }

    private void assertPreset(int styleRes, int expectedPrimary, int expectedSecondaryContainer) {
        Context themed = new ContextThemeWrapper(host, styleRes);
        assertEquals("colorPrimary for " + styleRes, expectedPrimary,
                resolve(themed, com.google.android.material.R.attr.colorPrimary));
        assertEquals("android:colorAccent for " + styleRes, expectedPrimary,
                resolve(themed, android.R.attr.colorAccent));
        assertEquals("colorOnPrimary for " + styleRes, Color.WHITE,
                resolve(themed, com.google.android.material.R.attr.colorOnPrimary));
        assertEquals("colorSecondaryContainer for " + styleRes, expectedSecondaryContainer,
                resolve(themed, com.google.android.material.R.attr.colorSecondaryContainer));
    }

    private static int resolve(Context context, int attr) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(attr, value, true);
        return value.data;
    }
}
