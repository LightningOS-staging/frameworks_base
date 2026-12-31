/*
 * Copyright (C) 2026 The Android Open Source Project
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

import android.testing.TestableLooper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.systemui.SysuiTestCase
import com.android.systemui.kosmos.runTest
import com.android.systemui.testKosmos
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify

@SmallTest
@RunWith(AndroidJUnit4::class)
@TestableLooper.RunWithLooper
class CarrierTextControllerTest : SysuiTestCase() {

    private val kosmos = testKosmos()
    private val view = mock<CarrierText>()

    private lateinit var underTest: CarrierTextController

    @Before
    fun setUp() {
        underTest = CarrierTextController(view, kosmos.carrierTextManagerBuilder)
        underTest.init()
    }

    @Test
    fun onViewAttached_neverStartsMarquee() = kosmos.runTest {
        underTest.onViewAttached()

        verify(view, never()).setSelected(true)
    }
}
