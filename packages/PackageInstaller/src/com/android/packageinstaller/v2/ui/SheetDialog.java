/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.packageinstaller.v2.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.packageinstaller.R;

import com.google.android.material.button.MaterialButton;

public class SheetDialog extends Dialog {

    private static final String SETTING_MATERIAL = "lightning_ui_material";
    private static final int SOLID = 0;
    private static final int GLASS = 2;
    private static final int MAX_WIDTH_DP = 560;

    public SheetDialog(@NonNull Context context) {
        super(context, R.style.Theme_PackageInstaller_Sheet);
        setContentView(R.layout.sheet_dialog);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final Window window = getWindow();
        final float density = getContext().getResources().getDisplayMetrics().density;
        window.setGravity(Gravity.BOTTOM);
        window.setLayout(Math.min(getContext().getResources().getDisplayMetrics().widthPixels,
                Math.round(MAX_WIDTH_DP * density)), ViewGroup.LayoutParams.WRAP_CONTENT);
        final WindowManager.LayoutParams params = window.getAttributes();
        params.setFitInsetsTypes(WindowInsets.Type.statusBars());
        window.setAttributes(params);
        final View root = findViewById(android.R.id.content);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(0, 0, 0,
                    insets.getInsets(WindowInsets.Type.navigationBars()).bottom);
            return insets;
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        applyMaterial(findViewById(android.R.id.content));
    }

    @Override
    public void setTitle(@Nullable CharSequence title) {
        super.setTitle(title);
        ((TextView) findViewById(R.id.sheet_title)).setText(title);
    }

    public void setCustomTitle(@NonNull View titleView) {
        final ViewGroup container = findViewById(R.id.title_template);
        container.removeAllViews();
        container.addView(titleView);
    }

    public void setView(@NonNull View content) {
        final View header = content.findViewById(R.id.app_snippet);
        if (header != null) {
            ((ViewGroup) header.getParent()).removeView(header);
            ((ViewGroup) findViewById(R.id.sheet_header)).addView(header);
        }
        ((ViewGroup) findViewById(R.id.sheet_content)).addView(content);
    }

    public Button getButton(int which) {
        return findViewById(which == BUTTON_POSITIVE ? R.id.sheet_positive : R.id.sheet_negative);
    }

    public void setButton(int which, @NonNull CharSequence text,
            @Nullable DialogInterface.OnClickListener listener) {
        final Button button = getButton(which);
        button.setText(text);
        button.setVisibility(View.VISIBLE);
        button.setFilterTouchesWhenObscured(true);
        button.setOnClickListener(view -> {
            if (listener != null) {
                listener.onClick(this, which);
            }
            dismiss();
        });
    }

    private void applyMaterial(View view) {
        final int material = Settings.System.getInt(
                getContext().getContentResolver(), SETTING_MATERIAL, SOLID);
        if (material != SOLID) {
            tint(view, material, getContext().getResources().getDisplayMetrics().density);
        }
    }

    private static void tint(View view, int material, float density) {
        if ("surface".equals(view.getTag())) {
            final int alpha = material == GLASS ? 110 : 150;
            if (view instanceof MaterialButton button) {
                button.setBackgroundTintList(ColorStateList.valueOf(
                        button.getBackgroundTintList().getDefaultColor() & 0x00ffffff
                                | alpha << 24));
                if (material == GLASS) {
                    button.setStrokeColor(ColorStateList.valueOf(0x66ffffff));
                    button.setStrokeWidth(Math.round(density));
                }
            } else {
                final Drawable background = view.getBackground();
                if (background instanceof GradientDrawable) {
                    final GradientDrawable shape = (GradientDrawable) background.mutate();
                    shape.setAlpha(alpha);
                    if (material == GLASS) {
                        shape.setStroke(Math.round(density), 0x66ffffff);
                    }
                }
            }
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                tint(group.getChildAt(i), material, density);
            }
        }
    }
}
