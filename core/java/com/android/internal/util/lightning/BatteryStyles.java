/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.internal.util.lightning;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Typeface;
import android.util.PathParser;

import java.util.function.IntFunction;

/** @hide */
public final class BatteryStyles {

    public static final int FIRST_STYLE = 4;

    public static final int GROUP_CLASSIC = 0;
    public static final int GROUP_RINGS = 1;
    public static final int GROUP_SEGMENTS = 2;
    public static final int GROUP_SHAPES = 3;
    public static final int GROUP_LINES = 4;
    public static final int GROUP_NUMBERS = 5;

    private static final int FILL = 0;
    private static final int WAVE = 1;
    private static final int SIDE = 2;
    private static final int STROKE = 3;
    private static final int CELLS = 4;
    private static final int SOLID = 5;
    private static final int PORTRAIT = 6;
    private static final int OUTLINE = 7;
    private static final int DIAL = 8;
    private static final int EQUALIZER = 9;
    private static final int PLANET = 10;
    private static final int SPLIT = 11;

    private static final float DIM = 0.3f;
    private static final float CELL_OFF = 0.25f;

    private static final Style[] STYLES = {
        new Style(GROUP_CLASSIC, PORTRAIT, 16, 28, null),
        new Style(GROUP_CLASSIC, OUTLINE, 32, 18, null),
        new Style(GROUP_CLASSIC, SIDE, 36, 16, rect(0, 0, 36, 16, 8)).corner(8),
        cells(GROUP_SEGMENTS, 38, 16, 5, i -> rect(i * 8, 0, 6, 16, 3)),
        cells(GROUP_SEGMENTS, 18, 28, 4, i -> rect(0, 22 - i * 7, 18, 5, 2)),
        cells(GROUP_SEGMENTS, 28, 24, 5, i -> rect(i * 6, 18 - i * 4.5f, 4, 6 + i * 4.5f, 2)),
        cells(GROUP_SEGMENTS, 40, 8, 5, i -> circle(4 + i * 8, 4, 3.4f)),
        cells(GROUP_SEGMENTS, 26, 26, 9, i -> circle(4 + i % 3 * 9, 22 - i / 3 * 9, 3.6f)),
        cells(GROUP_SEGMENTS, 34, 22, 12, i -> rect(i / 2 * 6, 12 - i % 2 * 11, 5, 10, 1)),
        stroke(GROUP_RINGS, 28, 28, "M14 3a11 11 0 1 1-.01 0z", 5).optionalNumber(11.5f, 18),
        stroke(GROUP_RINGS, 28, 28, "M14 3a11 11 0 1 1-.01 0z", 2).number(13, 18.7f),
        stroke(GROUP_RINGS, 28, 28, "M14 3a11 11 0 1 1-.01 0z", 4).dash(6.6f, 2)
                .optionalNumber(12, 18.3f),
        stroke(GROUP_RINGS, 32, 20, "M3 18a13 13 0 0 1 26 0", 4.5f).round()
                .optionalNumber(11, 18),
        stroke(GROUP_RINGS, 28, 28, "M14 8a6 6 0 1 1-.01 0z", 12),
        stroke(GROUP_RINGS, 28, 28,
                "M14 2C24 2 26 4 26 14S24 26 14 26 2 24 2 14 4 2 14 2", 3.5f)
                .number(13, 18.7f),
        shape(FILL, "M12 1l10 5.5v11L12 23 2 17.5v-11z"),
        shape(FILL, "M12 1l10 4v6c0 6-4 10-10 12C6 21 2 17 2 11V5z"),
        shape(WAVE, "M12 1C16 7 21 11 21 15.5a9 8 0 0 1-18 0C3 11 8 7 12 1z"),
        shape(WAVE, "M12 1a11 11 0 1 0 .01 0z"),
        shape(FILL, "M12 22C5 17 1 13 1 8.5A5.5 5.5 0 0 1 12 6a5.5 5.5 0 0 1 11 2.5"
                + "C23 13 19 17 12 22z"),
        shape(FILL, "M14 1L3 14h7l-1 9 12-14h-8z"),
        shape(FILL, "M12 1l3.2 7 7.6.8-5.7 5.1 1.6 7.5L12 17.6 5.3 21.4l1.6-7.5L1.2 8.8"
                + " 8.8 8z"),
        stroke(GROUP_LINES, 6, 28, "M3 25V3", 6).round(),
        stroke(GROUP_NUMBERS, 28, 26, "M3.7 22.75H24.3", 3.5f).round().number(19, 17),
        new Style(GROUP_NUMBERS, SIDE, 34, 19, rect(0, 0, 34, 19, 7)).corner(7).cut(14, 14.5f),
        new Style(GROUP_SHAPES, SOLID, 28, 28, path("M14 1l3 2.5 4-.5 1.5 3.5 3.5 1.5-.5 4"
                + "L28 15l-2.5 3 .5 4-3.5 1.5L21 27l-4-.5-3 2.5-3-2.5-4 .5-1.5-3.5L2 22l.5-4"
                + "L0 15l2.5-3L2 8l3.5-1.5L7 3l4 .5z")).cut(16, 19.8f),
        stroke(GROUP_LINES, 32, 16, "M2.5 4.5H29.5M2.5 12.5H29.5", 5).round(),
        cells(GROUP_RINGS, 28, 28, 12, i -> turn(rect(12.6f, 1, 2.8f, 8, 1.4f), i * 30, 14, 14)),
        shape(FILL, "M12 2l11 20H1z"),
        shape(FILL, "M12 1l10 11-10 11L2 12z"),
        shape(FILL, "M7 1h10l6 6v10l-6 6H7l-6-6V7z"),
        shape(FILL, "M22 2C9 2 2 8 2 16c0 2 .5 4 1.5 6C5 15 9 11 15 9c-5 3-8 7-9 13"
                + " 10 2 16-6 16-20z"),
        shape(FILL, "M6 20a5.5 5.5 0 0 1-.5-11A7 7 0 0 1 19 9a5.5 5.5 0 0 1-.5 11z"),
        shape(FILL, "M14 1a11 11 0 1 0 9 16A10 10 0 0 1 14 1z"),
        shape(FILL, "M13 1c1 6 8 8 8 14a9 8 0 0 1-18 0c0-4 2-6 4-8 0 3 1 4 2 4 2-3 1-7 4-10z"),
        shape(FILL, "M6 3h12l5 7-11 12L1 10z"),
        shape(FILL, "M12 1l10 11h-6v11H8V12H2z"),
        shape(WAVE, "M8 1h8v2h-1v5l7 12q1 3-2 3H4q-3 0-2-3L9 8V3H8z"),
        shape(WAVE, "M3 4h14v3h2a4.5 4.5 0 0 1 0 9h-2.5A6 6 0 0 1 11 21H9a6 6 0 0 1-6-6z"
                + "M17 9v5h2a2.5 2.5 0 0 0 0-5z"),
        shape(FILL, "M12 1a8 8 0 0 1 5 14v3H7v-3A8 8 0 0 1 12 1zM8 19h8v2l-2 2h-4l-2-2z"),
        new Style(GROUP_SHAPES, PLANET, 24, 24, path("M12 5a7 7 0 1 0 .01 0z")),
        stroke(GROUP_LINES, 36, 22, "M1 11h8l3-8 5 16 4-12 3 4h11", 2.8f).round(),
        stroke(GROUP_LINES, 36, 18, "M2 9q4-9 8 0t8 0 8 0 8 0", 3).round(),
        stroke(GROUP_LINES, 36, 18, "M2 15l6-12 6 12 6-12 6 12 6-12", 3).round(),
        stroke(GROUP_LINES, 28, 28,
                "M14 14a2 2 0 0 1 4 0 5 5 0 0 1-10 0 8 8 0 0 1 16 0 11 11 0 0 1-22 0", 2.6f)
                .round(),
        stroke(GROUP_RINGS, 28, 28, "M14 2l10.4 6v12L14 26 3.6 20V8z", 3.6f).round()
                .optionalNumber(12, 18.3f),
        stroke(GROUP_RINGS, 28, 26, "M14 3l11 20H3z", 3.6f).round(),
        stroke(GROUP_RINGS, 28, 28,
                "M14 3a11 11 0 1 1-.01 0zM14 8a6 6 0 1 1-.01 0z", 2.5f),
        stroke(GROUP_RINGS, 28, 28, "M14 3a11 11 0 1 1-.01 0z", 3.5f).dot(),
        new Style(GROUP_RINGS, DIAL, 32, 22, path("M3 19a13 13 0 0 1 26 0")),
        cells(GROUP_RINGS, 28, 28, 8, i -> turn(circle(14, 3.5f, 2.8f), i * 45, 14, 14)),
        new Style(GROUP_SEGMENTS, EQUALIZER, 30, 24, null),
        cells(GROUP_SEGMENTS, 30, 24, 4, i -> rect(i * 7.5f, 18 - i * 6, 7, 6 + i * 6, 1)),
        cells(GROUP_SEGMENTS, 24, 30, 4,
                i -> path("M3 " + (29 - i * 7) + "l9-5 9 5")).width(3.2f),
        cells(GROUP_SEGMENTS, 34, 18, 3, i -> rect(i * 12, 0, 10, 18, 3)),
        new Style(GROUP_NUMBERS, SPLIT, 28, 28, null).number(22, 22),
        cells(GROUP_NUMBERS, 28, 28, 12, i -> turn(circle(14, 2, 1.6f), i * 30, 14, 14))
                .number(14, 19),
        stroke(GROUP_NUMBERS, 28, 22,
                "M7 1h14a6 6 0 0 1 6 6v8a6 6 0 0 1-6 6H7a6 6 0 0 1-6-6V7a6 6 0 0 1 6-6z", 2)
                .number(16, 16.8f),
    };

