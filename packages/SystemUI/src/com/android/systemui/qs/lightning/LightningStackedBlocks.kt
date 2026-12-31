/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

enum class StackedBlock(val id: String) {
    PAIR("pair"),
    GRID("grid"),
    SLIDERS("sliders"),
    MEDIA("media"),
    QUICK("quick"),
    BOTTOM("bottom"),
}

data class StackedBlocks(
    val order: List<StackedBlock> = StackedBlock.entries,
    val hidden: Set<StackedBlock> = emptySet(),
) {
    fun move(block: StackedBlock, delta: Int): StackedBlocks {
        val from = order.indexOf(block)
        val to = (from + delta).coerceIn(0, order.lastIndex)
        return copy(order = order.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun show(block: StackedBlock, visible: Boolean): StackedBlocks =
        copy(hidden = if (visible) hidden - block else hidden + block)

    fun encode(): String = order.joinToString(",") { if (it in hidden) "-${it.id}" else it.id }

    companion object {
        fun decode(value: String?): StackedBlocks {
            val order = mutableListOf<StackedBlock>()
            val hidden = mutableSetOf<StackedBlock>()
            value.orEmpty().split(",").forEach { entry ->
                val id = entry.removePrefix("-")
                val block = StackedBlock.entries.find { it.id == id }
                if (block != null && block !in order) {
                    order += block
                    if (entry != id) hidden += block
                }
            }
            return StackedBlocks(order + (StackedBlock.entries - order.toSet()), hidden)
        }
    }
}

data class StackedTiles(
    val pair: List<String>,
    val grid: List<String>,
    val quick: List<String>,
    val bottom: List<String>,
)

fun stackedTiles(specs: List<String>): StackedTiles {
    fun pick(vararg choices: List<String>): List<String> =
        choices.mapNotNull { names -> names.firstOrNull { it in specs } }

    val pair = pick(listOf("wifi", "internet"), listOf("bt"))
    val quick = pick(listOf("cast"), listOf("modes_dnd", "dnd"))
    val bottom = pick(listOf("controls"), listOf("screenrecord"))
    return StackedTiles(pair, specs - (pair + quick + bottom).toSet(), quick, bottom)
}
