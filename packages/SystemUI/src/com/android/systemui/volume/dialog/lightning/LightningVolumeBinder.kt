/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.volume.dialog.lightning

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.media.AppVolume
import android.media.AudioManager
import android.os.UserHandle
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver.InternalInsetsInfo
import android.view.WindowInsets
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import com.android.app.tracing.coroutines.launchInTraced
import com.android.app.tracing.coroutines.launchTraced
import com.android.compose.theme.PlatformTheme
import com.android.systemui.common.ui.view.onApplyWindowInsets
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.util.kotlin.awaitCancellationThenDispose
import com.android.systemui.util.view.listenToComputeInternalInsets
import com.android.systemui.volume.Events
import com.android.systemui.volume.dialog.appvolume.ui.viewmodel.VolumeDialogAppVolumeButtonViewModel
import com.android.systemui.volume.dialog.captions.ui.viewmodel.VolumeDialogCaptionsButtonViewModel
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import com.android.systemui.volume.dialog.domain.interactor.VolumeDialogStateInteractor
import com.android.systemui.volume.dialog.ringer.domain.VolumeDialogRingerInteractor
import com.android.systemui.volume.dialog.settings.ui.viewmodel.VolumeDialogSettingsButtonViewModel
import com.android.systemui.volume.dialog.shared.model.VolumeDialogVisibilityModel
import com.android.systemui.volume.dialog.sliders.dagger.VolumeDialogSliderComponent
import com.android.systemui.volume.dialog.sliders.domain.interactor.VolumeDialogSlidersInteractor
import com.android.systemui.volume.dialog.sliders.domain.model.VolumeDialogSliderType
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogSliderViewModel
import com.android.systemui.volume.dialog.ui.utils.suspendAnimate
import com.android.systemui.volume.dialog.ui.viewmodel.VolumeDialogViewModel
import com.android.systemui.volume.dialog.utils.VolumeTracer
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.onEach

private const val KEY_STYLE = "lightning_volume_style"
private const val ANIMATION_MILLIS = 220L

const val STYLE_COLUMNS = 1
const val STYLE_RIBBON = 2
const val STYLE_ORBIT = 3
const val STYLE_ISLAND = 4
const val STYLE_DOCK = 5
const val STYLE_SLIM = 6
const val STYLE_FROSTED = 7

fun lightningVolumeStyle(context: Context): Int {
    if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) return 0
    val style =
        Settings.System.getIntForUser(
            context.contentResolver,
            KEY_STYLE,
            STYLE_FROSTED,
            UserHandle.USER_CURRENT,
        )
    return if (style in STYLE_COLUMNS..STYLE_FROSTED) style else 0
}

