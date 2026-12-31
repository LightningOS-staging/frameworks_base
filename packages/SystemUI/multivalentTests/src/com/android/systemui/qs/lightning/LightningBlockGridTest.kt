/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.systemui.SysuiTestCase
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

@SmallTest
@RunWith(AndroidJUnit4::class)
class LightningBlockGridTest : SysuiTestCase() {

    private fun List<GridBlock>.hasOverlap() =
        any { a -> any { b -> a.id != b.id && a.overlaps(b) } }

    @Test
    fun defaultLayoutIsAlreadyArranged() {
        assertThat(arrangeBlocks(BlockLayout.DefaultBlocks))
            .isEqualTo(BlockLayout.DefaultBlocks)
    }

    @Test
    fun heldBlockStaysAndOthersMakeRoom() {
        val moved =
            BlockLayout.DefaultBlocks.map {
                if (it.id == BlockId.MEDIA) it.moveTo(0, 0) else it
            }
        val arranged = arrangeBlocks(moved, BlockId.MEDIA)

        assertThat(arranged.first { it.id == BlockId.MEDIA }.y).isEqualTo(0)
        assertThat(arranged.first { it.id == BlockId.WIFI }.y).isEqualTo(2)
        assertThat(arranged.hasOverlap()).isFalse()
    }

    @Test
    fun resizeStaysInsideTheLimits() {
        val dark = GridBlock(BlockId.DARK, 3, 0, 1, 1)

        assertThat(dark.resize(9, 9)).isEqualTo(GridBlock(BlockId.DARK, 3, 0, 1, 2))
        assertThat(GridBlock(BlockId.SHORTCUTS, 3, 0, 2, 1).resize(0, 0))
            .isEqualTo(GridBlock(BlockId.SHORTCUTS, 2, 0, 2, 1))
    }

    @Test
    fun layoutSurvivesEncodingAndBadInput() {
        val layout = BlockLayout(glass = BlockGlass.SOLID)
        assertThat(BlockLayout.decode(layout.encode())).isEqualTo(layout)
        assertThat(BlockLayout.decode(null)).isEqualTo(BlockLayout())

        val broken = BlockLayout.decode("7|nope:1,1,1,1;wifi:a;bt:99,-4,99,99;bt:0,0,1,1")
        assertThat(broken.glass).isEqualTo(BlockGlass.FROSTED)
        assertThat(broken.blocks.map { it.id }.toSet()).isEqualTo(BlockId.entries.toSet())
        assertThat(broken.blocks.first()).isEqualTo(GridBlock(BlockId.BLUETOOTH, 0, 0, 4, 2))
        assertThat(broken.blocks.hasOverlap()).isFalse()
    }
}
