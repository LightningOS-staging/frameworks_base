/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.wm.shell.lightningfloat;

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
import static android.view.WindowManagerPolicyConstants.NAV_BAR_MODE_GESTURAL;

import android.animation.ValueAnimator;
import android.app.ActivityManager.RunningTaskInfo;
import android.app.ActivityTaskManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.hardware.input.InputManagerGlobal;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Slog;
import android.view.Gravity;
import android.view.InputEvent;
import android.view.InputEventReceiver;
import android.view.InputMonitor;
import android.view.MotionEvent;
import android.view.SurfaceControl;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.window.TaskAppearedInfo;
import android.window.TaskCreationParams;
import android.window.TaskPropertiesRequest;
import android.window.TransitionInfo;
import android.window.TransitionRequestInfo;
import android.window.WindowContainerTransaction;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.wm.shell.RootTaskDisplayAreaOrganizer;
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

import java.util.HashSet;

import javax.inject.Inject;

@WMSingleton
public class FloatController implements ShellTaskOrganizer.TaskListener,
        Transitions.TransitionHandler, Transitions.TransitionObserver, FloatOverlay.Callback {

    private static final String TAG = "LightningFloat";
    private static final String SETTING_ENABLED = "lightning_floating_window";
    private static final int HOLD_MS = 200;

    private static final int STATE_NONE = 0;
    private static final int STATE_DRAG = 1;
    private static final int STATE_MINI = 2;
    private static final int STATE_PEEK = 3;

    private final Context mContext;
    private final ShellTaskOrganizer mTaskOrganizer;
    private final Transitions mTransitions;
    private final DisplayController mDisplayController;
    private final ShellController mShellController;
    private final Handler mHandler;
    private final RootTaskDisplayAreaOrganizer mDisplayAreaOrganizer;

    private final HashSet<IBinder> mOwnTransitions = new HashSet<>();
    private final Rect mWindow = new Rect();
    private final Rect mContent = new Rect();
    private final Runnable mArm = () -> mArmed = true;

    private RunningTaskInfo mRoot;
    private SurfaceControl mRootLeash;
    private SurfaceControl mBackdrop;
    private RunningTaskInfo mFocused;
    private RunningTaskInfo mTask;
    private FloatOverlay mOverlay;
    private ValueAnimator mAnimator;
    private InputMonitor mMonitor;
    private InputEventReceiver mReceiver;
    private int mState = STATE_NONE;
    private boolean mKeyguardShowing;
    private boolean mTracking;
    private boolean mArmed;
    private boolean mCaptured;
    private boolean mRightSide = true;
    private float mDownX;
    private float mDownY;
    private float mX;
    private float mY;
    private float mWidth;
    private float mRadius;
    private float mMiniY;

    @Inject
    public FloatController(Context context, ShellInit shellInit,
            ShellTaskOrganizer taskOrganizer, Transitions transitions,
            DisplayController displayController, ShellController shellController,
            @ShellMainThread Handler handler,
            RootTaskDisplayAreaOrganizer displayAreaOrganizer) {
        mContext = context;
        mTaskOrganizer = taskOrganizer;
        mTransitions = transitions;
        mDisplayController = displayController;
        mShellController = shellController;
        mHandler = handler;
        mDisplayAreaOrganizer = displayAreaOrganizer;
        if (Transitions.ENABLE_SHELL_TRANSITIONS) {
            shellInit.addInitCallback(this::onInit, this);
        }
    }

    private void onInit() {
        final TaskCreationParams params = new TaskCreationParams.Builder()
                .setName(TAG)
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
                        if (displayId == DEFAULT_DISPLAY) {
                            mHandler.post(() -> release(true));
                        }
                    }
                });
        mShellController.addKeyguardChangeListener(new KeyguardChangeListener() {
            @Override
            public void onKeyguardVisibilityChanged(boolean visible, boolean occluded,
                    boolean animatingDismiss) {
                mKeyguardShowing = visible;
                if (visible) {
                    release(false);
                }
            }
        });
        mShellController.addUserChangeListener(new UserChangeListener() {
            @Override
            public void onUserChanged(int newUserId, @NonNull Context userContext) {
                release(false);
                updateEnabled();
            }
        });
        mContext.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                onCollapse();
            }
        }, new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS), null, mHandler,
                Context.RECEIVER_EXPORTED);
        mContext.getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor(SETTING_ENABLED), false,
                new ContentObserver(mHandler) {
                    @Override
                    public void onChange(boolean selfChange) {
                        updateEnabled();
                    }
                }, UserHandle.USER_ALL);
        updateEnabled();
    }

    private void updateEnabled() {
        final boolean enabled = Settings.Secure.getIntForUser(mContext.getContentResolver(),
                SETTING_ENABLED, 1, UserHandle.USER_CURRENT) != 0;
        if (enabled == (mMonitor != null)) {
            return;
        }
        if (!enabled) {
            release(true);
            mReceiver.dispose();
            mMonitor.dispose();
            mReceiver = null;
            mMonitor = null;
            return;
        }
        mMonitor = InputManagerGlobal.getInstance()
                .monitorGestureInput("lightning-float", DEFAULT_DISPLAY);
        mReceiver = new InputEventReceiver(mMonitor.getInputChannel(), Looper.myLooper()) {
            @Override
            public void onInputEvent(InputEvent event) {
                if (event instanceof MotionEvent) {
                    onHomeBarMotion((MotionEvent) event);
                }
                finishInputEvent(event, true);
            }
        };
    }

    private void onHomeBarMotion(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                mDownX = event.getRawX();
                mDownY = event.getRawY();
                mArmed = false;
                mCaptured = false;
                final DisplayLayout display = display();
                mTracking = mState == STATE_NONE
                        && mDownY > display.height() - dp(32)
                        && Math.abs(mDownX - display.width() / 2f) < display.width() / 4f
                        && canFloat(mFocused);
                if (mTracking) {
                    mHandler.postDelayed(mArm, HOLD_MS);
                }
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                if (!mTracking) {
                    break;
                }
                final float dx = event.getRawX() - mDownX;
                final float dy = event.getRawY() - mDownY;
                if (mCaptured) {
                    drag(event.getRawX(), event.getRawY(), dx, dy);
                    break;
                }
                final float slop = ViewConfiguration.get(mContext).getScaledTouchSlop() / 2f;
                if (!mArmed) {
                    if (Math.hypot(dx, dy) > slop) {
                        stopTracking();
                    }
                } else if (-dy > slop) {
                    mCaptured = true;
                    mMonitor.pilferPointers();
                    startDrag(mFocused);
                    drag(event.getRawX(), event.getRawY(), dx, dy);
                }
                break;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                if (mCaptured && mState == STATE_DRAG) {
                    release(true);
                }
                stopTracking();
                break;
            case MotionEvent.ACTION_UP:
                if (mCaptured && mState == STATE_DRAG) {
                    drop(event.getRawX(), event.getRawY(), event.getRawY() - mDownY);
                }
                stopTracking();
                break;
            default:
                break;
        }
    }

    private void stopTracking() {
        mHandler.removeCallbacks(mArm);
        mTracking = false;
        mCaptured = false;
    }

    private boolean canFloat(RunningTaskInfo task) {
        return !mKeyguardShowing && task != null && task.token != null
                && task.displayId == DEFAULT_DISPLAY && task.supportsMultiWindow
                && task.getActivityType() == ACTIVITY_TYPE_STANDARD
                && task.getWindowingMode() == WINDOWING_MODE_FULLSCREEN
                && Settings.Secure.getIntForUser(mContext.getContentResolver(),
                        Settings.Secure.NAVIGATION_MODE, 0, UserHandle.USER_CURRENT)
                        == NAV_BAR_MODE_GESTURAL;
    }

    private void startDrag(RunningTaskInfo task) {
        final DisplayLayout display = display();
        mState = STATE_DRAG;
        mTask = task;
        mContent.set(0, 0, display.width(), display.height());
        mX = 0;
        mY = 0;
        mWidth = display.width();
        mRadius = dp(30);
        showOverlay();
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        final RunningTaskInfo home = findHome();
        if (home != null) {
            wct.reorder(home.token, true, true);
        }
        wct.setBounds(mRoot.token, mContent);
        wct.setFocusable(mRoot.token, true);
        wct.setAlwaysOnTop(mRoot.token, true);
        wct.setWindowingMode(task.token, WINDOWING_MODE_UNDEFINED);
        wct.setBounds(task.token, new Rect());
        wct.reparent(task.token, mRoot.token, true);
        wct.reorder(mRoot.token, true);
        start(wct);
    }

    private boolean inCorner(float x, float y) {
        final DisplayLayout display = display();
        return y < display.height() * 190f / 800f
                && (x > display.width() * 250f / 360f || x < display.width() * 110f / 360f);
    }

    private void drag(float x, float y, float dx, float dy) {
        if (mState != STATE_DRAG) {
            return;
        }
        final DisplayLayout display = display();
        final boolean over = inCorner(x, y);
        final float scale = Math.max(.34f, Math.min(1f, 1f + dy / dp(520)));
        mWidth = over ? dp(110) : display.width() * scale;
        mX = (display.width() - display.width() * scale) / 2f + dx;
        mY = (display.height() - display.height() * scale) * .45f + dy * .25f;
        applyWindow();
        final float width = over ? dp(100) : dp(64);
        final float left = x < display.width() / 2f ? dp(8) : display.width() - dp(8) - width;
        mOverlay.showTarget(new RectF(left, dp(40), left + width,
                dp(40) + (over ? dp(210) : dp(90))), icon());
    }

    private void drop(float x, float y, float dy) {
        if (inCorner(x, y)) {
            final DisplayLayout display = display();
            final int width = Math.round(display.width() * 250f / 360f);
            final int height = Math.round(display.height() * 500f / 800f);
            final int left = Math.round(display.width() * 55f / 360f);
            final int top = Math.round(display.height() * 145f / 800f);
            mWindow.set(left, top, left + width, top + height);
            mContent.set(mWindow);
            mRightSide = x >= display.width() / 2f;
            mMiniY = dp(40);
            mState = STATE_MINI;
            commit(false);
            animateToMini();
        } else if (dy < -dp(200)) {
            release(false);
        } else {
            release(true);
        }
    }

    private void commit(boolean focusable) {
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        wct.setBounds(mRoot.token, mWindow);
        wct.setFocusable(mRoot.token, focusable);
        wct.reorder(mRoot.token, true);
        start(wct);
    }

    private void release(boolean fullscreen) {
        if (mState == STATE_NONE) {
            return;
        }
        mState = STATE_NONE;
        cancelAnimation();
        stopTracking();
        removeOverlay();
        updateBackdrop();
        final WindowContainerTransaction wct = new WindowContainerTransaction();
        if (!fullscreen) {
            final RunningTaskInfo home = findHome();
            if (home != null) {
                wct.reorder(home.token, true, true);
            }
        }
        if (mTask != null) {
            wct.reparent(mTask.token, null, fullscreen);
            mTask = null;
        }
        wct.setAlwaysOnTop(mRoot.token, false);
        wct.reorder(mRoot.token, false);
        start(wct);
    }

    private float miniWidth() {
        return dp(88);
    }

    private float miniX() {
        return mRightSide ? display().width() - miniWidth() - dp(10) : dp(10);
    }

    private Rect miniBounds() {
        final float height = mWindow.height() * miniWidth() / mWindow.width();
        return new Rect(Math.round(miniX()), Math.round(mMiniY),
                Math.round(miniX() + miniWidth()), Math.round(mMiniY + height));
    }

    private void animateToMini() {
        mOverlay.showWindow(FloatOverlay.MODE_MINI, miniBounds());
        animate(miniX(), mMiniY, miniWidth(), dp(14));
    }

    @Override
    public void onMiniMove(float dx, float dy) {
        if (mState != STATE_MINI) {
            return;
        }
        cancelAnimation();
        mX = miniX() + dx;
        mY = mMiniY + dy;
        applyWindow();
    }

    @Override
    public void onMiniDrop(float x, float dy) {
        if (mState != STATE_MINI) {
            return;
        }
        final int height = display().height();
        mRightSide = x >= display().width() / 2f;
        mMiniY = Math.max(dp(40), Math.min(height * .7f, mMiniY + dy));
        animateToMini();
    }

    @Override
    public void onExpand() {
        if (mState != STATE_MINI) {
            return;
        }
        mState = STATE_PEEK;
        commit(true);
        mOverlay.showWindow(FloatOverlay.MODE_PEEK, mWindow);
        animate(mWindow.left, mWindow.top, mWindow.width(), dp(28));
    }

    @Override
    public void onCollapse() {
        if (mState != STATE_PEEK) {
            return;
        }
        mState = STATE_MINI;
        commit(false);
        animateToMini();
    }

    @Override
    public void onDismiss() {
        release(false);
    }

    @Override
    public void onWindowMove(Rect window) {
        if (mState != STATE_PEEK) {
            return;
        }
        cancelAnimation();
        mX = window.left;
        mY = window.top;
        applyWindow();
    }

    @Override
    public void onWindowCommit(Rect window) {
        if (mState != STATE_PEEK) {
            return;
        }
        cancelAnimation();
        mWindow.set(window);
        mContent.set(window);
        mX = window.left;
        mY = window.top;
        mWidth = window.width();
        mOverlay.showWindow(FloatOverlay.MODE_PEEK, mWindow);
        commit(true);
    }

    private void showOverlay() {
        final DisplayLayout display = display();
        mOverlay = new FloatOverlay(mContext, this);
        final WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                display.width(), display.height(),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.setFitInsetsTypes(0);
        params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        params.privateFlags |= WindowManager.LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS;
        params.setTrustedOverlay();
        params.setTitle(TAG);
        mContext.getSystemService(WindowManager.class).addView(mOverlay, params);
    }

    private void removeOverlay() {
        if (mOverlay != null) {
            mContext.getSystemService(WindowManager.class).removeViewImmediate(mOverlay);
            mOverlay = null;
        }
    }

    @Nullable
    private Drawable icon() {
        return mTask == null || mTask.topActivityInfo == null ? null
                : mTask.topActivityInfo.loadIcon(mContext.getPackageManager());
    }

    private void applyWindow() {
        if (mState == STATE_NONE || mRootLeash == null || !mRootLeash.isValid()) {
            return;
        }
        final SurfaceControl.Transaction t = new SurfaceControl.Transaction();
        place(t);
        t.apply();
        t.close();
        updateBackdrop();
    }

    private void place(SurfaceControl.Transaction t) {
        final float scale = mWidth / mContent.width();
        t.setPosition(mRootLeash, mX, mY)
                .setScale(mRootLeash, scale, scale)
                .setWindowCrop(mRootLeash, mContent.width(), mContent.height())
                .setCornerRadius(mRootLeash, mRadius / scale)
                .setAlpha(mRootLeash, 1f)
                .show(mRootLeash);
    }

    private void updateBackdrop() {
        final boolean visible = (mState == STATE_DRAG || mState == STATE_PEEK)
                && mRootLeash != null && mRootLeash.isValid();
        if (!visible && mBackdrop == null) {
            return;
        }
        if (mBackdrop == null) {
            final SurfaceControl.Builder builder = new SurfaceControl.Builder()
                    .setName("LightningFloatBackdrop")
                    .setColorLayer()
                    .setCallsite(TAG);
            mDisplayAreaOrganizer.attachToDisplayArea(DEFAULT_DISPLAY, builder);
            mBackdrop = builder.build();
        }
        final SurfaceControl.Transaction t = new SurfaceControl.Transaction();
        if (visible) {
            final boolean drag = mState == STATE_DRAG;
            t.setRelativeLayer(mBackdrop, mRootLeash, -1)
                    .setColor(mBackdrop, new float[] {0f, 0f, 0f})
                    .setAlpha(mBackdrop, drag ? .1f : .35f)
                    .setBackgroundBlurRadius(mBackdrop, drag ? Math.round(dp(14)) : 0)
                    .show(mBackdrop);
        } else {
            t.hide(mBackdrop);
        }
        t.apply();
        t.close();
    }

    private void animate(float x, float y, float width, float radius) {
        cancelAnimation();
        final float fromX = mX;
        final float fromY = mY;
        final float fromWidth = mWidth;
        final float fromRadius = mRadius;
        mAnimator = ValueAnimator.ofFloat(0f, 1f);
        mAnimator.setDuration(320);
        mAnimator.setInterpolator(new PathInterpolator(.2f, .8f, .2f, 1f));
        mAnimator.addUpdateListener(animation -> {
            final float f = (float) animation.getAnimatedValue();
            mX = fromX + (x - fromX) * f;
            mY = fromY + (y - fromY) * f;
            mWidth = fromWidth + (width - fromWidth) * f;
            mRadius = fromRadius + (radius - fromRadius) * f;
            applyWindow();
        });
        mAnimator.start();
    }

    private void cancelAnimation() {
        if (mAnimator != null) {
            mAnimator.cancel();
            mAnimator = null;
        }
    }

    private void start(WindowContainerTransaction wct) {
        mOwnTransitions.add(mTransitions.startTransition(TRANSIT_CHANGE, wct, this));
    }

    private DisplayLayout display() {
        return mDisplayController.getDisplayLayout(DEFAULT_DISPLAY);
    }

    private float dp(float value) {
        return value * mContext.getResources().getDisplayMetrics().density;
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

    private boolean isRoot(RunningTaskInfo task) {
        return mRoot == null || task.taskId == mRoot.taskId;
    }

    @Override
    public void onTaskAppeared(RunningTaskInfo task, SurfaceControl leash) {
        if (isRoot(task)) {
            mRoot = task;
            mRootLeash = leash;
            return;
        }
        mTask = task;
    }

    @Override
    public void onTaskInfoChanged(RunningTaskInfo task) {
        if (isRoot(task)) {
            mRoot = task;
        } else if (mTask != null && mTask.taskId == task.taskId) {
            mTask = task;
        }
    }

    @Override
    public void onTaskVanished(RunningTaskInfo task) {
        if (mTask != null && mTask.taskId == task.taskId) {
            mTask = null;
            release(false);
        }
    }

    @Override
    public void onBackOnTaskRoot(RunningTaskInfo taskInfo, boolean isFromBackPress,
            boolean isOptInOnBackInvoked, boolean hasOpaqueSibling) {
        onCollapse();
    }

    @Override
    public boolean supportCompatUI() {
        return false;
    }

    @Override
    public void attachChildSurfaceToTask(int taskId, SurfaceControl.Builder b) {
        b.setParent(mRootLeash);
    }

    @Override
    public void reparentChildSurfaceToTask(int taskId, SurfaceControl sc,
            SurfaceControl.Transaction t) {
        t.reparent(sc, mRootLeash);
    }

    @Override
    public void onTransitionReady(@NonNull IBinder transition, @NonNull TransitionInfo info,
            @NonNull SurfaceControl.Transaction startTransaction,
            @NonNull SurfaceControl.Transaction finishTransaction) {
        if ((mState != STATE_MINI && mState != STATE_PEEK)
                || mOwnTransitions.contains(transition)) {
            return;
        }
        for (TransitionInfo.Change change : info.getChanges()) {
            final RunningTaskInfo task = change.getTaskInfo();
            if (task == null || task.displayId != DEFAULT_DISPLAY
                    || (change.getMode() != TRANSIT_OPEN
                            && change.getMode() != TRANSIT_TO_FRONT)) {
                continue;
            }
            if (mTask != null && task.taskId == mTask.taskId) {
                mHandler.post(() -> release(true));
                return;
            }
            if (task.getActivityType() == ACTIVITY_TYPE_HOME
                    || task.getActivityType() == ACTIVITY_TYPE_RECENTS
                    || task.getWindowingMode() == WINDOWING_MODE_FULLSCREEN) {
                mHandler.post(this::onCollapse);
            }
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
        if (mState != STATE_NONE) {
            mHandler.post(this::applyWindow);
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
        if (!mOwnTransitions.contains(transition)) {
            return false;
        }
        for (TransitionInfo.Change change : info.getChanges()) {
            final RunningTaskInfo task = change.getTaskInfo();
            if (task != null && task.parentTaskId == mRoot.taskId) {
                startTransaction.setPosition(change.getLeash(), 0, 0)
                        .setScale(change.getLeash(), 1f, 1f)
                        .setAlpha(change.getLeash(), 1f);
                finishTransaction.setPosition(change.getLeash(), 0, 0)
                        .setScale(change.getLeash(), 1f, 1f)
                        .setAlpha(change.getLeash(), 1f);
            }
        }
        if (mState != STATE_NONE && mRootLeash != null) {
            place(startTransaction);
            place(finishTransaction);
        }
        startTransaction.apply();
        finishCallback.onTransitionFinished(null);
        return true;
    }
}
