/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.wm.shell.lightningworkspace;

import android.content.Context;
import android.content.pm.LauncherActivityInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import com.android.wm.shell.R;

import java.util.ArrayList;
import java.util.List;

final class WorkspaceViews {

    static final class Entry {
        final int taskId;
        final CharSequence label;
        final Drawable icon;

        Entry(int taskId, CharSequence label, Drawable icon) {
            this.taskId = taskId;
            this.label = label;
            this.icon = icon;
        }
    }

    interface Callback {
        void onSwap(int taskId);
        void onPin();
        void onMinimise();
        void onClose();
        void onAdd();
        void onRestore();
        void onPick(LauncherActivityInfo app);
        void onDismissPicker();
    }

    private final Context mContext;
    private final WindowManager mWindowManager;
    private final Callback mCallback;
    private FrameLayout mHeader;
    private FrameLayout mStrip;
    private FrameLayout mHandle;
    private FrameLayout mPicker;

    WorkspaceViews(Context context, Callback callback) {
        mContext = context;
        mWindowManager = context.getSystemService(WindowManager.class);
        mCallback = callback;
    }

    void showWorkspace(List<Entry> entries, boolean pinned, boolean canAdd, Rect main, Rect strip,
            boolean row) {
        hideHandle();
        mHeader = show(mHeader, header(entries.get(0), pinned),
                new Rect(main.left, main.top, main.right,
                        main.top + dp(WorkspaceLayout.HEADER_DP)),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, "LightningWorkspaceHeader");
        mStrip = show(mStrip, strip(entries, canAdd, row), strip,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, "LightningWorkspaceApps");
    }

