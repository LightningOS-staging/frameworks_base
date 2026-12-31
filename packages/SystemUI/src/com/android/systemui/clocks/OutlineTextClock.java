/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.clocks;

import android.content.Context;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.widget.TextClock;

public class OutlineTextClock extends TextClock {
    public OutlineTextClock(Context context, AttributeSet attrs) {
        super(context, attrs);
        getPaint().setStyle(Paint.Style.STROKE);
        getPaint().setStrokeWidth(2 * getResources().getDisplayMetrics().density);
    }
}
