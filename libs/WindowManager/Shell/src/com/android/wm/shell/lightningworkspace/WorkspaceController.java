/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.wm.shell.lightningworkspace;

import static android.app.ActivityTaskManager.INVALID_TASK_ID;
import static android.app.WindowConfiguration.ACTIVITY_TYPE_HOME;
import static android.app.WindowConfiguration.ACTIVITY_TYPE_RECENTS;
import static android.app.WindowConfiguration.ACTIVITY_TYPE_STANDARD;
import static android.app.WindowConfiguration.WINDOWING_MODE_FULLSCREEN;
import static android.app.WindowConfiguration.WINDOWING_MODE_MULTI_WINDOW;
import static android.app.WindowConfiguration.WINDOWING_MODE_UNDEFINED;
import static android.view.Display.DEFAULT_DISPLAY;
import static android.view.WindowManager.TRANSIT_CHANGE;
import static android.view.WindowManager.TRANSIT_OPEN;
import static android.view.WindowManager.TRANSIT_TO_FRONT;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.app.ActivityManager.RunningTaskInfo;
import android.app.ActivityOptions;
import android.app.ActivityTaskManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.IBinder;
import android.os.UserHandle;
import android.util.Slog;
import android.util.SparseArray;
import android.view.SurfaceControl;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.Toast;
import android.window.TaskAppearedInfo;
import android.window.TaskCreationParams;
import android.window.TaskPropertiesRequest;
import android.window.TransitionInfo;
import android.window.TransitionRequestInfo;
import android.window.WindowContainerToken;
import android.window.WindowContainerTransaction;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.wm.shell.R;
import com.android.wm.shell.ShellTaskOrganizer;
import com.android.wm.shell.common.DisplayController;
import com.android.wm.shell.common.DisplayLayout;
import com.android.wm.shell.dagger.WMSingleton;
import com.android.wm.shell.shared.annotations.ShellMainThread;
import com.android.wm.shell.sysui.KeyguardChangeListener;
import com.android.wm.shell.sysui.ShellController;
import com.android.wm.shell.sysui.ShellInit;
import com.android.wm.shell.sysui.UserChangeListener;
import com.android.wm.shell.transition.Transitions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import javax.inject.Inject;

