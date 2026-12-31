/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.wm.shell.lightningworkspace;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import android.graphics.Rect;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SmallTest;

import org.junit.Test;
import org.junit.runner.RunWith;

@SmallTest
@RunWith(AndroidJUnit4.class)
public class WorkspaceLayoutTest {

    @Test
    public void portraitColumnMatchesDesign() {
        final Rect main = WorkspaceLayout.main(360, 800, 1f, false, false);
        assertEquals(new Rect(80, 100, 348, 682), main);
    }

    @Test
    public void rightColumnDoesNotOverlapMain() {
        final Rect main = WorkspaceLayout.main(360, 800, 1f, false, true);
        final Rect strip = WorkspaceLayout.strip(main, 360, 1f, false, true);
        assertEquals(12, main.left);
        assertFalse(Rect.intersects(main, strip));
    }

    @Test
    public void rowStaysClearOfMainOnScreen() {
        final Rect main = WorkspaceLayout.main(360, 640, 1f, true, false);
        final Rect strip = WorkspaceLayout.strip(main, 360, 1f, true, false);
        assertFalse(Rect.intersects(main, strip));
        assertEquals(true, strip.bottom <= 640);
    }
}
