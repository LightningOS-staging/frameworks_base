/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.wm.shell.lightningworkspace;

import android.graphics.Rect;

final class WorkspaceLayout {

    static final int HEADER_DP = 44;
    static final int BAR_DP = 44;
    static final int RADIUS_DP = 28;
    static final int MARGIN_DP = 12;
    static final int CARD_WIDTH_DP = 56;
    static final int CARD_HEIGHT_DP = 98;
    static final int ROW_HEIGHT_DP = 118;

    private WorkspaceLayout() {}

    static Rect main(int width, int height, float density, boolean row, boolean rightColumn) {
        if (row) {
            final int top = Math.round(100 * density);
            final int rowSpace = Math.round((ROW_HEIGHT_DP + 16 + 40) * density);
            final int bottom = Math.min(top + Math.round(470 * density), height - rowSpace);
            final int margin = Math.round(MARGIN_DP * density);
            return new Rect(margin, top, width - margin, bottom);
        }
        final int side = Math.round((2 * MARGIN_DP + CARD_WIDTH_DP) * density);
        final int margin = Math.round(MARGIN_DP * density);
        final int top = Math.max(Math.round(56 * density),
                Math.min(Math.round(100 * density), height / 8));
        final int bottom = height - Math.min(Math.round(118 * density), height / 6);
        final int left = rightColumn ? margin : side;
        return new Rect(left, top, left + width - side - margin, bottom);
    }

    static Rect bar(Rect main, float density) {
        final int top = Math.max(0, main.top - Math.round((BAR_DP + 8) * density));
        return new Rect(main.left, top, main.right, top + Math.round(BAR_DP * density));
    }

    static Rect strip(Rect main, int width, float density, boolean row, boolean rightColumn) {
        final int margin = Math.round(MARGIN_DP * density);
        if (row) {
            final int top = main.bottom + Math.round(16 * density);
            return new Rect(margin, top, width - margin,
                    top + Math.round(ROW_HEIGHT_DP * density));
        }
        final int cardWidth = Math.round(CARD_WIDTH_DP * density);
        final int left = rightColumn ? width - margin - cardWidth : margin;
        return new Rect(left, main.top, left + cardWidth, main.bottom);
    }
}