@WMSingleton
public class WorkspaceController implements ShellTaskOrganizer.TaskListener,
        Transitions.TransitionHandler, Transitions.TransitionObserver, WorkspaceViews.Callback {

    private static final String TAG = "LightningWorkspace";

    private static final int STATE_CLOSED = 0;
    private static final int STATE_OPEN = 1;
    private static final int STATE_MINIMISED = 2;

    private final Context mContext;
    private final ShellTaskOrganizer mTaskOrganizer;
    private final Transitions mTransitions;
    private final DisplayController mDisplayController;
    private final ShellController mShellController;
    private final Handler mHandler;

    private final ArrayList<RunningTaskInfo> mMembers = new ArrayList<>();
    private final SparseArray<SurfaceControl> mLeashes = new SparseArray<>();
    private final HashMap<IBinder, Boolean> mOwnTransitions = new HashMap<>();
    private final Rect mMainBounds = new Rect();
    private final Rect mTaskBounds = new Rect();

    private WorkspaceSettings mSettings;
    private WorkspaceViews mViews;
    private WorkspaceGesture mGesture;
    private RunningTaskInfo mRoot;
    private RunningTaskInfo mFocused;
    private ComponentName mPinned;
    private int mState = STATE_CLOSED;
    private boolean mKeyguardShowing;

    @Inject
    public WorkspaceController(Context context, ShellInit shellInit,
            ShellTaskOrganizer taskOrganizer, Transitions transitions,
            DisplayController displayController, ShellController shellController,
            @ShellMainThread Handler handler) {
        mContext = context;
        mTaskOrganizer = taskOrganizer;
        mTransitions = transitions;
        mDisplayController = displayController;
        mShellController = shellController;
        mHandler = handler;
        if (Transitions.ENABLE_SHELL_TRANSITIONS) {
            shellInit.addInitCallback(this::onInit, this);
        }
    }

    private void onInit() {
        mSettings = new WorkspaceSettings(mContext);
        mViews = new WorkspaceViews(mContext, this);
        mGesture = new WorkspaceGesture(mContext, this::open);
        final TaskCreationParams params = new TaskCreationParams.Builder()
                .setName("LightningWorkspace")
                .setDisplayId(DEFAULT_DISPLAY)
                .setWindowingMode(WINDOWING_MODE_MULTI_WINDOW)
                .setOnTop(false)
                .setTaskPropertiesRequest(new TaskPropertiesRequest()
                        .setDisallowOverrideWindowingModeForChildren(true)
                        .setInterceptBackPressedOnTaskRoot(true)
                        .setDisableLaunchAdjacent(true))
                .build();
        final TaskAppearedInfo root = mTaskOrganizer.createTask(params, this);
        if (root == null) {
            Slog.e(TAG, "Failed to create root task");
            return;
        }
        mRoot = root.getTaskInfo();
        mTransitions.addHandler(this);
        mTransitions.registerObserver(this);
        mTaskOrganizer.addFocusListener(task -> {
            if (task.isFocused) {
                mFocused = task;
            }
        });
        mDisplayController.addDisplayWindowListener(
                new DisplayController.OnDisplaysChangedListener() {
                    @Override
                    public void onDisplayConfigurationChanged(int displayId,
                            Configuration newConfig) {
                        if (displayId == DEFAULT_DISPLAY && mState != STATE_CLOSED) {
                            mHandler.post(WorkspaceController.this::relayout);
                        }
                    }
                });
        mShellController.addKeyguardChangeListener(new KeyguardChangeListener() {
            @Override
            public void onKeyguardVisibilityChanged(boolean visible, boolean occluded,
                    boolean animatingDismiss) {
                mKeyguardShowing = visible;
                updateGesture();
                render();
            }
        });
        mShellController.addUserChangeListener(new UserChangeListener() {
            @Override
            public void onUserChanged(int newUserId, @NonNull Context userContext) {
                close();
                updateGesture();
            }
        });
        mContext.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (mViews.isPickerShowing()) {
                    onDismissPicker();
                }
            }
        }, new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS), null, mHandler,
                Context.RECEIVER_EXPORTED);
        mSettings.observe(mHandler, this::onSettingsChanged);
        updateGesture();
    }

    private void onSettingsChanged() {
        updateGesture();
        if (mState == STATE_CLOSED) {
            return;
        }
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        wct.setTaskForceExcludedFromRecents(mRoot.token, !mSettings.showInRecents());
        evict(wct, mSettings.maxApps());
        applyBounds(wct);
        start(wct, false);
        render();
    }

    private void updateGesture() {
        mGesture.setEnabled(mSettings.cornerSwipe() && !mKeyguardShowing);
    }

    private void open() {
        if (mRoot == null || mKeyguardShowing) {
            return;
        }
        if (mState == STATE_OPEN) {
            if (mMembers.isEmpty()) {
                onAdd();
            }
            return;
        }
        if (mState == STATE_MINIMISED) {
            onRestore();
            return;
        }
        RunningTaskInfo current = mFocused;
        if (current != null && (current.displayId != DEFAULT_DISPLAY
                || current.getActivityType() != ACTIVITY_TYPE_STANDARD
                || current.getWindowingMode() != WINDOWING_MODE_FULLSCREEN)) {
            current = null;
        }
        if (current != null && !current.supportsMultiWindow) {
            Toast.makeText(mContext, R.string.lightning_workspace_unsupported, Toast.LENGTH_SHORT)
                    .show();
            return;
        }
        mState = STATE_OPEN;
        mPinned = mSettings.rememberPin() ? mSettings.pinned() : null;
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        wct.setTaskForceExcludedFromRecents(mRoot.token, !mSettings.showInRecents());
        applyBounds(wct);
        if (current != null) {
            final RunningTaskInfo home = findHome();
            if (home != null) {
                wct.reorder(home.token, true, true);
            }
        }
        wct.setAlwaysOnTop(mRoot.token, true);
        wct.reorder(mRoot.token, true);
        if (mPinned != null && (current == null || !isPackage(current, mPinned.getPackageName()))) {
            add(wct, mPinned, userId());
        }
        if (current != null) {
            reparentIn(wct, current);
        }
        start(wct, true);
        if (current == null && mPinned == null) {
            onAdd();
        }
    }

    private void add(WindowContainerTransaction wct, ComponentName component, int userId) {
        final RunningTaskInfo running = findRunning(component.getPackageName(), userId);
        if (running != null) {
            if (running.supportsMultiWindow) {
                reparentIn(wct, running);
            }
            return;
        }
        final LauncherApps launcherApps = mContext.getSystemService(LauncherApps.class);
        final PendingIntent intent = launcherApps.getMainActivityLaunchIntent(component, null,
                UserHandle.of(userId));
        if (intent == null) {
            return;
        }
        final ActivityOptions options = ActivityOptions.makeBasic();
        options.setLaunchRootTask(mRoot.token);
        options.setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS);
        wct.sendPendingIntent(intent, new Intent(), options.toBundle());
    }

    private void reparentIn(WindowContainerTransaction wct, RunningTaskInfo task) {
        wct.setWindowingMode(task.token, WINDOWING_MODE_UNDEFINED);
        wct.setBounds(task.token, new Rect());
        wct.reparent(task.token, mRoot.token, true);
    }

    private static void reparentOut(WindowContainerTransaction wct, WindowContainerToken task) {
        wct.reparent(task, null, false);
    }

    private void evict(WindowContainerTransaction wct, int max) {
        for (int i = mMembers.size() - 1; i > 0 && mMembers.size() > max; i--) {
            final RunningTaskInfo task = mMembers.get(i);
            if (mPinned == null || !isPackage(task, mPinned.getPackageName())) {
                mMembers.remove(i);
                reparentOut(wct, task.token);
            }
        }
    }

    private void close() {
        if (mState == STATE_CLOSED) {
            return;
        }
        mState = STATE_CLOSED;
        mViews.hideAll();
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        for (RunningTaskInfo task : mMembers) {
            reparentOut(wct, task.token);
        }
        mMembers.clear();
        wct.setAlwaysOnTop(mRoot.token, false);
        wct.reorder(mRoot.token, false);
        start(wct, false);
    }

    @Override
    public void onMinimise() {
        if (mState != STATE_OPEN) {
            return;
        }
        if (mMembers.isEmpty()) {
            close();
            return;
        }
        mState = STATE_MINIMISED;
        mViews.hidePicker();
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        wct.setAlwaysOnTop(mRoot.token, false);
        wct.reorder(mRoot.token, false);
        start(wct, false);
        render();
    }

    @Override
    public void onRestore() {
        if (mState != STATE_MINIMISED) {
            return;
        }
        mState = STATE_OPEN;
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        applyBounds(wct);
        wct.setAlwaysOnTop(mRoot.token, true);
        wct.reorder(mRoot.token, true);
        start(wct, true);
        render();
    }

    @Override
    public void onSwap(int taskId) {
        final int index = indexOf(taskId);
        if (index <= 0) {
            return;
        }
        final RunningTaskInfo task = mMembers.get(index);
        mMembers.set(index, mMembers.get(0));
        mMembers.set(0, task);
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        applyBounds(wct);
        wct.reorder(task.token, true);
        wct.reorder(mRoot.token, true);
        start(wct, true);
        render();
    }

    @Override
    public void onPin() {
        if (mMembers.isEmpty()) {
            return;
        }
        final RunningTaskInfo top = mMembers.get(0);
        final ComponentName component = top.baseIntent.getComponent();
        if (component == null) {
            return;
        }
        mPinned = mPinned != null && isPackage(top, mPinned.getPackageName()) ? null : component;
        mSettings.setPinned(mSettings.rememberPin() ? mPinned : null);
        render();
    }

    @Override
    public void onClose() {
        if (mMembers.isEmpty()) {
            return;
        }
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        wct.removeTask(mMembers.get(0).token);
        if (mMembers.size() > 1) {
            wct.reorder(mMembers.get(1).token, true);
        }
        start(wct, true);
    }

    @Override
    public void onAdd() {
        final LauncherApps launcherApps = mContext.getSystemService(LauncherApps.class);
        final List<LauncherActivityInfo> apps =
                launcherApps.getActivityList(null, UserHandle.of(userId()));
        apps.sort((a, b) -> a.getLabel().toString().compareToIgnoreCase(b.getLabel().toString()));
        final ArrayList<String> open = new ArrayList<>();
        for (RunningTaskInfo task : mMembers) {
            if (task.baseActivity != null) {
                open.add(task.baseActivity.getPackageName());
            }
        }
        final DisplayLayout display = mDisplayController.getDisplayLayout(DEFAULT_DISPLAY);
        mViews.showPicker(apps, open, mMembers.size(), mSettings.maxApps(), display.width(),
                display.height());
    }

    @Override
    public void onPick(LauncherActivityInfo app) {
        mViews.hidePicker();
        final String packageName = app.getComponentName().getPackageName();
        for (RunningTaskInfo task : mMembers) {
            if (isPackage(task, packageName)) {
                onSwap(task.taskId);
                return;
            }
        }
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        evict(wct, mSettings.maxApps() - 1);
        add(wct, app.getComponentName(), app.getUser().getIdentifier());
        start(wct, true);
    }

    @Override
    public void onDismissPicker() {
        mViews.hidePicker();
        if (mMembers.isEmpty()) {
            close();
        }
    }

    private void relayout() {
        if (mState == STATE_CLOSED) {
            return;
        }
        mViews.hidePicker();
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        applyBounds(wct);
        start(wct, false);
        render();
    }

    private boolean isRowLayout() {
        final DisplayLayout display = mDisplayController.getDisplayLayout(DEFAULT_DISPLAY);
        if (display.width() > display.height() || mMembers.isEmpty()) {
            return false;
        }
        final ActivityInfo info = mMembers.get(0).topActivityInfo;
        return info != null && ActivityInfo.isFixedOrientationLandscape(info.screenOrientation);
    }

    private void applyBounds(WindowContainerTransaction wct) {
        final DisplayLayout display = mDisplayController.getDisplayLayout(DEFAULT_DISPLAY);
        final float density = mContext.getResources().getDisplayMetrics().density;
        mMainBounds.set(WorkspaceLayout.main(display.width(), display.height(), density,
                isRowLayout(), mSettings.rightColumn()));
        mTaskBounds.set(mMainBounds);
        mTaskBounds.top += Math.round(WorkspaceLayout.HEADER_DP * density);
        wct.setBounds(mRoot.token, mTaskBounds);
    }

    private void render() {
        if (mState == STATE_CLOSED || mKeyguardShowing || mMembers.isEmpty()) {
            mViews.hideWorkspace();
            mViews.hideHandle();
            if (mKeyguardShowing && mViews.isPickerShowing()) {
                onDismissPicker();
            }
            return;
        }
        final ArrayList<WorkspaceViews.Entry> entries = new ArrayList<>();
        final PackageManager pm = mContext.getPackageManager();
        for (RunningTaskInfo task : mMembers) {
            CharSequence label = "";
            Drawable icon = pm.getDefaultActivityIcon();
            if (task.baseActivity != null) {
                try {
                    final ApplicationInfo app = pm.getApplicationInfoAsUser(
                            task.baseActivity.getPackageName(), 0, task.userId);
                    label = app.loadLabel(pm);
                    icon = pm.getUserBadgedIcon(app.loadIcon(pm), UserHandle.of(task.userId));
                } catch (PackageManager.NameNotFoundException e) {
                    Slog.w(TAG, "Missing package " + task.baseActivity, e);
                }
            }
            entries.add(new WorkspaceViews.Entry(task.taskId, label, icon));
        }
        final DisplayLayout display = mDisplayController.getDisplayLayout(DEFAULT_DISPLAY);
        final boolean right = mSettings.rightColumn();
        if (mState == STATE_MINIMISED) {
            mViews.showHandle(entries, right, display.width(), display.height());
            return;
        }
        final boolean row = isRowLayout();
        final float density = mContext.getResources().getDisplayMetrics().density;
        mViews.showWorkspace(entries,
                mPinned != null && isPackage(mMembers.get(0), mPinned.getPackageName()),
                mMembers.size() < mSettings.maxApps(), mMainBounds,
                WorkspaceLayout.strip(mMainBounds, display.width(), density, row, right), row);
    }

    private void start(WindowContainerTransaction wct, boolean animate) {
        mOwnTransitions.put(mTransitions.startTransition(TRANSIT_CHANGE, wct, this), animate);
    }

    private int indexOf(int taskId) {
        for (int i = 0; i < mMembers.size(); i++) {
            if (mMembers.get(i).taskId == taskId) {
                return i;
            }
        }
        return -1;
    }

    private int userId() {
        return ActivityManager.getCurrentUser();
    }

    private static boolean isPackage(RunningTaskInfo task, String packageName) {
        return task.baseActivity != null
                && task.baseActivity.getPackageName().equals(packageName);
    }

    @Nullable
    private static RunningTaskInfo findHome() {
        for (RunningTaskInfo task : ActivityTaskManager.getInstance().getTasks(100)) {
            if (task.displayId == DEFAULT_DISPLAY && task.getActivityType() == ACTIVITY_TYPE_HOME) {
                return task;
            }
        }
        return null;
    }

    @Nullable
    private static RunningTaskInfo findRunning(String packageName, int userId) {
        for (RunningTaskInfo task : ActivityTaskManager.getInstance().getTasks(100)) {
            if (task.userId == userId && task.getActivityType() == ACTIVITY_TYPE_STANDARD
                    && task.token != null && isPackage(task, packageName)) {
                return task;
            }
        }
        return null;
    }

    private boolean isRoot(RunningTaskInfo task) {
        return mRoot == null ? task.parentTaskId == INVALID_TASK_ID : task.taskId == mRoot.taskId;
    }

    @Override
    public void onTaskAppeared(RunningTaskInfo task, SurfaceControl leash) {
        mLeashes.put(task.taskId, leash);
        if (isRoot(task)) {
            mRoot = task;
            return;
        }
        if (indexOf(task.taskId) < 0) {
            mMembers.add(0, task);
        }
        if (mState == STATE_CLOSED) {
            return;
        }
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        evict(wct, mSettings.maxApps());
        applyBounds(wct);
        start(wct, false);
        render();
    }

    @Override
    public void onTaskInfoChanged(RunningTaskInfo task) {
        if (isRoot(task)) {
            mRoot = task;
            return;
        }
        final int index = indexOf(task.taskId);
        if (index < 0) {
            return;
        }
        final RunningTaskInfo old = mMembers.get(index);
        mMembers.set(index, task);
        final boolean focused = task.isFocused && index > 0;
        if (focused) {
            mMembers.remove(index);
            mMembers.add(0, task);
        }
        final boolean rotated = old.topActivityInfo != null && task.topActivityInfo != null
                && old.topActivityInfo.screenOrientation != task.topActivityInfo.screenOrientation;
        if (focused || rotated) {
            relayout();
        }
    }

    @Override
    public void onTaskVanished(RunningTaskInfo task) {
        mLeashes.remove(task.taskId);
        final int index = indexOf(task.taskId);
        if (index < 0) {
            return;
        }
        mMembers.remove(index);
        if (mState == STATE_CLOSED) {
            return;
        }
        if (mMembers.isEmpty()) {
            close();
        } else {
            relayout();
        }
    }

    @Override
    public void onBackOnTaskRoot(RunningTaskInfo taskInfo, boolean isFromBackPress,
            boolean isOptInOnBackInvoked, boolean hasOpaqueSibling) {
        onMinimise();
    }

    @Override
    public boolean supportCompatUI() {
        return false;
    }

    @Override
    public void attachChildSurfaceToTask(int taskId, SurfaceControl.Builder b) {
        b.setParent(mLeashes.get(taskId));
    }

    @Override
    public void reparentChildSurfaceToTask(int taskId, SurfaceControl sc,
            SurfaceControl.Transaction t) {
        t.reparent(sc, mLeashes.get(taskId));
    }

    @Override
    public void onTransitionReady(@NonNull IBinder transition, @NonNull TransitionInfo info,
            @NonNull SurfaceControl.Transaction startTransaction,
            @NonNull SurfaceControl.Transaction finishTransaction) {
        if (mState == STATE_CLOSED || mOwnTransitions.containsKey(transition)) {
            return;
        }
        boolean ours = false;
        boolean outside = false;
        for (TransitionInfo.Change change : info.getChanges()) {
            final RunningTaskInfo task = change.getTaskInfo();
            if (task == null || task.displayId != DEFAULT_DISPLAY
                    || (change.getMode() != TRANSIT_OPEN
                            && change.getMode() != TRANSIT_TO_FRONT)) {
                continue;
            }
            if (task.taskId == mRoot.taskId || task.parentTaskId == mRoot.taskId) {
                ours = true;
            } else if (task.parentTaskId == INVALID_TASK_ID
                    && (task.getActivityType() == ACTIVITY_TYPE_HOME
                            || task.getActivityType() == ACTIVITY_TYPE_RECENTS
                            || (task.getActivityType() == ACTIVITY_TYPE_STANDARD
                                    && task.getWindowingMode() == WINDOWING_MODE_FULLSCREEN))) {
                outside = true;
            }
        }
        if (mState == STATE_OPEN && outside && !ours) {
            mHandler.post(this::onMinimise);
        } else if (mState == STATE_MINIMISED && ours && !outside) {
            mHandler.post(this::onRestore);
        }
    }

    @Override
    public void onTransitionConsumed(@NonNull IBinder transition, boolean aborted,
            @Nullable SurfaceControl.Transaction finishTransaction) {
        mOwnTransitions.remove(transition);
    }

    @Override
    public void onTransitionMerged(@NonNull IBinder merged, @NonNull IBinder playing) {
        mOwnTransitions.remove(merged);
    }

    @Override
    public void onTransitionFinished(@NonNull IBinder transition, boolean aborted) {
        mOwnTransitions.remove(transition);
    }

    @Nullable
    @Override
    public WindowContainerTransaction handleRequest(@NonNull IBinder transition,
            @NonNull TransitionRequestInfo request) {
        return null;
    }

    @Override
    public boolean startAnimation(@NonNull IBinder transition, @NonNull TransitionInfo info,
            @NonNull SurfaceControl.Transaction startTransaction,
            @NonNull SurfaceControl.Transaction finishTransaction,
            @NonNull Transitions.TransitionFinishCallback finishCallback) {
        final Boolean animate = mOwnTransitions.get(transition);
        if (animate == null) {
            return false;
        }
        SurfaceControl top = null;
        for (TransitionInfo.Change change : info.getChanges()) {
            final RunningTaskInfo task = change.getTaskInfo();
            if (task == null || task.parentTaskId != mRoot.taskId) {
                continue;
            }
            place(startTransaction, change.getLeash());
            place(finishTransaction, change.getLeash());
            if (!mMembers.isEmpty() && task.taskId == mMembers.get(0).taskId) {
                top = change.getLeash();
            }
        }
        layoutRoot(startTransaction);
        layoutRoot(finishTransaction);
        startTransaction.apply();
        if (animate && top != null && mState == STATE_OPEN) {
            animate(top, () -> finishCallback.onTransitionFinished(null));
        } else {
            finishCallback.onTransitionFinished(null);
        }
        return true;
    }

    private void place(SurfaceControl.Transaction t, SurfaceControl leash) {
        t.setPosition(leash, 0, 0)
                .setScale(leash, 1f, 1f)
                .setAlpha(leash, 1f);
    }

    private void layoutRoot(SurfaceControl.Transaction t) {
        final SurfaceControl leash = mLeashes.get(mRoot.taskId);
        if (leash == null || mState != STATE_OPEN) {
            return;
        }
        final float radius = WorkspaceLayout.RADIUS_DP
                * mContext.getResources().getDisplayMetrics().density;
        t.setPosition(leash, mTaskBounds.left, mTaskBounds.top)
                .setWindowCrop(leash, mTaskBounds.width(), mTaskBounds.height())
                .setCornerRadius(leash, 0, 0, radius, radius)
                .setAlpha(leash, 1f)
                .show(leash);
    }

    private void animate(SurfaceControl leash, Runnable onEnd) {
        final int style = mSettings.animation();
        final Interpolator interpolator;
        final long duration;
        final float fromScale;
        final float fromX;
        final float fromAlpha;
        final float density = mContext.getResources().getDisplayMetrics().density;
        final int direction = mSettings.rightColumn() ? 1 : -1;
        if (style == 1) {
            interpolator = new DecelerateInterpolator();
            duration = 350;
            fromScale = .94f;
            fromX = direction * 40 * density;
            fromAlpha = 0f;
        } else if (style == 2) {
            interpolator = new OvershootInterpolator();
            duration = 420;
            fromScale = .7f;
            fromX = 0;
            fromAlpha = 0f;
        } else {
            interpolator = new PathInterpolator(.2f, 1.25f, .35f, 1f);
            duration = 550;
            fromScale = .2f;
            fromX = direction * 260 * density;
            fromAlpha = .3f;
        }
        final SurfaceControl.Transaction t = new SurfaceControl.Transaction();
        final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(duration);
        animator.setInterpolator(interpolator);
        animator.addUpdateListener(animation -> {
            final float f = (float) animation.getAnimatedValue();
            final float scale = fromScale + (1f - fromScale) * f;
            t.setScale(leash, scale, scale)
                    .setPosition(leash,
                            mTaskBounds.width() * (1f - scale) / 2f + fromX * (1f - f),
                            mTaskBounds.height() * (1f - scale) / 2f)
                    .setAlpha(leash, Math.min(1f, fromAlpha + (1f - fromAlpha) * f))
                    .apply();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                t.close();
                onEnd.run();
            }
        });
        animator.start();
    }
}
