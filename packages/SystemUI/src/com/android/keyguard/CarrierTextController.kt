/*
 * Copyright (C) 2021 The Android Open Source Project
 * Copyright (C) 2026 LightningOS
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.keyguard

import com.android.systemui.util.ViewController
import javax.inject.Inject

/** Controller for [CarrierText]. */
class CarrierTextController
@Inject
constructor(view: CarrierText, carrierTextManagerBuilder: CarrierTextManager.Builder) :
    ViewController<CarrierText>(view) {

    private val carrierTextManager: CarrierTextManager =
        carrierTextManagerBuilder
            .setShowAirplaneMode(mView.showAirplaneMode)
            .setShowMissingSim(mView.showMissingSim)
            .setDebugLocationString(mView.debugLocation)
            .build()

    private val carrierTextCallback: CarrierTextManager.CarrierTextCallback =
        object : CarrierTextManager.CarrierTextCallback {
            override fun updateCarrierInfo(info: CarrierTextManager.CarrierTextCallbackInfo) {
                mView.text = info.carrierText
            }
        }

    public override fun onViewAttached() {
        carrierTextManager.setListening(carrierTextCallback)
    }

    public override fun onViewDetached() {
        carrierTextManager.setListening(null)
    }
}
