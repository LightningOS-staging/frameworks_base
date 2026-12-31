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
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.UserHandle;
import android.util.Slog;
import android.util.SparseArray;
import android.view.SurfaceControl;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.util.ArrayMap;
import android.util.Pair;
import android.widget.Toast;
import android.window.TaskAppearedInfo;
import android.window.TaskCreationParams;
import android.window.TaskPropertiesRequest;
import android.window.TaskSnapshot;
import android.window.TaskSnapshotManager;
import android.window.TransitionInfo;
import android.window.TransitionRequestInfo;
import android.window.WindowContainerToken;
import android.window.WindowContainerTransaction;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.wm.shell.R;
import com.android.wm.shell.RootTaskDisplayAreaOrganizer;
import com.android.wm.shell.ShellTaskOrganizer;
import com.android.wm.shell.common.DisplayController;
import com.android.wm.shell.common.DisplayLayout;
import com.android.wm.shell.common.ShellExecutor;
import com.android.wm.shell.dagger.WMSingleton;
import com.android.wm.shell.shared.annotations.ShellBackgroundThread;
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

    private static final String FREEFORM_PACKAGE = "com.libremobileos.freeform";
    private static final String FREEFORM_ACTION = "com.libremobileos.freeform.START_FREEFORM";

    private static final String ACTION_ADD = "com.lightning.workspace.ADD";
    private static final String EXTRA_TASK_ID = "taskId";

    private static final int STATE_CLOSED = 0;
    private static final int STATE_OPEN = 1;
    private static final int STATE_MINIMISED = 2;

    private final Context mContext;
    private final ShellTaskOrganizer mTaskOrganizer;
    private final Transitions mTransitions;
    private final DisplayController mDisplayController;
    private final ShellController mShellController;
    private final Handler mHandler;
    private final RootTaskDisplayAreaOrganizer mDisplayAreaOrganizer;
    private final ShellExecutor mBackgroundExecutor;
    private final ArrayMap<String, Pair<CharSequence, Drawable>> mAppCache = new ArrayMap<>();
    private SurfaceControl mBackdrop;
    private int mPickerRequest;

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
    private boolean mLastRow;
    private Boolean mRowOverride;
    private int mReplaceId = INVALID_TASK_ID;

    @Inject
    public WorkspaceController(Context context, ShellInit shellInit,
            ShellTaskOrganizer taskOrganizer, Transitions transitions,
            DisplayController displayController, ShellController shellController,
            @ShellMainThread Handler handler,
            RootTaskDisplayAreaOrganizer displayAreaOrganizer,
            @ShellBackgroundThread ShellExecutor backgroundExecutor) {
        mContext = context;
        mTaskOrganizer = taskOrganizer;
        mTransitions = transitions;
        mDisplayController = displayController;
        mShellController = shellController;
        mHandler = handler;
        mDisplayAreaOrganizer = displayAreaOrganizer;
        mBackgroundExecutor = backgroundExecutor;
        if (Transitions.ENABLE_SHELL_TRANSITIONS) {
            shellInit.addInitCallback(this::onInit, this);
        }
    }

    private void onInit() {
        mSettings = new WorkspaceSettings(mContext);
        mViews = new WorkspaceViews(mContext, this);
        mGesture = new WorkspaceGesture(mContext, this::open, ready -> {
            if (ready && (mState != STATE_OPEN || mMembers.isEmpty())) {
                mViews.showHint();
            } else {
                mViews.hideHint();
            }
        });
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
                close(false);
                updateGesture();
            }
        });
        mContext.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                mViews.hideMenu();
                mViews.hideGuide();
                if (mViews.isPickerShowing()) {
                    onDismissPicker();
                }
            }
        }, new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS), null, mHandler,
                Context.RECEIVER_EXPORTED);
        mContext.registerReceiverForAllUsers(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                addTask(intent.getIntExtra(EXTRA_TASK_ID, INVALID_TASK_ID));
            }
        }, new IntentFilter(ACTION_ADD), android.Manifest.permission.MANAGE_ACTIVITY_TASKS,
                mHandler, Context.RECEIVER_EXPORTED);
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
        if (current != null && !canJoin(current)) {
            toastUnsupported();
            return;
        }
        openWith(current);
    }

    private void openWith(@Nullable RunningTaskInfo current) {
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

    private void addTask(int taskId) {
        if (mRoot == null || mKeyguardShowing || indexOf(taskId) >= 0) {
            return;
        }
        RunningTaskInfo task = null;
        for (RunningTaskInfo info : ActivityTaskManager.getInstance().getTasks(100)) {
            if (info.taskId == taskId) {
                task = info;
                break;
            }
        }
        if (task == null || task.token == null || task.displayId != DEFAULT_DISPLAY
                || task.getActivityType() != ACTIVITY_TYPE_STANDARD) {
            return;
        }
        if (!canJoin(task)) {
            toastUnsupported();
            return;
        }
        if (mState == STATE_CLOSED) {
            openWith(task);
            return;
        }
        if (mState == STATE_MINIMISED) {
            onRestore();
        }
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        evict(wct, mSettings.maxApps() - 1);
        reparentIn(wct, task);
        wct.reorder(mRoot.token, true);
        start(wct, true);
    }

    private boolean canJoin(RunningTaskInfo task) {
        return task.supportsMultiWindow && (task.baseActivity == null
                || !mSettings.blocked(task.baseActivity.getPackageName()));
    }

    private void toastUnsupported() {
        Toast.makeText(mContext, R.string.lightning_workspace_unsupported, Toast.LENGTH_SHORT)
                .show();
    }

    private void add(WindowContainerTransaction wct, ComponentName component, int userId) {
        if (mSettings.blocked(component.getPackageName())) {
            return;
        }
        final RunningTaskInfo running = findRunning(component.getPackageName(), userId);
        if (running != null) {
            if (running.supportsMultiWindow) {
                reparentIn(wct, running);
            } else {
                toastUnsupported();
            }
            return;
        }
        final LauncherApps launcherApps = mContext.getSystemService(LauncherApps.class);
        final List<LauncherActivityInfo> activities =
                launcherApps.getActivityList(component.getPackageName(), UserHandle.of(userId));
        if (activities.isEmpty()) {
            return;
        }
        ComponentName target = activities.get(0).getComponentName();
        for (LauncherActivityInfo activity : activities) {
            if (activity.getComponentName().equals(component)) {
                target = component;
            }
        }
        final PendingIntent intent = launcherApps.getMainActivityLaunchIntent(target, null,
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

    private void close(boolean keepMain) {
        if (mState == STATE_CLOSED) {
            return;
        }
        mState = STATE_CLOSED;
        mRowOverride = null;
        mLastRow = false;
        mViews.hideAll();
        mAppCache.clear();
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        for (int i = mMembers.size() - 1; i >= 0; i--) {
            wct.reparent(mMembers.get(i).token, null, keepMain && i == 0);
        }
        mMembers.clear();
        updateBackdrop();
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
            close(false);
            return;
        }
        mState = STATE_MINIMISED;
        mViews.hidePopups();
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        wct.setAlwaysOnTop(mRoot.token, false);
        wct.reorder(mRoot.token, false);
        start(wct, false);
        render();
        Toast.makeText(mContext, mContext.getString(R.string.lightning_workspace_minimised,
                mMembers.size()), Toast.LENGTH_SHORT).show();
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
    public void onPin(int taskId) {
        final int index = indexOf(taskId);
        if (index < 0) {
            return;
        }
        final RunningTaskInfo task = mMembers.get(index);
        final ComponentName component = task.baseIntent.getComponent();
        if (component == null) {
            return;
        }
        mPinned = mPinned != null && isPackage(task, mPinned.getPackageName()) ? null : component;
        mSettings.setPinned(mSettings.rememberPin() ? mPinned : null);
        render();
    }

    @Override
    public void onClose(int taskId) {
        final int index = indexOf(taskId);
        if (index < 0) {
            return;
        }
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        wct.removeTask(mMembers.get(index).token);
        if (index == 0 && mMembers.size() > 1) {
            wct.reorder(mMembers.get(1).token, true);
        }
        start(wct, true);
    }

    @Override
    public void onRemove(int taskId) {
        final int index = indexOf(taskId);
        if (index < 0) {
            return;
        }
        if (mMembers.size() == 1) {
            close(false);
            return;
        }
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        reparentOut(wct, mMembers.remove(index).token);
        applyBounds(wct);
        start(wct, false);
        render();
    }

    @Override
    public void onReorder(int taskId, int target) {
        final int index = indexOf(taskId);
        if (index > 0 && target > 0 && target < mMembers.size()) {
            mMembers.add(target, mMembers.remove(index));
        }
        render();
    }

    @Override
    public void onReplace(int taskId) {
        onAdd();
        mReplaceId = taskId;
    }

    @Override
    public void onFloat(int taskId) {
        final int index = indexOf(taskId);
        if (index < 0) {
            return;
        }
        final ComponentName component = mMembers.get(index).baseActivity;
        final int user = mMembers.get(index).userId;
        if (component == null) {
            return;
        }
        onRemove(taskId);
        final Intent intent = new Intent(FREEFORM_ACTION)
                .setPackage(FREEFORM_PACKAGE)
                .putExtra("packageName", component.getPackageName())
                .putExtra("activityName", component.getClassName())
                .putExtra("userId", user)
                .putExtra("taskId", taskId);
        mHandler.postDelayed(() -> mContext.sendBroadcastAsUser(intent, UserHandle.SYSTEM), 300);
    }

    private boolean canFloat() {
        try {
            mContext.getPackageManager().getApplicationInfo(FREEFORM_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @Nullable
    private static Bitmap thumbnail(int taskId) {
        try {
            final TaskSnapshot snapshot = TaskSnapshotManager.getInstance()
                    .getTaskSnapshot(taskId, TaskSnapshotManager.RESOLUTION_LOW);
            return snapshot == null ? null : snapshot.wrapToBitmap();
        } catch (RemoteException | RuntimeException e) {
            Slog.w(TAG, "Failed to read snapshot", e);
            return null;
        }
    }

    @Override
    public void onAdd() {
        mReplaceId = INVALID_TASK_ID;
        final ArrayList<String> open = new ArrayList<>();
        for (RunningTaskInfo task : mMembers) {
            if (task.baseActivity != null) {
                open.add(task.baseActivity.getPackageName());
            }
        }
        final int user = userId();
        final int request = ++mPickerRequest;
        final DisplayLayout display = mDisplayController.getDisplayLayout(DEFAULT_DISPLAY);
        mViews.showPicker(open, mMembers.isEmpty() && mSettings.last().size() > 1,
                mMembers.size(), mSettings.maxApps(), display.width(), display.height());
        mBackgroundExecutor.execute(() -> {
            final List<LauncherActivityInfo> apps = mContext.getSystemService(LauncherApps.class)
                    .getActivityList(null, UserHandle.of(user));
            apps.removeIf(app -> mSettings.blocked(app.getComponentName().getPackageName()));
            apps.sort((a, b) ->
                    a.getLabel().toString().compareToIgnoreCase(b.getLabel().toString()));
            final List<WorkspaceViews.Recent> recents = recents(apps, open, user);
            mHandler.post(() -> {
                if (request == mPickerRequest) {
                    mViews.fillPicker(apps, recents);
                }
            });
        });
    }

    private List<WorkspaceViews.Recent> recents(List<LauncherActivityInfo> apps,
            List<String> open, int user) {
        final ArrayList<WorkspaceViews.Recent> recents = new ArrayList<>();
        final ArrayList<String> seen = new ArrayList<>(open);
        for (ActivityManager.RecentTaskInfo task : ActivityTaskManager.getInstance()
                .getRecentTasks(20, ActivityManager.RECENT_IGNORE_UNAVAILABLE, user)) {
            final ComponentName component = task.baseIntent.getComponent();
            if (component == null || seen.contains(component.getPackageName())) {
                continue;
            }
            for (LauncherActivityInfo app : apps) {
                if (app.getComponentName().getPackageName().equals(component.getPackageName())) {
                    seen.add(component.getPackageName());
                    recents.add(new WorkspaceViews.Recent(app,
                            task.taskId > 0 ? thumbnail(task.taskId) : null));
                    break;
                }
            }
            if (recents.size() == 4) {
                break;
            }
        }
        return recents;
    }

    @Override
    public void onReopen() {
        mViews.hidePicker();
        final List<ComponentName> components = mSettings.last();
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        for (int i = Math.min(components.size(), mSettings.maxApps()) - 1; i >= 0; i--) {
            add(wct, components.get(i), userId());
        }
        if (wct.isEmpty()) {
            close(false);
            return;
        }
        start(wct, true);
    }

    private void remember() {
        final ArrayList<ComponentName> components = new ArrayList<>();
        for (RunningTaskInfo task : mMembers) {
            final ComponentName component = task.baseIntent.getComponent();
            if (component != null) {
                components.add(component);
            }
        }
        if (components.size() > 1 && !components.equals(mSettings.last())) {
            mSettings.setLast(components);
        }
    }

    @Override
    public void onPick(LauncherActivityInfo app) {
        mViews.hidePicker();
        final String packageName = app.getComponentName().getPackageName();
        final int replaced = indexOf(mReplaceId);
        mReplaceId = INVALID_TASK_ID;
        for (RunningTaskInfo task : mMembers) {
            if (isPackage(task, packageName)) {
                onSwap(task.taskId);
                return;
            }
        }
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        if (replaced >= 0) {
            reparentOut(wct, mMembers.remove(replaced).token);
        }
        evict(wct, mSettings.maxApps() - 1);
        add(wct, app.getComponentName(), app.getUser().getIdentifier());
        start(wct, true);
    }

    @Override
    public void onDismissPicker() {
        mViews.hidePicker();
        if (mMembers.isEmpty()) {
            close(false);
        }
    }

    @Override
    public void onExit() {
        close(true);
    }

    @Override
    public void onLayout() {
        mRowOverride = !isRowLayout();
        relayout();
    }

    private void relayout() {
        if (mState == STATE_CLOSED) {
            return;
        }
        mViews.hidePopups();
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
        if (mRowOverride != null) {
            return mRowOverride;
        }
        if (!mSettings.autoLayout()) {
            return false;
        }
        final ActivityInfo info = mMembers.get(0).topActivityInfo;
        return info != null && ActivityInfo.isFixedOrientationLandscape(info.screenOrientation);
    }

    private void applyBounds(WindowContainerTransaction wct) {
        final DisplayLayout display = mDisplayController.getDisplayLayout(DEFAULT_DISPLAY);
        final float density = mContext.getResources().getDisplayMetrics().density;
        final boolean row = isRowLayout();
        if (row && !mLastRow && mRowOverride == null) {
            Toast.makeText(mContext, R.string.lightning_workspace_switched, Toast.LENGTH_SHORT)
                    .show();
        }
        mLastRow = row;
        mMainBounds.set(WorkspaceLayout.main(display.width(), display.height(), density,
                row, mSettings.rightColumn()));
        mTaskBounds.set(mMainBounds);
        mTaskBounds.top += Math.round(WorkspaceLayout.HEADER_DP * density);
        wct.setBounds(mRoot.token, mTaskBounds);
    }

    @Override
    public void onGuideDone() {
        mSettings.setTutorialSeen();
        mViews.hideGuide();
    }

    private void updateBackdrop() {
        final SurfaceControl root = mLeashes.get(mRoot.taskId);
        final boolean visible = mState == STATE_OPEN && !mKeyguardShowing && !mMembers.isEmpty()
                && root != null && root.isValid();
        if (!visible && mBackdrop == null) {
            return;
        }
        if (mBackdrop == null) {
            final SurfaceControl.Builder builder = new SurfaceControl.Builder()
                    .setName("LightningWorkspaceBackdrop")
                    .setColorLayer()
                    .setCallsite(TAG);
            mDisplayAreaOrganizer.attachToDisplayArea(DEFAULT_DISPLAY, builder);
            mBackdrop = builder.build();
        }
        final SurfaceControl.Transaction t = new SurfaceControl.Transaction();
        if (visible) {
            t.setRelativeLayer(mBackdrop, root, -1)
                    .setColor(mBackdrop, new float[] {10 / 255f, 12 / 255f, 24 / 255f})
                    .setAlpha(mBackdrop, .55f)
                    .show(mBackdrop);
        } else {
            t.hide(mBackdrop);
        }
        t.apply();
        t.close();
    }

    private void render() {
        if (mRoot == null) {
            return;
        }
        updateBackdrop();
        if (mState == STATE_CLOSED || mKeyguardShowing || mMembers.isEmpty()) {
            mViews.hideWorkspace();
            mViews.hideHandle();
            if (mKeyguardShowing && mViews.isPickerShowing()) {
                onDismissPicker();
            }
            return;
        }
        remember();
        final ArrayList<WorkspaceViews.Entry> entries = new ArrayList<>();
        for (int i = 0; i < mMembers.size(); i++) {
            final RunningTaskInfo task = mMembers.get(i);
            final Pair<CharSequence, Drawable> app = appInfo(task);
            entries.add(new WorkspaceViews.Entry(task.taskId, app.first, app.second,
                    mPinned != null && isPackage(task, mPinned.getPackageName())));
        }
        final DisplayLayout display = mDisplayController.getDisplayLayout(DEFAULT_DISPLAY);
        final boolean right = mSettings.rightColumn();
        if (mState == STATE_MINIMISED) {
            mViews.showHandle(entries, right, display.width(), display.height());
            return;
        }
        final boolean row = isRowLayout();
        final float density = mContext.getResources().getDisplayMetrics().density;
        mViews.showWorkspace(entries, canFloat(),
                mMembers.size() < mSettings.maxApps(), mMainBounds,
                WorkspaceLayout.strip(mMainBounds, display.width(), density, row, right), row,
                WorkspaceLayout.bar(mMainBounds, display.width(), density, row));
        if (!mSettings.tutorialSeen() && !mViews.isPickerShowing()) {
            mViews.showGuide();
        }
    }

    private Pair<CharSequence, Drawable> appInfo(RunningTaskInfo task) {
        final PackageManager pm = mContext.getPackageManager();
        if (task.baseActivity == null) {
            return Pair.create("", pm.getDefaultActivityIcon());
        }
        final String key = task.userId + "/" + task.baseActivity.getPackageName();
        final Pair<CharSequence, Drawable> cached = mAppCache.get(key);
        if (cached != null) {
            return cached;
        }
        try {
            final ApplicationInfo app = pm.getApplicationInfoAsUser(
                    task.baseActivity.getPackageName(), 0, task.userId);
            final Pair<CharSequence, Drawable> info = Pair.create(app.loadLabel(pm),
                    pm.getUserBadgedIcon(app.loadIcon(pm), UserHandle.of(task.userId)));
            mAppCache.put(key, info);
            return info;
        } catch (PackageManager.NameNotFoundException e) {
            Slog.w(TAG, "Missing package " + task.baseActivity, e);
            return Pair.create("", pm.getDefaultActivityIcon());
        }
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
            close(false);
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
        if (mOwnTransitions.remove(transition) != null && mState == STATE_OPEN) {
            mHandler.post(this::render);
        }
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
            interpolator = new PathInterpolator(.25f, .1f, .25f, 1f);
            duration = 500;
            fromScale = .92f;
            fromX = direction * 24 * density;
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
