package io.github.abdurazaaqmohammed.ui.common.util;

import android.R;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePlugin;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.main.ColorWheelView;

import java.util.List;

/**
 * Example of extracted common UI: theme switching previously required
 * touching every activity; now one dialog + BaseActivity handles it.
 */
public final class ThemeDialogs {

    private ThemeDialogs() {
    }

    public static void showThemeChooser(final Context context) {
        List<ThemePlugin> themes = ThemeRegistry.getAll();
        String[] names = new String[themes.size()];
        for (int i = 0; i < themes.size(); i++) names[i] = themes.get(i).displayName();
        String current = ThemeRegistry.getCurrentId(context);
        int checked = 0;
        for (int i = 0; i < themes.size(); i++) {
            if (themes.get(i).id().equals(current)) {
                checked = i;
                break;
            }
        }
        final int[] selected = {checked};
        DialogUtil.showHorizontal(BaseDialog.builder(context)
                .setTitle(io.github.abdurazaaqmohammed.MPManager.R.string.theme)
                .setSingleChoiceItems(names, checked, (d, which) -> selected[0] = which)
                .setPositiveButton(R.string.ok, (d, which) -> {
                    io.github.abdurazaaqmohammed.plugins.themes.ThemePacks.deactivate(context);
                    ThemeRegistry.setCurrentId(context, themes.get(selected[0]).id());
                    ThemeRegistry.reload(context);
                })
                .setNegativeButton(R.string.cancel, null));
    }

    /** Accent color dialog: follow material color, the named seed swatches,
     *  the last 5 custom colors the user used, or a full color-wheel picker.
     *  A seed is expanded to a complete M3 scheme by the single path in
     *  ThemeRegistry. Selecting any row applies it immediately and closes the
     *  dialog — there are no confirm/cancel buttons. */
    public static void showAccentChooser(final Context context) {
        String[][] presets = ThemeRegistry.ACCENT_PRESETS;
        List<Integer> history = ThemeRegistry.getAccentHistory(context);
        // Layout: [follow][presets...][history...][custom]
        int presetCount = presets.length;
        int historyCount = history.size();
        int customIndex = 1 + presetCount + historyCount;
        String[] names = new String[customIndex + 1];
        Integer[] swatches = new Integer[names.length];
        names[0] = context.getString(
                io.github.abdurazaaqmohammed.MPManager.R.string.accent_follow_material);
        for (int i = 0; i < presetCount; i++) {
            names[1 + i] = presets[i][0];
            int seed = (int) Long.parseLong(presets[i][1].substring(1), 16);
            // Show the produced primary, not the seed: TonalSpot normalizes
            // tone/chroma so the exact swatch is what the user will see.
            swatches[1 + i] = ThemeRegistry.expressiveSwatch(seed);
        }
        for (int i = 0; i < historyCount; i++) {
            names[1 + presetCount + i] = String.format("#%06X", history.get(i) & 0xFFFFFF);
            swatches[1 + presetCount + i] = history.get(i);
        }
        names[customIndex] = context.getString(io.github.abdurazaaqmohammed.MPManager.R.string.custom_color) + "\u2026";

        int checked = -1;
        try {
            SharedPreferences prefs =
                    PreferenceManager.getDefaultSharedPreferences(context);
            String current = prefs.getString(ThemeRegistry.ACCENT_PREF_KEY, null);
            int currentColor = prefs.getInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0);
            if (current != null && current.startsWith("preset:")) {
                String presetName = current.substring("preset:".length());
                for (int i = 0; i < presetCount; i++) {
                    if (presets[i][0].equalsIgnoreCase(presetName)) {
                        checked = 1 + i;
                        break;
                    }
                }
            } else if ("custom".equals(current) && currentColor != 0) {
                for (int i = 0; i < historyCount; i++) {
                    if (history.get(i) == currentColor) {
                        checked = 1 + presetCount + i;
                        break;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        final List<Integer> historyFinal = history;
        final Integer[] swatchesFinal = swatches;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        ArrayAdapter<String> choices = new ArrayAdapter<String>(builder.getContext(),
                com.google.android.material.R.layout.mtrl_alert_select_dialog_singlechoice,
                R.id.text1, names) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView row = (TextView) super.getView(position, convertView, parent);
                Context themedContext = row.getContext();
                row.setTextColor(MaterialColors.getColor(themedContext,
                        com.google.android.material.R.attr.colorOnSurface, 0));
                AppFont.applyTo(row);
                GradientDrawable swatch = null;
                if (swatchesFinal[position] != null) {
                    swatch = new GradientDrawable();
                    swatch.setShape(GradientDrawable.OVAL);
                    swatch.setColor(swatchesFinal[position]);
                    swatch.setStroke(UiButtons.dp(themedContext, 1), MaterialColors.getColor(
                            themedContext, com.google.android.material.R.attr.colorOutline, 0));
                    int size = UiButtons.dp(themedContext, 24);
                    swatch.setBounds(0, 0, size, size);
                }
                // Bind all drawables: recycled rows without a swatch must clear it.
                row.setCompoundDrawablesRelative(null, null, swatch, null);
                row.setCompoundDrawablePadding(UiButtons.dp(themedContext, 12));
                return row;
            }
        };
        builder.setTitle(io.github.abdurazaaqmohammed.MPManager.R.string.accent_color)
                .setSingleChoiceItems(choices, checked, (d, which) -> {
                    // Apply on tap, then close. No confirm/cancel buttons.
                    if (which == 0) {
                        applyAccentMode(context, null); // follow material color
                    } else if (which == customIndex) {
                        showCustomAccentPicker(context);
                    } else if (which < 1 + presetCount) {
                        applyAccentMode(context, "preset:" + presets[which - 1][0]);
                    } else {
                        int color = historyFinal.get(which - 1 - presetCount);
                        ThemeRegistry.pushAccentHistory(context, color);
                        try {
                            PreferenceManager.getDefaultSharedPreferences(context)
                                    .edit()
                                    .putString(ThemeRegistry.ACCENT_PREF_KEY, "custom")
                                    .putInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, color)
                                    .apply();
                        } catch (Exception ignored) {
                        }
                        applyAccentMode(context, "custom");
                    }
                    d.dismiss();
                });
        DialogUtil.showHorizontal(builder);
    }

