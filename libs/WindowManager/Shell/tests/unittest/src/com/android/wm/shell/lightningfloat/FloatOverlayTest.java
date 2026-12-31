/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.wm.shell.lightningfloat;

import static org.junit.Assert.assertEquals;

import android.graphics.Rect;

import androidx.test.filters.SmallTest;
import androidx.test.runner.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

@SmallTest
@RunWith(AndroidJUnit4.class)
public class FloatOverlayTest {

    @Test
    public void moveStaysOnScreen() {
        assertEquals(new Rect(160, 30, 360, 330),
                FloatOverlay.move(new Rect(50, 100, 250, 400), 500, -500, 360, 800, 30));
    }

    @Test
    public void resizeKeepsMinimumSizeAndScreen() {
        final Rect start = new Rect(50, 100, 300, 600);
        assertEquals(new Rect(120, 360, 300, 600),
                FloatOverlay.resize(start, 0, 900, 900, 180, 240, 360, 800, 30));
        assertEquals(new Rect(50, 100, 360, 800),
                FloatOverlay.resize(start, 3, 900, 900, 180, 240, 360, 800, 30));
    }
}
