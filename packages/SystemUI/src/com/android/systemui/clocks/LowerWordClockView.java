/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.clocks;

import android.content.Context;
import android.util.AttributeSet;

import java.util.Locale;

public class LowerWordClockView extends WordClockView {
    public LowerWordClockView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    public void setText(CharSequence text, BufferType type) {
        super.setText(text == null ? null
                : text.toString().toLowerCase(Locale.getDefault()).replace('-', '\n'), type);
    }
}