    private static void applyAccentMode(Context context, String mode) {
        try {
            PreferenceManager.getDefaultSharedPreferences(context)
                    .edit().putString(ThemeRegistry.ACCENT_PREF_KEY, mode).apply();
        } catch (Exception ignored) {
        }
        ThemeRegistry.reload(context);
    }

    /** Custom accent picker: the app's color wheel with hex input and the
     *  last-used color as the starting point. No confirm/cancel buttons —
     *  lifting the pointer (or pressing IME done on the hex field) applies
     *  the color and closes the dialog. */
    private static void showCustomAccentPicker(final Context context) {
        final int initial;
        try {
            initial = PreferenceManager.getDefaultSharedPreferences(context)
                    .getInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0xFF6750A4);
        } catch (Exception e) {
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * context.getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad / 2, pad, 0);

        ColorWheelView wheel = new ColorWheelView(dialogContext);
        root.addView(wheel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) (300 * context.getResources().getDisplayMetrics().density)));

        LinearLayout previewRow = new LinearLayout(dialogContext);
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        previewRow.setGravity(Gravity.CENTER_VERTICAL);
        View previewSwatch = new View(dialogContext);
        LinearLayout.LayoutParams swatchParams = new LinearLayout.LayoutParams(
                (int) (48 * context.getResources().getDisplayMetrics().density),
                (int) (48 * context.getResources().getDisplayMetrics().density));
        swatchParams.setMarginEnd(pad / 2);
        previewRow.addView(previewSwatch, swatchParams);
        TextInputLayout hexField = MpFields.outlinedText(dialogContext, "#RRGGBB", null, false);
        final EditText hexInput = hexField.getEditText();
        previewRow.addView(hexField, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(previewRow);

        final int[] chosen = {initial};
        final androidx.appcompat.app.AlertDialog[] dialogRef = new androidx.appcompat.app.AlertDialog[1];
        Runnable apply = () -> {
            int color = chosen[0] | 0xFF000000;
            ThemeRegistry.pushAccentHistory(context, color);
            try {
                PreferenceManager.getDefaultSharedPreferences(context)
                        .edit()
                        .putString(ThemeRegistry.ACCENT_PREF_KEY, "custom")
                        .putInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, color)
                        .apply();
            } catch (Exception ignored) {
            }
            // Dismiss before reload: reload() triggers Activity recreation,
            // which tears the dialog down to DESTROYED. Dismissing after that
            // performs an invalid lifecycle transition (CREATED -> DESTROYED)
            // and crashes. Close the dialog while it is still in a valid
            // state, then let the theme reload recreate the Activity.
            if (dialogRef[0] != null && dialogRef[0].isShowing()) dialogRef[0].dismiss();
            ThemeRegistry.reload(context);
        };
        Runnable sync = () -> {
            int color = wheel.getColor(255);
            chosen[0] = color;
            previewSwatch.setBackgroundColor(color);
            String hex = String.format("#%06X", color & 0xFFFFFF);
            if (!hex.equalsIgnoreCase(String.valueOf(hexInput.getText()))) {
                hexInput.setText(hex);
            }
        };
        wheel.setListener(sync);
        wheel.setCommitListener(() -> {
            sync.run();
            apply.run();
        });
        hexInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                String hex = s.toString().trim();
                if (!hex.startsWith("#")) hex = "#" + hex;
                if (hex.matches("#[0-9a-fA-F]{6}")) {
                    try {
                        int parsed = (int) Long.parseLong(hex.substring(1), 16) | 0xFF000000;
                        if ((parsed & 0xFFFFFF) != (wheel.getColor(255) & 0xFFFFFF)) {
                            wheel.setColor(parsed);
                        }
                    } catch (Exception ignored) {
                    }
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        hexInput.setOnEditorActionListener((v, actionId, event) -> {
            sync.run();
            apply.run();
            return true;
        });
        wheel.setColor(initial);

        dialogRef[0] = DialogUtil.showHorizontal(builder
                .setTitle(io.github.abdurazaaqmohammed.MPManager.R.string.custom_color)
                .setView(root));
    }
}
