/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.wm.shell.lightningworkspace;

import android.content.Context;
import android.content.pm.LauncherActivityInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import com.android.internal.lightning.LightningMaterial;
import com.android.wm.shell.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class WorkspaceViews {

    static final class Entry {
        final int taskId;
        final CharSequence label;
        final Drawable icon;
        final Bitmap thumbnail;
        final boolean pinned;

        Entry(int taskId, CharSequence label, Drawable icon, Bitmap thumbnail, boolean pinned) {
            this.taskId = taskId;
            this.label = label;
            this.icon = icon;
            this.thumbnail = thumbnail;
            this.pinned = pinned;
        }
    }

    static final class Recent {
        final LauncherActivityInfo app;
        final Bitmap thumbnail;

        Recent(LauncherActivityInfo app, Bitmap thumbnail) {
            this.app = app;
            this.thumbnail = thumbnail;
        }
    }

    interface Callback {
        void onSwap(int taskId);
        void onPin(int taskId);
        void onMinimise();
        void onClose(int taskId);
        void onRemove(int taskId);
        void onReorder(int taskId, int target);
        void onReplace(int taskId);
        void onFloat(int taskId);
        void onAdd();
        void onExit();
        void onLayout();
        void onRestore();
        void onPick(LauncherActivityInfo app);
        void onDismissPicker();
        void onReopen();
        void onGuideDone();
    }

    private final Context mContext;
    private final WindowManager mWindowManager;
    private final Callback mCallback;
    private FrameLayout mBar;
    private FrameLayout mHeader;
    private FrameLayout mStrip;
    private FrameLayout mHandle;
    private FrameLayout mPicker;
    private FrameLayout mMenu;
    private FrameLayout mHint;
    private FrameLayout mGuide;
    private boolean mCanFloat;

    WorkspaceViews(Context context, Callback callback) {
        mContext = context;
        mWindowManager = context.getSystemService(WindowManager.class);
        mCallback = callback;
    }

    void showWorkspace(List<Entry> entries, boolean canFloat, boolean canAdd, Rect main,
            Rect strip, boolean row, Rect bar) {
        hideHandle();
        mCanFloat = canFloat;
        mBar = show(mBar, bar(entries.size()), bar,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, "LightningWorkspaceBar");
        mHeader = show(mHeader, header(entries.get(0)),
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
        material(column);
        final int count = Math.min(4, entries.size());
        for (int i = 0; i < count; i++) {
            final ImageView icon = icon(entries.get(i).icon);
            final LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(dp(38), dp(38));
            params.topMargin = i == 0 ? 0 : dp(6);
            column.addView(icon, params);
        }
        final TextView total = text(String.valueOf(entries.size()), 12, onPrimary());
        total.setGravity(Gravity.CENTER);
        total.setBackground(ripple(primary(), dp(11)));
        final LinearLayout.LayoutParams totalParams = new LinearLayout.LayoutParams(dp(22), dp(22));
        totalParams.topMargin = dp(8);
        totalParams.gravity = Gravity.CENTER_HORIZONTAL;
        column.addView(total, totalParams);
        column.setContentDescription(mContext.getString(R.string.lightning_workspace_open));
        column.setOnClickListener(v -> mCallback.onRestore());
        final int width = dp(54);
        final int height = dp(20 + count * 44 + 30);
        final int left = right ? screenWidth - width : 0;
        final int bottom = screenHeight - dp(180);
        mHandle = show(mHandle, column, new Rect(left, bottom - height, left + width, bottom),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, "LightningWorkspaceHandle");
    }

    void showPicker(List<LauncherActivityInfo> apps, List<String> open, List<Recent> recents,
            boolean canReopen, int count, int max, int screenWidth, int screenHeight) {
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
        material(sheet);
        sheet.addView(text(mContext.getString(R.string.lightning_workspace_add_title), 20,
                onSurface()));
        sheet.addView(text(mContext.getString(R.string.lightning_workspace_count, count, max), 13,
                onSurface()));
        if (canReopen) {
            final TextView reopen = text(mContext.getString(R.string.lightning_workspace_reopen),
                    14, onPrimary());
            reopen.setGravity(Gravity.CENTER);
            reopen.setBackground(ripple(primary(), dp(22)));
            reopen.setOnClickListener(v -> mCallback.onReopen());
            final LinearLayout.LayoutParams reopenParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
            reopenParams.topMargin = dp(12);
            sheet.addView(reopen, reopenParams);
        }
        final EditText search = new EditText(mContext);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setHint(R.string.lightning_workspace_search);
        search.setTextColor(onSurface());
        search.setHintTextColor((onSurface() & 0x00ffffff) | 0x99000000);
        search.setPadding(dp(16), 0, dp(16), 0);
        search.setBackground(ripple(0x22808080, dp(24)));
        final LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        searchParams.topMargin = dp(12);
        sheet.addView(search, searchParams);
        final LinearLayout recent = new LinearLayout(mContext);
        recent.setOrientation(LinearLayout.VERTICAL);
        if (!recents.isEmpty()) {
            recent.addView(section(R.string.lightning_workspace_recent));
            final LinearLayout row = new LinearLayout(mContext);
            for (int i = 0; i < 4; i++) {
                final LinearLayout.LayoutParams params =
                        new LinearLayout.LayoutParams(0, dp(128), 1);
                params.leftMargin = i == 0 ? 0 : dp(10);
                row.addView(i < recents.size() ? recentItem(recents.get(i))
                        : new View(mContext), params);
            }
            recent.addView(row);
        }
        sheet.addView(recent);
        sheet.addView(section(R.string.lightning_workspace_all_apps));
        final Apps adapter = new Apps(apps, open);
        final GridView grid = new GridView(mContext);
        grid.setNumColumns(4);
        grid.setVerticalSpacing(dp(18));
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) ->
                mCallback.onPick(adapter.getItem(position)));
        sheet.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                recent.setVisibility(s.length() == 0 ? View.VISIBLE : View.GONE);
                adapter.filter(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
        scrim.addView(sheet, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                screenHeight * 4 / 5, Gravity.BOTTOM));
        final boolean created = mPicker == null;
        mPicker = show(mPicker, scrim, new Rect(0, 0, screenWidth, screenHeight), 0,
                "LightningWorkspaceAdd");
        final WindowManager.LayoutParams pickerParams =
                (WindowManager.LayoutParams) mPicker.getLayoutParams();
        pickerParams.height = WindowManager.LayoutParams.MATCH_PARENT;
        pickerParams.setFitInsetsTypes(WindowInsets.Type.ime());
        mWindowManager.updateViewLayout(mPicker, pickerParams);
        if (created) {
            mPicker.findOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, mCallback::onDismissPicker);
        }
    }

    private TextView section(int label) {
        final TextView view = text(mContext.getString(label), 12, primary());
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0, dp(14), 0, dp(10));
        return view;
    }

    private View recentItem(Recent item) {
        final LinearLayout column = new LinearLayout(mContext);
        column.setOrientation(LinearLayout.VERTICAL);
        final ImageView preview = new ImageView(mContext);
        preview.setBackground(ripple(0x22808080, dp(16)));
        preview.setClipToOutline(true);
        if (item.thumbnail != null) {
            preview.setImageBitmap(item.thumbnail);
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        } else {
            preview.setImageDrawable(item.app.getBadgedIcon(0));
            preview.setPadding(dp(16), dp(16), dp(16), dp(16));
        }
        column.addView(preview, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        final TextView name = text(item.app.getLabel(), 12, onSurface());
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(4), 0, 0);
        column.addView(name);
        column.setContentDescription(item.app.getLabel());
        column.setOnClickListener(v -> mCallback.onPick(item.app));
        return column;
    }

    boolean isPickerShowing() {
        return mPicker != null;
    }

    void hidePicker() {
        mPicker = remove(mPicker);
    }

    void hideWorkspace() {
        hideMenu();
        hideGuide();
        mBar = remove(mBar);
        mHeader = remove(mHeader);
        mStrip = remove(mStrip);
    }

    void hideHandle() {
        mHandle = remove(mHandle);
    }

    void hideAll() {
        hidePopups();
        hideWorkspace();
        hideHandle();
    }

    private View header(Entry entry) {
        final boolean pinned = entry.pinned;
        final LinearLayout bar = new LinearLayout(mContext);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), 0, dp(4), 0);
        final GradientDrawable background = new GradientDrawable();
        background.setColor(surface());
        final float r = dp(WorkspaceLayout.RADIUS_DP);
        background.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        bar.setBackground(background);
        material(bar);
        bar.addView(icon(entry.icon), new LinearLayout.LayoutParams(dp(28), dp(28)));
        final TextView name = text(entry.label, 13, onSurface());
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setPadding(dp(8), 0, 0, 0);
        bar.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final ImageView pin = button(R.drawable.lightning_workspace_pin,
                pinned ? R.string.lightning_workspace_unpin : R.string.lightning_workspace_pin,
                v -> mCallback.onPin(entry.taskId));
        if (pinned) {
            pin.setImageTintList(ColorStateList.valueOf(primary()));
        }
        bar.addView(pin, new LinearLayout.LayoutParams(dp(40), dp(44)));
        bar.addView(button(R.drawable.lightning_workspace_close,
                R.string.lightning_workspace_close,
                v -> mCallback.onClose(entry.taskId)),
                new LinearLayout.LayoutParams(dp(40), dp(44)));
        return bar;
    }

    private View bar(int count) {
        final LinearLayout bar = new LinearLayout(mContext);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        final TextView title = text(mContext.getString(R.string.lightning_workspace_bar, count),
                13, onSurface());
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(14), 0, dp(14), 0);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setBackground(ripple(surface(), dp(18)));
        material(title);
        final FrameLayout chip = new FrameLayout(mContext);
        chip.addView(title, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(36), Gravity.CENTER_VERTICAL | Gravity.START));
        bar.addView(chip, new LinearLayout.LayoutParams(0, dp(44), 1));
        bar.addView(barButton(R.drawable.lightning_workspace_layout,
                R.string.lightning_workspace_layout, v -> mCallback.onLayout()));
        bar.addView(barButton(R.drawable.lightning_workspace_minimise,
                R.string.lightning_workspace_minimise, v -> mCallback.onMinimise()));
        final View exit = barButton(R.drawable.lightning_workspace_close,
                R.string.lightning_workspace_exit, v -> mCallback.onExit());
        ((ImageView) exit).setImageTintList(ColorStateList.valueOf(onPrimary()));
        exit.setBackground(ripple(primary(), dp(20)));
        bar.addView(exit);
        return bar;
    }

    private ImageView barButton(int image, int description, View.OnClickListener listener) {
        final ImageView view = button(image, description, listener);
        view.setBackground(ripple(surface(), dp(20)));
        material(view);
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(40), dp(40));
        params.leftMargin = dp(8);
        view.setLayoutParams(params);
        return view;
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
            final View card = card(entry);
            card.setOnClickListener(v -> mCallback.onSwap(entry.taskId));
            card.setOnLongClickListener(v -> {
                showMenu(v, entry);
                return true;
            });
            card.setOnTouchListener(new CardTouch(entry, i, entries.size() - 1, row,
                    (row ? cardWidth + dp(7) : cardHeight + dp(12))));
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

    private View card(Entry entry) {
        final FrameLayout card = new FrameLayout(mContext);
        card.setBackground(ripple(surface(), dp(18)));
        material(card);
        card.setClipToOutline(true);
        if (entry.thumbnail != null) {
            final ImageView preview = new ImageView(mContext);
            preview.setImageBitmap(entry.thumbnail);
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(preview);
            card.addView(icon(entry.icon), new FrameLayout.LayoutParams(dp(22), dp(22),
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        } else {
            final LinearLayout column = new LinearLayout(mContext);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(Gravity.CENTER);
            column.addView(icon(entry.icon), new LinearLayout.LayoutParams(dp(34), dp(34)));
            final TextView name = text(entry.label, 10, onSurface());
            name.setGravity(Gravity.CENTER);
            name.setPadding(dp(4), dp(6), dp(4), 0);
            column.addView(name);
            card.addView(column);
        }
        if (entry.pinned) {
            final ImageView badge = new ImageView(mContext);
            badge.setImageResource(R.drawable.lightning_workspace_pin);
            badge.setImageTintList(ColorStateList.valueOf(onPrimary()));
            badge.setBackground(ripple(primary(), dp(9)));
            badge.setPadding(dp(3), dp(3), dp(3), dp(3));
            card.addView(badge, new FrameLayout.LayoutParams(dp(18), dp(18),
                    Gravity.TOP | Gravity.END));
        }
        card.setContentDescription(mContext.getString(
                R.string.lightning_workspace_switch, entry.label));
        return card;
    }

    private void showMenu(View anchor, Entry entry) {
        final int[] location = new int[2];
        anchor.getLocationOnScreen(location);
        final Rect screen = mWindowManager.getMaximumWindowMetrics().getBounds();
        final FrameLayout scrim = new FrameLayout(mContext);
        scrim.setBackgroundColor(0x44000000);
        scrim.setOnClickListener(v -> hideMenu());
        final LinearLayout menu = new LinearLayout(mContext);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setClickable(true);
        menu.setPadding(dp(8), dp(8), dp(8), dp(8));
        menu.setBackground(ripple(surface(), dp(26)));
        material(menu);
        final TextView title = text(entry.label, 12, onSurface());
        title.setPadding(dp(12), dp(8), dp(12), dp(8));
        menu.addView(title);
        menuItem(menu, R.string.lightning_workspace_make_main,
                () -> mCallback.onSwap(entry.taskId));
        menuItem(menu, entry.pinned ? R.string.lightning_workspace_unpin
                : R.string.lightning_workspace_pin, () -> mCallback.onPin(entry.taskId));
        menuItem(menu, R.string.lightning_workspace_replace,
                () -> mCallback.onReplace(entry.taskId));
        if (mCanFloat) {
            menuItem(menu, R.string.lightning_workspace_float,
                    () -> mCallback.onFloat(entry.taskId));
        }
        menuItem(menu, R.string.lightning_workspace_close,
                () -> mCallback.onClose(entry.taskId));
        final TextView hint = text(mContext.getString(R.string.lightning_workspace_menu_hint), 12,
                Color.WHITE);
        hint.setGravity(Gravity.CENTER);
        scrim.addView(hint, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(40), Gravity.BOTTOM));
        final int width = dp(230);
        final int height = dp(mCanFloat ? 292 : 244);
        final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        final boolean onRight = location[0] > screen.width() / 2;
        params.leftMargin = Math.max(dp(8), Math.min(screen.width() - width - dp(8),
                onRight ? location[0] - width - dp(8) : location[0] + anchor.getWidth() + dp(8)));
        params.topMargin = Math.max(dp(40), Math.min(screen.height() - height - dp(48),
                location[1]));
        scrim.addView(menu, params);
        mMenu = show(mMenu, scrim, screen, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                "LightningWorkspaceMenu");
    }

    private void menuItem(LinearLayout menu, int label, Runnable action) {
        final TextView item = text(mContext.getString(label), 14, onSurface());
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(14), 0, dp(14), 0);
        item.setBackground(ripple(Color.TRANSPARENT, dp(18)));
        item.setOnClickListener(v -> {
            hideMenu();
            action.run();
        });
        menu.addView(item, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48)));
    }

    void hideMenu() {
        mMenu = remove(mMenu);
    }

    void showHint() {
        final Rect screen = mWindowManager.getMaximumWindowMetrics().getBounds();
        final TextView pill = text(mContext.getString(R.string.lightning_workspace_release), 14,
                onSurface());
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(18), 0, dp(18), 0);
        pill.setBackground(ripple(surface(), dp(22)));
        material(pill);
        final FrameLayout content = new FrameLayout(mContext);
        final GradientDrawable glow = new GradientDrawable();
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientRadius(dp(220));
        glow.setGradientCenter(.5f, 1f);
        glow.setColors(new int[] {(primary() & 0x00ffffff) | 0x66000000, Color.TRANSPARENT});
        content.setBackground(glow);
        final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(44),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        params.bottomMargin = dp(40);
        content.addView(pill, params);
        mHint = show(mHint, content, screen, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, "LightningWorkspaceHint");
    }

    void hideHint() {
        mHint = remove(mHint);
    }

    void showGuide() {
        if (mGuide != null) {
            return;
        }
        final Rect screen = mWindowManager.getMaximumWindowMetrics().getBounds();
        final FrameLayout scrim = new FrameLayout(mContext);
        scrim.setBackgroundColor(0x66000000);
        scrim.setClickable(true);
        final LinearLayout card = new LinearLayout(mContext);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(24), dp(22), dp(24), dp(16));
        card.setBackground(ripple(surface(), dp(28)));
        material(card);
        final TextView title = text(mContext.getString(R.string.lightning_workspace_guide_title),
                18, onSurface());
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);
        final TextView body = text(mContext.getString(R.string.lightning_workspace_guide_body),
                14, onSurface());
        body.setSingleLine(false);
        body.setPadding(0, dp(12), 0, dp(16));
        card.addView(body);
        final TextView done = text(mContext.getString(R.string.lightning_workspace_guide_done), 14,
                onPrimary());
        done.setGravity(Gravity.CENTER);
        done.setBackground(ripple(primary(), dp(22)));
        done.setOnClickListener(v -> mCallback.onGuideDone());
        card.addView(done, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)));
        final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        params.leftMargin = dp(28);
        params.rightMargin = dp(28);
        scrim.addView(card, params);
        mGuide = show(mGuide, scrim, screen, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                "LightningWorkspaceGuide");
    }

    void hideGuide() {
        mGuide = remove(mGuide);
    }

    private void material(View view) {
        view.post(() -> LightningMaterial.install(view, true));
    }

    void hidePopups() {
        hideMenu();
        hideGuide();
        hideHint();
        hidePicker();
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

    private int primary() {
        return mContext.getColor(isNight() ? android.R.color.system_primary_dark
                : android.R.color.system_primary_light);
    }

    private int onPrimary() {
        return mContext.getColor(isNight() ? android.R.color.system_on_primary_dark
                : android.R.color.system_on_primary_light);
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
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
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

    private final class CardTouch implements View.OnTouchListener {
        private final Entry mEntry;
        private final int mIndex;
        private final int mCount;
        private final boolean mRow;
        private final int mStep;
        private float mDownX;
        private float mDownY;
        private boolean mMoved;
        private boolean mLongPressed;
        private boolean mSwiping;
        private Runnable mLongPress;

        CardTouch(Entry entry, int index, int count, boolean row, int step) {
            mEntry = entry;
            mIndex = index;
            mCount = count;
            mRow = row;
            mStep = step;
        }

        @Override
        public boolean onTouch(View view, MotionEvent event) {
            final float dx = event.getRawX() - mDownX;
            final float dy = event.getRawY() - mDownY;
            final float along = mRow ? dx : dy;
            final float across = mRow ? dy : dx;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    mDownX = event.getRawX();
                    mDownY = event.getRawY();
                    mMoved = false;
                    mLongPressed = false;
                    mSwiping = false;
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                    view.setPressed(true);
                    mLongPress = () -> {
                        mLongPressed = true;
                        view.performLongClick();
                    };
                    view.postDelayed(mLongPress, ViewConfiguration.getLongPressTimeout());
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (!mMoved && Math.hypot(dx, dy)
                            > ViewConfiguration.get(mContext).getScaledTouchSlop()) {
                        mMoved = true;
                        view.removeCallbacks(mLongPress);
                        view.setPressed(false);
                        if (mLongPressed) {
                            hideMenu();
                        } else if (Math.abs(across) > Math.abs(along) && (!mRow || dy < 0)) {
                            mSwiping = true;
                        } else {
                            view.getParent().requestDisallowInterceptTouchEvent(false);
                        }
                    }
                    if (mSwiping) {
                        final float size = mRow ? view.getHeight() : view.getWidth();
                        move(view, 0, across);
                        view.setAlpha(Math.max(.2f, 1f - Math.abs(across) / size));
                    } else if (mMoved && mLongPressed) {
                        move(view, along, 0);
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    view.removeCallbacks(mLongPress);
                    view.setPressed(false);
                    if (mSwiping) {
                        if (Math.abs(across) > (mRow ? view.getHeight() : view.getWidth()) * .4f) {
                            mCallback.onRemove(mEntry.taskId);
                        } else {
                            reset(view);
                        }
                    } else if (mMoved && mLongPressed) {
                        reset(view);
                        final int target = Math.max(1, Math.min(mCount,
                                mIndex + Math.round(along / mStep)));
                        mCallback.onReorder(mEntry.taskId, target);
                    } else if (!mMoved && !mLongPressed) {
                        view.performClick();
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    view.removeCallbacks(mLongPress);
                    view.setPressed(false);
                    reset(view);
                    break;
                default:
                    break;
            }
            return true;
        }

        private void move(View view, float along, float across) {
            view.setTranslationX(mRow ? along : across);
            view.setTranslationY(mRow ? across : along);
        }

        private void reset(View view) {
            move(view, 0, 0);
            view.setAlpha(1f);
        }
    }

    private final class Apps extends BaseAdapter {
        private final List<LauncherActivityInfo> mAll;
        private final ArrayList<LauncherActivityInfo> mApps;
        private final ArrayList<String> mOpen;

        Apps(List<LauncherActivityInfo> apps, List<String> open) {
            mAll = apps;
            mApps = new ArrayList<>(apps);
            mOpen = new ArrayList<>(open);
        }

        void filter(String query) {
            final String needle = query.trim().toLowerCase(Locale.getDefault());
            mApps.clear();
            for (LauncherActivityInfo app : mAll) {
                if (app.getLabel().toString().toLowerCase(Locale.getDefault()).contains(needle)) {
                    mApps.add(app);
                }
            }
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return mApps.size();
        }

        @Override
        public LauncherActivityInfo getItem(int position) {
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