    void showHandle(List<Entry> entries, boolean right, int screenWidth, int screenHeight) {
        hideWorkspace();
        final LinearLayout column = new LinearLayout(mContext);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(8), dp(10), dp(8), dp(10));
        final GradientDrawable background = new GradientDrawable();
        background.setColor(0xbb000000);
        final float r = dp(28);
        background.setCornerRadii(right ? new float[] {r, r, 0, 0, 0, 0, r, r}
                : new float[] {0, 0, r, r, r, r, 0, 0});
        column.setBackground(background);
        final int count = Math.min(4, entries.size());
        for (int i = 0; i < count; i++) {
            final ImageView icon = icon(entries.get(i).icon);
            final LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(dp(38), dp(38));
            params.topMargin = i == 0 ? 0 : dp(6);
            column.addView(icon, params);
        }
        column.setContentDescription(mContext.getString(R.string.lightning_workspace_open));
        column.setOnClickListener(v -> mCallback.onRestore());
        final int width = dp(54);
        final int height = dp(20 + count * 44);
        final int left = right ? screenWidth - width : 0;
        final int bottom = screenHeight - dp(180);
        mHandle = show(mHandle, column, new Rect(left, bottom - height, left + width, bottom),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, "LightningWorkspaceHandle");
    }

    void showPicker(List<LauncherActivityInfo> apps, List<String> open, int count, int max,
            int screenWidth, int screenHeight) {
        final FrameLayout scrim = new FrameLayout(mContext);
        scrim.setBackgroundColor(0x66000000);
        scrim.setOnClickListener(v -> mCallback.onDismissPicker());
        final LinearLayout sheet = new LinearLayout(mContext);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setClickable(true);
        sheet.setPadding(dp(18), dp(20), dp(18), dp(24));
        final GradientDrawable background = new GradientDrawable();
        background.setColor(surface());
        final float r = dp(40);
        background.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(background);
        sheet.addView(text(mContext.getString(R.string.lightning_workspace_add_title), 20,
                onSurface()));
        sheet.addView(text(mContext.getString(R.string.lightning_workspace_count, count, max), 13,
                onSurface()));
        final GridView grid = new GridView(mContext);
        grid.setNumColumns(4);
        grid.setVerticalSpacing(dp(18));
        grid.setAdapter(new Apps(apps, open));
        grid.setOnItemClickListener((parent, view, position, id) ->
                mCallback.onPick(apps.get(position)));
        final LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        gridParams.topMargin = dp(18);
        sheet.addView(grid, gridParams);
        scrim.addView(sheet, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                screenHeight * 3 / 5, Gravity.BOTTOM));
        final boolean created = mPicker == null;
        mPicker = show(mPicker, scrim, new Rect(0, 0, screenWidth, screenHeight), 0,
                "LightningWorkspaceAdd");
        if (created) {
            mPicker.findOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, mCallback::onDismissPicker);
        }
    }

    boolean isPickerShowing() {
        return mPicker != null;
    }

    void hidePicker() {
        mPicker = remove(mPicker);
    }

    void hideWorkspace() {
        mHeader = remove(mHeader);
        mStrip = remove(mStrip);
    }

    void hideHandle() {
        mHandle = remove(mHandle);
    }

    void hideAll() {
        hidePicker();
        hideWorkspace();
        hideHandle();
    }

    private View header(Entry entry, boolean pinned) {
        final LinearLayout bar = new LinearLayout(mContext);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), 0, dp(4), 0);
        final GradientDrawable background = new GradientDrawable();
        background.setColor(surface());
        final float r = dp(WorkspaceLayout.RADIUS_DP);
        background.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        bar.setBackground(background);
        bar.addView(icon(entry.icon), new LinearLayout.LayoutParams(dp(28), dp(28)));
        final TextView name = text(entry.label, 13, onSurface());
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setPadding(dp(8), 0, 0, 0);
        bar.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final ImageView pin = button(R.drawable.lightning_workspace_pin,
                pinned ? R.string.lightning_workspace_unpin : R.string.lightning_workspace_pin,
                v -> mCallback.onPin());
        if (pinned) {
            pin.setImageTintList(ColorStateList.valueOf(mContext.getColor(isNight()
                    ? android.R.color.system_primary_dark
                    : android.R.color.system_primary_light)));
        }
        bar.addView(pin, new LinearLayout.LayoutParams(dp(40), dp(44)));
        bar.addView(button(R.drawable.lightning_workspace_minimise,
                R.string.lightning_workspace_minimise, v -> mCallback.onMinimise()),
                new LinearLayout.LayoutParams(dp(40), dp(44)));
        bar.addView(button(R.drawable.lightning_workspace_close,
                R.string.lightning_workspace_close, v -> mCallback.onClose()),
                new LinearLayout.LayoutParams(dp(40), dp(44)));
        return bar;
    }

    private View strip(List<Entry> entries, boolean canAdd, boolean row) {
        final LinearLayout cards = new LinearLayout(mContext);
        cards.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        final int cardWidth = row
                ? (mWindowManager.getMaximumWindowMetrics().getBounds().width()
                        - 2 * dp(WorkspaceLayout.MARGIN_DP) - 3 * dp(7)) / 4
                : dp(WorkspaceLayout.CARD_WIDTH_DP);
        final int cardHeight = dp(row ? WorkspaceLayout.ROW_HEIGHT_DP
                : WorkspaceLayout.CARD_HEIGHT_DP);
        for (int i = 1; i < entries.size(); i++) {
            final Entry entry = entries.get(i);
            final LinearLayout card = new LinearLayout(mContext);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER);
            card.setBackground(ripple(surface(), dp(18)));
            card.addView(icon(entry.icon), new LinearLayout.LayoutParams(dp(34), dp(34)));
            final TextView name = text(entry.label, 10, onSurface());
            name.setGravity(Gravity.CENTER);
            name.setPadding(dp(4), dp(6), dp(4), 0);
            card.addView(name);
            card.setContentDescription(mContext.getString(
                    R.string.lightning_workspace_switch, entry.label));
            card.setOnClickListener(v -> mCallback.onSwap(entry.taskId));
            cards.addView(card, spaced(cardWidth, cardHeight, i - 1, row));
        }
        if (canAdd) {
            final ImageView add = button(R.drawable.lightning_workspace_add,
                    R.string.lightning_workspace_add_title, v -> mCallback.onAdd());
            add.setImageTintList(ColorStateList.valueOf(Color.WHITE));
            add.setBackground(ripple(0x55000000, dp(20)));
            cards.addView(add, spaced(row ? cardWidth : dp(WorkspaceLayout.CARD_WIDTH_DP),
                    row ? cardHeight : dp(WorkspaceLayout.CARD_WIDTH_DP), entries.size() - 1,
                    row));
        }
        if (row) {
            return cards;
        }
        final ScrollView scroll = new ScrollView(mContext);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(cards);
        return scroll;
    }

    private LinearLayout.LayoutParams spaced(int width, int height, int index, boolean row) {
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        if (index > 0) {
            if (row) {
                params.leftMargin = dp(7);
            } else {
                params.topMargin = dp(12);
            }
        }
        return params;
    }

    private ImageView icon(Drawable drawable) {
        final ImageView view = new ImageView(mContext);
        view.setImageDrawable(drawable);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    private ImageView button(int image, int description, View.OnClickListener listener) {
        final ImageView view = new ImageView(mContext);
        view.setImageResource(image);
        view.setImageTintList(ColorStateList.valueOf(onSurface()));
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setBackground(ripple(Color.TRANSPARENT, dp(16)));
        view.setContentDescription(mContext.getString(description));
        view.setOnClickListener(listener);
        return view;
    }

    private RippleDrawable ripple(int color, int radius) {
        final GradientDrawable content = new GradientDrawable();
        content.setColor(color);
        content.setCornerRadius(radius);
        final GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(radius);
        return new RippleDrawable(ColorStateList.valueOf(0x33808080), content, mask);
    }

    private TextView text(CharSequence value, int size, int color) {
        final TextView view = new TextView(mContext);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    private boolean isNight() {
        return (mContext.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private int surface() {
        return mContext.getColor(isNight() ? android.R.color.system_surface_container_dark
                : android.R.color.system_surface_container_light);
    }

    private int onSurface() {
        return mContext.getColor(isNight() ? android.R.color.system_on_surface_dark
                : android.R.color.system_on_surface_light);
    }

    private int dp(float value) {
        return Math.round(value * mContext.getResources().getDisplayMetrics().density);
    }

    private FrameLayout show(FrameLayout window, View content, Rect bounds, int flags,
            String title) {
        final WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                bounds.width(), bounds.height(),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.x = bounds.left;
        params.y = bounds.top;
        params.setFitInsetsTypes(0);
        params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        params.privateFlags |= WindowManager.LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS;
        params.setTrustedOverlay();
        params.setTitle(title);
        if (window == null) {
            final FrameLayout created = new FrameLayout(mContext);
            created.addView(content);
            mWindowManager.addView(created, params);
            return created;
        }
        window.removeAllViews();
        window.addView(content);
        mWindowManager.updateViewLayout(window, params);
        return window;
    }

    private FrameLayout remove(FrameLayout window) {
        if (window != null) {
            mWindowManager.removeViewImmediate(window);
        }
        return null;
    }

    private final class Apps extends BaseAdapter {
        private final List<LauncherActivityInfo> mApps;
        private final ArrayList<String> mOpen;

        Apps(List<LauncherActivityInfo> apps, List<String> open) {
            mApps = apps;
            mOpen = new ArrayList<>(open);
        }

        @Override
        public int getCount() {
            return mApps.size();
        }

        @Override
        public Object getItem(int position) {
            return mApps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            final LauncherActivityInfo app = mApps.get(position);
            final LinearLayout item = new LinearLayout(mContext);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.addView(icon(app.getBadgedIcon(0)),
                    new LinearLayout.LayoutParams(dp(56), dp(56)));
            final TextView name = text(app.getLabel(), 12, onSurface());
            name.setGravity(Gravity.CENTER);
            name.setPadding(0, dp(6), 0, 0);
            item.addView(name);
            item.setAlpha(mOpen.contains(app.getComponentName().getPackageName()) ? .35f : 1f);
            return item;
        }
    }
}