    private BatteryStyles() {}

    public static int count() {
        return STYLES.length;
    }

    public static boolean isStyle(int style) {
        return style >= FIRST_STYLE && style < FIRST_STYLE + STYLES.length;
    }

    public static int group(int style) {
        return isStyle(style) ? STYLES[style - FIRST_STYLE].group : GROUP_CLASSIC;
    }

    public static float aspectRatio(int style) {
        final Style s = STYLES[style - FIRST_STYLE];
        return s.w / Math.max(s.h, 18);
    }

    public static boolean showsNumber(int style, boolean requested) {
        final Style s = STYLES[style - FIRST_STYLE];
        return s.numberSize > 0 && (!s.optional || requested);
    }

    public static void draw(Canvas canvas, int style, int level, int color,
            float width, float height, boolean number) {
        final Style s = STYLES[style - FIRST_STYLE];
        final int l = Math.max(0, Math.min(100, level));
        final float scale = Math.min(width / s.w, height / Math.max(s.h, 18));
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);

        canvas.save();
        canvas.translate((width - s.w * scale) / 2, (height - s.h * scale) / 2);
        canvas.scale(scale, scale);
        final int layer = s.cut ? canvas.saveLayer(0, 0, s.w, s.h, null) : -1;

        switch (s.kind) {
            case FILL:
            case WAVE:
            case PLANET:
                drawShape(canvas, paint, s, l);
                break;
            case SIDE:
                dim(paint, DIM);
                canvas.drawPath(s.paths[0], paint);
                dim(paint, 1);
                canvas.save();
                canvas.clipPath(s.paths[0]);
                canvas.drawRoundRect(0, 0, s.w * l / 100, s.h, s.corner, s.corner, paint);
                canvas.restore();
                break;
            case STROKE:
                drawStroke(canvas, paint, s, l);
                break;
            case CELLS:
                drawCells(canvas, paint, s, l);
                break;
            case SOLID:
                canvas.drawPath(s.paths[0], paint);
                break;
            case PORTRAIT:
                canvas.drawRoundRect(5, 0, 11, 3, 1, 1, paint);
                dim(paint, DIM);
                canvas.drawRoundRect(1, 3, 15, 27, 3, 3, paint);
                dim(paint, 1);
                canvas.drawRoundRect(1, 27 - 0.24f * l, 15, 27, 3, 3, paint);
                break;
            case OUTLINE:
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2);
                canvas.drawRoundRect(1, 1, 28, 17, 5, 5, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawRoundRect(30, 6, 32, 12, 1, 1, paint);
                canvas.drawRoundRect(4, 4, 4 + 0.21f * l, 14, 2.5f, 2.5f, paint);
                break;
            case DIAL:
                drawDial(canvas, paint, s, l);
                break;
            case EQUALIZER: {
                final float[] heights = {0.5f, 0.85f, 0.65f, 1, 0.7f};
                for (int i = 0; i < heights.length; i++) {
                    final float x = i * 6.5f;
                    dim(paint, CELL_OFF);
                    canvas.drawRoundRect(x, 0, x + 4, 24, 2, 2, paint);
                    dim(paint, 1);
                    canvas.drawRoundRect(x, 24 - 0.24f * heights[i] * l, x + 4, 24, 2, 2, paint);
                }
                break;
            }
            default:
                break;
        }
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        paint.setPathEffect(null);

