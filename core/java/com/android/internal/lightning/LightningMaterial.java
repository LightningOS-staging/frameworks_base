/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.internal.lightning;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.UserHandle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewRootImpl;
import android.view.Window;
import android.view.WindowManager;

import com.android.internal.graphics.ColorUtils;
import com.android.internal.graphics.drawable.BackgroundBlurDrawable;

import java.util.Random;

public final class LightningMaterial {

    public static final String[] SETTINGS = {
        "lightning_ui_material",
        "lightning_ui_material_blur",
        "lightning_ui_material_tint",
        "lightning_ui_material_edge",
    };

    private static final int SOLID = 0;
    private static final int FROSTED = 1;
    private static final int GLASS = 2;

    private static final int WINDOW_BLUR_DP = 24;

    private static Bitmap sGrain;

    private final int mType;
    private final float mBlur;
    private final float mTint;
    private final float mEdge;

    private LightningMaterial(int type, int blur, int tint, int edge) {
        mType = type == FROSTED || type == GLASS ? type : SOLID;
        mBlur = Math.max(50, Math.min(blur, 150)) / 100f;
        mTint = Math.max(0, Math.min(tint, 40)) / 100f;
        mEdge = Math.max(0, Math.min(edge, 100)) / 100f;
    }

    public static LightningMaterial get(Context context) {
        return of(context, read(context.getContentResolver(), SETTINGS[0], SOLID, user(context)));
    }

    public static LightningMaterial of(Context context, int type) {
        if (type == SOLID) {
            return new LightningMaterial(SOLID, 100, 0, 0);
        }
        final ContentResolver resolver = context.getContentResolver();
        final int user = user(context);
        return new LightningMaterial(type,
                read(resolver, SETTINGS[1], 100, user),
                read(resolver, SETTINGS[2], 15, user),
                read(resolver, SETTINGS[3], 60, user));
    }

    private static int user(Context context) {
        return context.checkSelfPermission(android.Manifest.permission.INTERACT_ACROSS_USERS)
                == PackageManager.PERMISSION_GRANTED
                ? UserHandle.USER_CURRENT : UserHandle.myUserId();
    }

