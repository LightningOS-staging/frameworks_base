/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

const val BLOCK_COLUMNS = 4

enum class BlockType(val minW: Int, val maxW: Int, val minH: Int, val maxH: Int) {
    TILE(1, 4, 1, 2),
    SHORTCUTS(2, 4, 1, 4),
    BAR(1, 4, 1, 3),
    MEDIA(2, 4, 1, 3),
}

enum class BlockId(val id: String, val type: BlockType) {
    WIFI("wifi", BlockType.TILE),
    BLUETOOTH("bt", BlockType.TILE),
    SHORTCUTS("box", BlockType.SHORTCUTS),
    BRIGHTNESS("bri", BlockType.BAR),
    DARK("dark", BlockType.TILE),
    VOLUME("vol", BlockType.BAR),
    SOUND("snd", BlockType.TILE),
    MEDIA("media", BlockType.MEDIA),
    CAST("cast", BlockType.TILE),
    CONTROLS("dev", BlockType.TILE),
}

enum class BlockGlass(val blur: Int) {
    CLEAR(12),
    FROSTED(34),
    SOLID(0),
}

data class GridBlock(val id: BlockId, val x: Int, val y: Int, val w: Int, val h: Int) {
    fun overlaps(other: GridBlock): Boolean =
        x < other.x + other.w &&
            other.x < x + w &&
            y < other.y + other.h &&
            other.y < y + h

    fun moveTo(column: Int, row: Int): GridBlock =
        copy(x = column.coerceIn(0, BLOCK_COLUMNS - w), y = row.coerceAtLeast(0))

    fun resize(width: Int, height: Int): GridBlock {
        val wide = width.coerceAtMost(minOf(id.type.maxW, BLOCK_COLUMNS - x))
        val w = wide.coerceAtLeast(id.type.minW)
        return copy(
            x = x.coerceAtMost(BLOCK_COLUMNS - w),
            w = w,
            h = height.coerceIn(id.type.minH, id.type.maxH),
        )
    }
}

/** Keeps the held block where it is and moves every other block up as far as it can go. */
fun arrangeBlocks(blocks: List<GridBlock>, held: BlockId? = null): List<GridBlock> {
    val placed = blocks.filter { it.id == held }.toMutableList()
    blocks
        .filter { it.id != held }
        .sortedWith(compareBy({ it.y }, { it.x }))
        .forEach { block ->
            var next = block.copy(y = 0)
            while (placed.any(next::overlaps)) next = next.copy(y = next.y + 1)
            placed.add(next)
        }
    return blocks.map { block -> placed.first { it.id == block.id } }
}

data class BlockLayout(
    val blocks: List<GridBlock> = DefaultBlocks,
    val glass: BlockGlass = BlockGlass.FROSTED,
) {
    fun encode(): String =
        "${glass.ordinal}|" +
            blocks.joinToString(";") { "${it.id.id}:${it.x},${it.y},${it.w},${it.h}" }

    companion object {
        private const val MAX_ROW = 64

        val DefaultBlocks =
            listOf(
                GridBlock(BlockId.WIFI, 0, 0, 2, 1),
                GridBlock(BlockId.BLUETOOTH, 2, 0, 2, 1),
                GridBlock(BlockId.SHORTCUTS, 0, 1, 4, 2),
                GridBlock(BlockId.BRIGHTNESS, 0, 3, 3, 1),
                GridBlock(BlockId.DARK, 3, 3, 1, 1),
                GridBlock(BlockId.VOLUME, 0, 4, 3, 1),
                GridBlock(BlockId.SOUND, 3, 4, 1, 1),
                GridBlock(BlockId.MEDIA, 0, 5, 4, 2),
                GridBlock(BlockId.CAST, 0, 7, 2, 1),
                GridBlock(BlockId.CONTROLS, 2, 7, 2, 1),
            )

        fun decode(value: String?): BlockLayout {
            val glass =
                value?.substringBefore('|')?.toIntOrNull()?.let { BlockGlass.entries.getOrNull(it) }
                    ?: BlockGlass.FROSTED
            val stored =
                value
                    .orEmpty()
                    .substringAfter('|', "")
                    .split(";")
                    .mapNotNull(::decodeBlock)
                    .distinctBy { it.id }
            val missing =
                DefaultBlocks.filter { default -> stored.none { it.id == default.id } }
                    .map { it.copy(y = it.y + if (stored.isEmpty()) 0 else MAX_ROW) }
            return BlockLayout(arrangeBlocks(stored + missing), glass)
        }

        private fun decodeBlock(entry: String): GridBlock? {
            val id = BlockId.entries.find { it.id == entry.substringBefore(':') } ?: return null
            val numbers = entry.substringAfter(':', "").split(",").mapNotNull(String::toIntOrNull)
            if (numbers.size != 4) return null
            val (x, y, w, h) = numbers
            return GridBlock(id, 0, y.coerceIn(0, MAX_ROW), 1, 1)
                .resize(w, h)
                .let { it.moveTo(x, it.y) }
        }
    }
}
