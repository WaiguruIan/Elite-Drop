package com.example.filedrop.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun Modifier.drawVerticalScrollbar(
    state: LazyListState,
    width: Dp = 6.dp,
    color: Color = Color(0xFF008080).copy(alpha = 0.6f)
): Modifier {
    val coroutineScope = rememberCoroutineScope()
    val targetAlpha = if (state.isScrollInProgress) 1f else 0f
    val duration = if (state.isScrollInProgress) 150 else 500
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = duration),
        label = "scrollbar_alpha"
    )

    return this
        .pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { },
                onDrag = { change, dragAmount ->
                    val totalItems = state.layoutInfo.totalItemsCount
                    if (totalItems > 0) {
                        val scrollPercentage = (change.position.y / size.height).coerceIn(0f, 1f)
                        val targetIndex = (totalItems * scrollPercentage).toInt()
                        coroutineScope.launch {
                            state.scrollToItem(targetIndex.coerceAtMost(totalItems - 1))
                        }
                    }
                }
            )
        }
        .drawWithContent {
            drawContent()

            val firstVisibleElementIndex = state.layoutInfo.visibleItemsInfo.firstOrNull()?.index
            val needDrawScrollbar = state.isScrollInProgress || alpha > 0.0f

            if (needDrawScrollbar && firstVisibleElementIndex != null) {
                val elementCount = state.layoutInfo.totalItemsCount
                val visibleElementCount = state.layoutInfo.visibleItemsInfo.size
                val scrollbarHeight = (size.height / elementCount) * visibleElementCount
                val scrollbarOffsetY = (size.height / elementCount) * firstVisibleElementIndex

                drawRect(
                    color = color.copy(alpha = alpha),
                    topLeft = Offset(size.width - width.toPx(), scrollbarOffsetY.coerceIn(0f, size.height - scrollbarHeight)),
                    size = Size(width.toPx(), scrollbarHeight.coerceAtLeast(10.dp.toPx()))
                )
            }
        }
}

@Composable
fun Modifier.drawVerticalScrollbar(
    state: LazyGridState,
    width: Dp = 6.dp,
    color: Color = Color(0xFF008080).copy(alpha = 0.6f)
): Modifier {
    val coroutineScope = rememberCoroutineScope()
    val targetAlpha = if (state.isScrollInProgress) 1f else 0f
    val duration = if (state.isScrollInProgress) 150 else 500
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = duration),
        label = "scrollbar_alpha"
    )

    return this
        .pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { },
                onDrag = { change, _ ->
                    val totalItems = state.layoutInfo.totalItemsCount
                    if (totalItems > 0) {
                        val scrollPercentage = (change.position.y / size.height).coerceIn(0f, 1f)
                        val targetIndex = (totalItems * scrollPercentage).toInt()
                        coroutineScope.launch {
                            state.scrollToItem(targetIndex.coerceAtMost(totalItems - 1))
                        }
                    }
                }
            )
        }
        .drawWithContent {
            drawContent()

            val firstVisibleElementIndex = state.layoutInfo.visibleItemsInfo.firstOrNull()?.index
            val needDrawScrollbar = state.isScrollInProgress || alpha > 0.0f

            if (needDrawScrollbar && firstVisibleElementIndex != null) {
                val totalItems = state.layoutInfo.totalItemsCount
                val columns = 3
                val totalRows = (totalItems + columns - 1) / columns
                val visibleRows = (state.layoutInfo.visibleItemsInfo.size + columns - 1) / columns
                val firstVisibleRow = firstVisibleElementIndex / columns

                if (totalRows > 0) {
                    val scrollbarHeight = (size.height / totalRows) * visibleRows
                    val scrollbarOffsetY = (size.height / totalRows) * firstVisibleRow

                    drawRect(
                        color = color.copy(alpha = alpha),
                        topLeft = Offset(size.width - width.toPx(), scrollbarOffsetY.coerceIn(0f, size.height - scrollbarHeight)),
                        size = Size(width.toPx(), scrollbarHeight.coerceAtLeast(10.dp.toPx()))
                    )
                }
            }
        }
}