@VolumeDialogScope
class LightningVolumeBinder
@Inject
constructor(
    @param:Application private val context: Context,
    private val viewModel: VolumeDialogViewModel,
    val stateInteractor: VolumeDialogStateInteractor,
    val slidersInteractor: VolumeDialogSlidersInteractor,
    private val sliderComponentFactory: VolumeDialogSliderComponent.Factory,
    val ringerInteractor: VolumeDialogRingerInteractor,
    val captionsViewModel: VolumeDialogCaptionsButtonViewModel,
    val settingsViewModel: VolumeDialogSettingsButtonViewModel,
    val appVolumeViewModel: VolumeDialogAppVolumeButtonViewModel,
    private val tracer: VolumeTracer,
    private val audioManager: AudioManager,
    private val activityStarter: ActivityStarter,
) {

    val packageManager: PackageManager
        get() = context.packageManager

    fun listAppVolumes(): List<AppVolume> = audioManager.listAppVolumes().filter { it.isActive }

    fun setAppLevel(packageName: String, volume: Float) {
        audioManager.setAppVolume(packageName, volume)
    }

    fun open(intent: Intent) = activityStarter.startActivity(intent, true)

    private val sliders = mutableMapOf<VolumeDialogSliderType, VolumeDialogSliderViewModel>()
    private val bounds = Rect()

    val isNotificationLinked: Boolean
        get() =
            runCatching { audioManager.getStreamTypeAlias(AudioManager.STREAM_NOTIFICATION) }
                .getOrNull() == AudioManager.STREAM_RING

    fun slider(type: VolumeDialogSliderType): VolumeDialogSliderViewModel =
        sliders.getOrPut(type) { sliderComponentFactory.create(type).sliderViewModel() }

    fun resetTimeout() = viewModel.resetDialogTimeout()

    fun CoroutineScope.bind(
        dialog: Dialog,
        style: Int,
        onLeft: MutableStateFlow<Boolean>,
        shouldAnimate: Boolean,
    ) {
        val root: ComposeView = dialog.requireViewById(com.android.systemui.res.R.id.volume_dialog)
        root.accessibilityDelegate = Accessibility(viewModel)
        root.setOnHoverListener { _, event ->
            viewModel.onHover(
                event.actionMasked == MotionEvent.ACTION_HOVER_ENTER ||
                    event.actionMasked == MotionEvent.ACTION_HOVER_MOVE
            )
            false
        }

        viewModel.dialogTitle
            .onEach { if (it.isNotEmpty()) dialog.window?.setTitle(it) }
            .launchInTraced("LVB#title", this)

        launchTraced("LVB#touchableRegion") {
            root.viewTreeObserver.listenToComputeInternalInsets {
                setTouchableInsets(InternalInsetsInfo.TOUCHABLE_INSETS_REGION)
                touchableRegion.set(bounds)
            }
        }

        launchTraced("LVB#insets") {
            root
                .onApplyWindowInsets { view, insets ->
                    val values =
                        insets.getInsets(
                            WindowInsets.Type.displayCutout() or
                                WindowInsets.Type.navigationBars() or
                                WindowInsets.Type.statusBars()
                        )
                    view.setPadding(values.left, values.top, values.right, values.bottom)
                    WindowInsets.CONSUMED
                }
                .awaitCancellationThenDispose()
        }

        root.setContent {
            PlatformTheme {
                val left by onLeft.collectAsState()
                LightningVolumePanel(this@LightningVolumeBinder, style, left) { panel ->
                    bounds.set(panel)
                    bounds.offset(root.paddingLeft, root.paddingTop)
                    root.requestLayout()
                }
            }
        }

        val distance = 48 * context.resources.displayMetrics.density
        fun hiddenX() =
            when (style) {
                STYLE_COLUMNS,
                STYLE_ORBIT,
                STYLE_SLIM -> if (onLeft.value) -distance else distance
                else -> 0f
            }
        val hiddenY =
            when (style) {
                STYLE_RIBBON,
                STYLE_ISLAND -> -distance
                STYLE_DOCK -> distance
                else -> 0f
            }
        if (shouldAnimate) {
            root.translationX = hiddenX()
            root.translationY = hiddenY
        } else {
            root.alpha = 1f
        }

        viewModel.dialogVisibilityModel
            .conflate()
            .onEach {
                when (it) {
                    is VolumeDialogVisibilityModel.Visible -> {
                        tracer.traceVisibilityEnd(it)
                        if (shouldAnimate) {
                            root
                                .animate()
                                .alpha(1f)
                                .translationX(0f)
                                .translationY(0f)
                                .setDuration(ANIMATION_MILLIS)
                                .suspendAnimate()
                        }
                    }
                    is VolumeDialogVisibilityModel.Dismissed -> {
                        tracer.traceVisibilityEnd(it)
                        if (shouldAnimate) {
                            root
                                .animate()
                                .alpha(0f)
                                .translationX(hiddenX())
                                .translationY(hiddenY)
                                .setDuration(ANIMATION_MILLIS)
                                .suspendAnimate()
                        }
                        dialog.dismiss()
                    }
                    is VolumeDialogVisibilityModel.Invisible -> {}
                }
            }
            .launchInTraced("LVB#visibility", this)
    }

    fun onRingerChanged(mode: Int) {
        Events.writeEvent(Events.EVENT_RINGER_TOGGLE, mode)
        if (mode == AudioManager.RINGER_MODE_NORMAL) ringerInteractor.scheduleTouchFeedback()
        resetTimeout()
    }

    private class Accessibility(private val viewModel: VolumeDialogViewModel) :
        View.AccessibilityDelegate() {

        override fun dispatchPopulateAccessibilityEvent(
            host: View,
            event: AccessibilityEvent,
        ): Boolean {
            val title = viewModel.dialogTitle.value
            if (title.isNotEmpty()) event.text.add(title)
            return true
        }

        override fun onRequestSendAccessibilityEvent(
            host: ViewGroup,
            child: View,
            event: AccessibilityEvent,
        ): Boolean {
            viewModel.resetDialogTimeout()
            return super.onRequestSendAccessibilityEvent(host, child, event)
        }
    }
}
