package com.mybbm.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

enum class SheetDetent {
    PEEK,
    COMPACT,
    EXPANDED
}

/**
 * State pengontrol 3 tahap posisi BottomSheet (PEEK ~46dp, COMPACT ~44%, EXPANDED ~92%).
 * Menyediakan method suspend expand(), collapse(), dan minimize() untuk dipanggil via coroutine.
 */
class BottomSheetState(
    initialDetent: SheetDetent = SheetDetent.COMPACT
) {
    var detent by mutableStateOf(initialDetent)

    val isExpanded: Boolean
        get() = detent == SheetDetent.EXPANDED

    val isPeek: Boolean
        get() = detent == SheetDetent.PEEK

    suspend fun expand() {
        detent = SheetDetent.EXPANDED
    }

    suspend fun collapse() {
        detent = SheetDetent.COMPACT
    }

    suspend fun minimize() {
        detent = SheetDetent.PEEK
    }
}

@Composable
fun rememberBottomSheetState(initialDetent: SheetDetent = SheetDetent.COMPACT): BottomSheetState {
    return remember { BottomSheetState(initialDetent) }
}

/**
 * Menentukan detent tujuan (PEEK / COMPACT / EXPANDED) setelah pengguna selesai menggeser (drag/fling).
 * - cumulativeDragPx > 0 : geser turun (memperkecil panel)
 * - cumulativeDragPx < 0 : geser naik (memperbesar panel)
 */
internal fun resolveSheetDetentAfterDrag(
    currentDetent: SheetDetent,
    cumulativeDragPx: Float,
    velocityPxPerSec: Float,
    stepThresholdPx: Float,
    jumpThresholdPx: Float = stepThresholdPx * 12f,
    stepVelocityThresholdPxPerSec: Float = 250f,
    jumpVelocityThresholdPxPerSec: Float = 2200f
): SheetDetent {
    return when (currentDetent) {
        SheetDetent.EXPANDED -> {
            if (velocityPxPerSec < -stepVelocityThresholdPxPerSec) {
                SheetDetent.EXPANDED
            } else if (
                cumulativeDragPx > jumpThresholdPx ||
                (velocityPxPerSec > jumpVelocityThresholdPxPerSec && cumulativeDragPx > 0f)
            ) {
                SheetDetent.PEEK
            } else if (
                cumulativeDragPx > stepThresholdPx ||
                velocityPxPerSec > stepVelocityThresholdPxPerSec
            ) {
                SheetDetent.COMPACT
            } else {
                SheetDetent.EXPANDED
            }
        }
        SheetDetent.COMPACT -> {
            when {
                velocityPxPerSec < -stepVelocityThresholdPxPerSec -> SheetDetent.EXPANDED
                velocityPxPerSec > stepVelocityThresholdPxPerSec -> SheetDetent.PEEK
                cumulativeDragPx < -stepThresholdPx -> SheetDetent.EXPANDED
                cumulativeDragPx > stepThresholdPx -> SheetDetent.PEEK
                else -> SheetDetent.COMPACT
            }
        }
        SheetDetent.PEEK -> {
            if (velocityPxPerSec > stepVelocityThresholdPxPerSec) {
                SheetDetent.PEEK
            } else if (
                cumulativeDragPx < -jumpThresholdPx ||
                (velocityPxPerSec < -jumpVelocityThresholdPxPerSec && cumulativeDragPx < 0f)
            ) {
                SheetDetent.EXPANDED
            } else if (
                cumulativeDragPx < -stepThresholdPx ||
                velocityPxPerSec < -stepVelocityThresholdPxPerSec
            ) {
                SheetDetent.COMPACT
            } else {
                SheetDetent.PEEK
            }
        }
    }
}

/**
 * NestedScrollConnection bersama agar tarikan turun/naik dari konten scrollable di dalam BottomSheet
 * saat mencapai batas scroll langsung menarik panel BottomSheet secara 1:1 di seluruh 3 tahap detent.
 */
@Composable
internal fun rememberBottomSheetNestedScrollConnection(
    currentDetent: SheetDetent,
    getDragOffsetPx: () -> Float,
    onDragDelta: (Float) -> Unit,
    onDragFinished: (Float) -> Unit
): NestedScrollConnection {
    val detentState by rememberUpdatedState(currentDetent)
    val currentOnDragFinished by rememberUpdatedState(onDragFinished)

    return remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val offset = getDragOffsetPx()
                if (source == NestedScrollSource.UserInput) {
                    if (offset > 0f && available.y < 0f) {
                        val consumed = available.y.coerceAtLeast(-offset)
                        onDragDelta(consumed)
                        return Offset(0f, consumed)
                    } else if (offset < 0f && available.y > 0f) {
                        val consumed = available.y.coerceAtMost(-offset)
                        onDragDelta(consumed)
                        return Offset(0f, consumed)
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (detentState != SheetDetent.PEEK && available.y > 0f) {
                        onDragDelta(available.y)
                        return Offset(0f, available.y)
                    } else if (detentState != SheetDetent.EXPANDED && available.y < 0f) {
                        onDragDelta(available.y)
                        return Offset(0f, available.y)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (getDragOffsetPx() != 0f) {
                    currentOnDragFinished(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }
}