        if (s.dot) {
            dim(paint, l > 20 ? 1 : 0.35f);
            canvas.drawCircle(14, 14, 4.5f, paint);
            dim(paint, 1);
        }
        if (s.numberSize > 0 && (!s.optional || number)) {
            drawNumber(canvas, paint, s, l);
        }
        if (layer >= 0) {
            canvas.restoreToCount(layer);
        }
        canvas.restore();
    }

    private static void drawShape(Canvas canvas, Paint paint, Style s, int level) {
        final Path body = s.paths[0];
        dim(paint, DIM);
        canvas.drawPath(body, paint);
        dim(paint, 1);
        if (level > 0) {
            final float top = 23 - 0.22f * level;
            canvas.save();
            canvas.clipPath(body);
            if (s.kind == WAVE && level < 100) {
                final Path wave = new Path();
                wave.moveTo(-2, top);
                for (int i = 0; i < 4; i++) {
                    wave.rQuadTo(4, i % 2 == 0 ? -2 : 2, 8, 0);
                }
                wave.lineTo(30, 26);
                wave.lineTo(-2, 26);
                wave.close();
                canvas.drawPath(wave, paint);
            } else {
                canvas.drawRect(0, level < 100 ? top : 0, s.w, s.h, paint);
            }
            canvas.restore();
        }
        if (s.kind == PLANET) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.6f);
            canvas.save();
            canvas.rotate(-20, 12, 12);
            canvas.drawOval(0.5f, 8.5f, 23.5f, 15.5f, paint);
            canvas.restore();
        }
    }

    private static void drawStroke(Canvas canvas, Paint paint, Style s, int level) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(s.stroke);
        if (s.round) {
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }
        if (s.dashes != null) {
            paint.setPathEffect(new DashPathEffect(s.dashes, 0));
        }
        dim(paint, DIM);
        canvas.drawPath(s.paths[0], paint);
        dim(paint, 1);
        if (level <= 0) {
            return;
        }
        final PathMeasure measure = new PathMeasure(s.paths[0], false);
        final Path part = new Path();
        do {
            measure.getSegment(0, measure.getLength() * level / 100, part, true);
        } while (measure.nextContour());
        canvas.drawPath(part, paint);
    }

    private static void drawCells(Canvas canvas, Paint paint, Style s, int level) {
        final int lit = (level * s.paths.length + 99) / 100;
        if (s.stroke > 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s.stroke);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }
        for (int i = 0; i < s.paths.length; i++) {
            dim(paint, i < lit ? 1 : CELL_OFF);
            canvas.drawPath(s.paths[i], paint);
        }
        dim(paint, 1);
    }

    private static void drawDial(Canvas canvas, Paint paint, Style s, int level) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.5f);
        paint.setPathEffect(new DashPathEffect(new float[] {2, 4.8f}, 0));
        dim(paint, 0.4f);
        canvas.drawPath(s.paths[0], paint);
        dim(paint, 1);
        paint.setPathEffect(null);
        paint.setStrokeWidth(3);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.save();
        canvas.rotate(level * 1.8f - 90, 16, 19);
        canvas.drawLine(16, 19, 16, 8, paint);
        canvas.restore();
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(16, 19, 3, paint);
    }

    private static void drawNumber(Canvas canvas, Paint paint, Style s, int level) {
        final String text = Integer.toString(level);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, 800, false));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(s.numberSize);
        final float max = s.w - 2;
        final float measured = paint.measureText(text);
        if (measured > max) {
            paint.setTextScaleX(max / measured);
        }
        final float x = s.w / 2;
        if (s.cut) {
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
            paint.setColor(0xff000000);
        }
        if (s.kind == SPLIT) {
            dim(paint, 0.55f);
            canvas.drawText(text, x, s.numberY, paint);
            dim(paint, 1);
            canvas.save();
            canvas.clipRect(0, 25 - 0.22f * level, s.w, s.h);
            canvas.drawText(text, x, s.numberY, paint);
            canvas.restore();
        } else {
            canvas.drawText(text, x, s.numberY, paint);
        }
    }

    private static void dim(Paint paint, float amount) {
        paint.setAlpha(Math.round(255 * amount));
    }

    private static Path path(String data) {
        return PathParser.createPathFromPathData(data);
    }

    private static Path rect(float x, float y, float w, float h, float r) {
        final Path path = new Path();
        path.addRoundRect(x, y, x + w, y + h, r, r, Path.Direction.CW);
        return path;
    }

    private static Path circle(float x, float y, float r) {
        final Path path = new Path();
        path.addCircle(x, y, r, Path.Direction.CW);
        return path;
    }

    private static Path turn(Path path, float degrees, float x, float y) {
        final Matrix matrix = new Matrix();
        matrix.setRotate(degrees, x, y);
        path.transform(matrix);
        return path;
    }

    private static Style shape(int kind, String data) {
        return new Style(GROUP_SHAPES, kind, 24, 24, path(data));
    }

    private static Style stroke(int group, float w, float h, String data, float width) {
        return new Style(group, STROKE, w, h, path(data)).width(width);
    }

    private static Style cells(int group, float w, float h, int count, IntFunction<Path> cell) {
        final Style style = new Style(group, CELLS, w, h, null);
        style.paths = new Path[count];
        for (int i = 0; i < count; i++) {
            style.paths[i] = cell.apply(i);
        }
        return style;
    }

    private static final class Style {
        final int group;
        final int kind;
        final float w;
        final float h;
        Path[] paths;
        float stroke;
        float corner;
        float[] dashes;
        boolean round;
        boolean dot;
        boolean cut;
        boolean optional;
        float numberSize;
        float numberY;

        Style(int group, int kind, float w, float h, Path path) {
            this.group = group;
            this.kind = kind;
            this.w = w;
            this.h = h;
            this.paths = new Path[] {path};
        }

        Style width(float value) {
            stroke = value;
            return this;
        }

        Style corner(float value) {
            corner = value;
            return this;
        }

        Style dash(float on, float off) {
            dashes = new float[] {on, off};
            return this;
        }

        Style round() {
            round = true;
            return this;
        }

        Style dot() {
            dot = true;
            return this;
        }

        Style number(float size, float y) {
            numberSize = size;
            numberY = y;
            return this;
        }

        Style optionalNumber(float size, float y) {
            optional = true;
            return number(size, y);
        }

        Style cut(float size, float y) {
            cut = true;
            return number(size, y);
        }
    }
}