    private static int read(ContentResolver resolver, String key, int fallback, int user) {
        try {
            return Settings.System.getIntForUser(resolver, key, fallback, user);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    public static boolean isBlurAvailable(Context context) {
        final WindowManager windowManager = context.getSystemService(WindowManager.class);
        return windowManager != null && windowManager.isCrossWindowBlurEnabled();
    }

    public boolean isStock() {
        return mType == SOLID;
    }

    public int blurRadius(int stock) {
        if (isStock()) {
            return stock;
        }
        return Math.round(stock * (mType == FROSTED ? 1.8f : 0.35f) * mBlur);
    }

    public int color(Context context, int color, boolean blurred) {
        final int alpha = Color.alpha(color);
        if (isStock() || alpha == 0) {
            return color;
        }
        final boolean night = isNight(context);
        final int accent = context.getColor(com.android.internal.R.color.materialColorPrimary);
        int mixed = ColorUtils.blendARGB(ColorUtils.setAlphaComponent(color, 255), accent,
                mType == FROSTED ? mTint : mTint / 3f);
        final float opacity;
        if (mType == FROSTED) {
            opacity = blurred ? 0.74f : 0.94f;
        } else {
            mixed = ColorUtils.blendARGB(mixed, Color.WHITE, night ? 0.08f : 0.35f);
            opacity = blurred ? (night ? 0.48f : 0.56f) : 0.86f;
        }
        return ColorUtils.setAlphaComponent(mixed, Math.min(alpha, Math.round(opacity * 255)));
    }

    public int[] rimColors(Context context) {
        final float peak = (mType == GLASS ? 0.9f : 0.4f) * edge(context);
        return new int[] {white(peak), white(peak * 0.15f), white(peak * 0.6f)};
    }

    public float rimWidthDp() {
        return mType == GLASS ? 1.5f : 1f;
    }

    public void apply(Context context, GradientDrawable shape, int color, boolean blurred) {
        shape.setColor(color(context, color, blurred));
    }

    public void apply(Context context, LayerDrawable layers, GradientDrawable shape, int color,
            boolean blurred) {
        apply(context, shape, color, blurred);
        Overlay overlay = null;
        for (int i = 0; i < layers.getNumberOfLayers(); i++) {
            if (layers.getDrawable(i) instanceof Overlay found) {
                overlay = found;
            }
        }
        if (overlay == null) {
            if (isStock()) {
                return;
            }
            overlay = new Overlay();
            layers.addLayer(overlay);
        }
        update(context, overlay, shape);
    }

    public Drawable decorate(Context context, Drawable background, boolean blurred) {
        return isStock() ? background : wrap(context, background, blurred, null);
    }

    public static void install(Window window) {
        if (!window.isFloating()
                || window.getAttributes().type == WindowManager.LayoutParams.TYPE_INPUT_METHOD) {
            return;
        }
        final Context context = window.getContext();
        final LightningMaterial material = get(context);
        if (material.isStock()) {
            return;
        }
        final View decor = window.getDecorView();
        final Drawable background = decor.getBackground();
        final ViewRootImpl root = isBlurAvailable(context) ? rootOf(decor) : null;
        final Drawable wrapped = material.wrap(context, background, root != null, root);
        if (wrapped == background) {
            return;
        }
        window.setBackgroundDrawable(wrapped);
        if (root != null && (window.getAttributes().flags
                & WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0) {
            window.setDimAmount(material.mType == FROSTED ? 0.32f : 0.2f);
        }
    }

    public static void install(View view, boolean blur) {
        final Context context = view.getContext();
        final LightningMaterial material = get(context);
        if (material.isStock()) {
            return;
        }
        final Drawable background = view.getBackground();
        final ViewRootImpl root = blur && isBlurAvailable(context) ? rootOf(view) : null;
        final Drawable wrapped = material.wrap(context, background, root != null, root);
        if (wrapped == background) {
            return;
        }
        final int left = view.getPaddingLeft();
        final int top = view.getPaddingTop();
        final int right = view.getPaddingRight();
        final int bottom = view.getPaddingBottom();
        view.setBackground(wrapped);
        view.setPadding(left, top, right, bottom);
    }

    private static ViewRootImpl rootOf(View view) {
        final ViewParent parent = view.getRootView().getParent();
        return parent instanceof ViewRootImpl root ? root : null;
    }

    private Drawable wrap(Context context, Drawable background, boolean blurred,
            ViewRootImpl root) {
        final Drawable source = background instanceof Surface surface
                ? surface.mSource : background;
        if (source == null || source.getConstantState() == null) {
            return background;
        }
        final Drawable copy = source.getConstantState().newDrawable(context.getResources())
                .mutate();
        final GradientDrawable shape = findShape(copy);
        if (shape == null || (shape.getCornerRadius() <= 0 && shape.getCornerRadii() == null)) {
            return background;
        }
        apply(context, shape, shape.getColor().getDefaultColor(), blurred);
        final Overlay overlay = new Overlay();
        update(context, overlay, shape);
        BackgroundBlurDrawable blur = null;
        if (root != null) {
            blur = root.createBackgroundBlurDrawable();
            blur.setBlurRadius(blurRadius(Math.round(
                    WINDOW_BLUR_DP * context.getResources().getDisplayMetrics().density)));
        }
        return new Surface(source, copy, shape, overlay, blur);
    }

    private static GradientDrawable findShape(Drawable drawable) {
        if (drawable instanceof GradientDrawable shape) {
            final ColorStateList color = shape.getColor();
            return color != null && Color.alpha(color.getDefaultColor()) != 0 ? shape : null;
        }
        if (drawable instanceof DrawableWrapper wrapper) {
            return findShape(wrapper.getDrawable());
        }
        if (drawable instanceof LayerDrawable layers) {
            for (int i = 0; i < layers.getNumberOfLayers(); i++) {
                final GradientDrawable shape = findShape(layers.getDrawable(i));
                if (shape != null) {
                    return shape;
                }
            }
        }
        return null;
    }

    private void update(Context context, Overlay overlay, GradientDrawable shape) {
        final float edge = edge(context);
        overlay.update(shape, mType, edge, rimColors(context),
                rimWidthDp() * context.getResources().getDisplayMetrics().density);
    }

    private float edge(Context context) {
        return isNight(context) ? mEdge / 2f : mEdge;
    }

    private static boolean isNight(Context context) {
        return (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int white(float alpha) {
        return Color.argb(Math.round(alpha * 255), 255, 255, 255);
    }

    private static synchronized Bitmap grain() {
        if (sGrain == null) {
            final Random random = new Random(1);
            final int[] pixels = new int[64 * 64];
            for (int i = 0; i < pixels.length; i++) {
                final int shade = random.nextBoolean() ? 255 : 0;
                pixels[i] = Color.argb(random.nextInt(22), shade, shade, shade);
            }
            sGrain = Bitmap.createBitmap(pixels, 64, 64, Bitmap.Config.ARGB_8888);
        }
        return sGrain;
    }

    private static void radii(GradientDrawable shape, RectF rect, float[] out) {
        final float[] radii = shape.getCornerRadii();
        if (radii != null) {
            System.arraycopy(radii, 0, out, 0, out.length);
        } else {
            java.util.Arrays.fill(out, Math.min(shape.getCornerRadius(),
                    Math.min(rect.width(), rect.height()) / 2f));
        }
    }

    private static final class Surface extends DrawableWrapper {

        private final Drawable mSource;
        private final GradientDrawable mShape;
        private final Overlay mOverlay;
        private final BackgroundBlurDrawable mBlur;
        private final RectF mRect = new RectF();
        private final float[] mRadii = new float[8];

        Surface(Drawable source, Drawable drawable, GradientDrawable shape, Overlay overlay,
                BackgroundBlurDrawable blur) {
            super(drawable);
            mSource = source;
            mShape = shape;
            mOverlay = overlay;
            mBlur = blur;
        }

        @Override
        public void draw(Canvas canvas) {
            if (mBlur != null) {
                final Rect bounds = mShape.getBounds();
                mRect.set(bounds);
                radii(mShape, mRect, mRadii);
                mBlur.setBounds(bounds);
                mBlur.setCornerRadius(mRadii[0], mRadii[2], mRadii[6], mRadii[4]);
                mBlur.draw(canvas);
            }
            super.draw(canvas);
            mOverlay.draw(canvas);
        }

        @Override
        public boolean setVisible(boolean visible, boolean restart) {
            if (mBlur != null) {
                mBlur.setVisible(visible, restart);
            }
            return super.setVisible(visible, restart);
        }

        @Override
        public void setAlpha(int alpha) {
            mOverlay.setAlpha(alpha);
            super.setAlpha(alpha);
        }

        @Override
        public Drawable.ConstantState getConstantState() {
            return null;
        }
    }

    private static final class Overlay extends Drawable {

        private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mPath = new Path();
        private final RectF mRect = new RectF();
        private final RectF mShaded = new RectF();
        private final float[] mRadii = new float[8];
        private GradientDrawable mShape;
        private int mType;
        private float mEdge;
        private int[] mRim;
        private float mWidth;
        private int mAlpha = 255;

        Overlay() {
            mStroke.setStyle(Paint.Style.STROKE);
        }

        void update(GradientDrawable shape, int type, float edge, int[] rim, float width) {
            mShape = shape;
            mType = type;
            mEdge = edge;
            mRim = rim;
            mWidth = width;
            mShaded.setEmpty();
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            if (mType == SOLID || mShape == null || (mShape.getColor() != null
                    && Color.alpha(mShape.getColor().getDefaultColor()) == 0)) {
                return;
            }
            final Rect bounds = mShape.getBounds();
            if (bounds.isEmpty()) {
                return;
            }
            mRect.set(bounds);
            mRect.inset(mWidth / 2f, mWidth / 2f);
            radii(mShape, mRect, mRadii);
            mPath.rewind();
            mPath.addRoundRect(mRect, mRadii, Path.Direction.CW);

            if (!mRect.equals(mShaded)) {
                mShaded.set(mRect);
                rebuildShaders();
            }
            mFill.setAlpha(mAlpha);
            canvas.drawPath(mPath, mFill);

            mStroke.setAlpha(mAlpha);
            canvas.drawPath(mPath, mStroke);
        }

        private void rebuildShaders() {
            mFill.setShader(mType == FROSTED
                    ? new BitmapShader(grain(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                    : new LinearGradient(mRect.left, mRect.top, mRect.right, mRect.bottom,
                            new int[] {white(0.28f * mEdge), white(0), white(0.18f * mEdge),
                                    white(0), white(0), white(0.16f * mEdge)},
                            new float[] {0f, 0.25f, 0.37f, 0.48f, 0.75f, 1f},
                            Shader.TileMode.CLAMP));
            mStroke.setStrokeWidth(mWidth);
            mStroke.setShader(new LinearGradient(mRect.left, mRect.top, mRect.right, mRect.bottom,
                    mRim, null, Shader.TileMode.CLAMP));
        }

        @Override
        public void setAlpha(int alpha) {
            mAlpha = alpha;
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            mFill.setColorFilter(colorFilter);
            mStroke.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
