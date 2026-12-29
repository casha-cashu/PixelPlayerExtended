package com.lostf1sh.pixelplayeross.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.HapticFeedbackConstantsCompat
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.presentation.utils.LocalAppHapticsConfig
import com.lostf1sh.pixelplayeross.presentation.utils.getSegmentedItemShape
import com.lostf1sh.pixelplayeross.presentation.utils.performAppCompatHapticFeedback
import kotlinx.collections.immutable.ImmutableList
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Something the user can show, hide and move in [reorderableRows]. */
@Immutable
internal class ReorderEntry(val key: String, val label: String, val icon: Painter)

private val SegmentedGroupCorner = 24.dp
private val SegmentedRowCorner = 6.dp
private val DraggedRowShape = RoundedCornerShape(SegmentedGroupCorner)

internal fun moveByKey(keys: List<String>, fromKey: Any?, toKey: Any?): List<String>? {
    val fromIndex = keys.indexOf(fromKey as? String ?: return null)
    val toIndex = keys.indexOf(toKey as? String ?: return null)
    if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return null
    return keys.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
}

@Composable
internal fun rememberKeyReorderState(
    listState: LazyListState,
    keys: () -> List<String>,
    onReorder: (List<String>) -> Unit,
    scrollThresholdPadding: PaddingValues = PaddingValues(0.dp)
): ReorderableLazyListState {
    val view = LocalView.current
    val appHapticsConfig = LocalAppHapticsConfig.current
    return rememberReorderableLazyListState(
        lazyListState = listState,
        scrollThresholdPadding = scrollThresholdPadding,
        onMove = { from, to ->
            val moved = moveByKey(keys(), from.key, to.key)
                ?: return@rememberReorderableLazyListState
            onReorder(moved)
            performAppCompatHapticFeedback(
                view,
                appHapticsConfig,
                HapticFeedbackConstantsCompat.SEGMENT_FREQUENT_TICK
            )
        }
    )
}

internal fun LazyListScope.reorderableRows(
    keys: ImmutableList<String>,
    entriesByKey: Map<String, ReorderEntry>,
    reorderState: ReorderableLazyListState,
    onDropped: () -> Unit = {},
    trailing: @Composable (key: String) -> Unit
) {
    itemsIndexed(keys, key = { _, key -> key }, contentType = { _, _ -> "visible" }) { index, key ->
        val view = LocalView.current
        val appHapticsConfig = LocalAppHapticsConfig.current
        val entry = entriesByKey[key]
        ReorderableItem(reorderState, key = key) { isDragging ->
            val shape: Shape = if (isDragging) {
                DraggedRowShape
            } else {
                getSegmentedItemShape(index, keys.size, SegmentedGroupCorner, SegmentedRowCorner)
            }
            Surface(
                shape = shape,
                color = if (isDragging) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                shadowElevation = if (isDragging) 6.dp else 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledIconButton(
                        onClick = {},
                        modifier = Modifier
                            .draggableHandle(
                                onDragStarted = {
                                    performAppCompatHapticFeedback(
                                        view,
                                        appHapticsConfig,
                                        HapticFeedbackConstantsCompat.GESTURE_START
                                    )
                                },
                                onDragStopped = {
                                    performAppCompatHapticFeedback(
                                        view,
                                        appHapticsConfig,
                                        HapticFeedbackConstantsCompat.GESTURE_END
                                    )
                                    onDropped()
                                }
                            )
                            .size(44.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = stringResource(R.string.cd_drag_handle)
                        )
                    }
                    entry?.icon?.let { painter ->
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painter,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = entry?.label ?: key,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    )
                    trailing(key)
                }
            }
        }
    }
}

@Composable
internal fun ReorderResetDialog(
    title: String,
    body: String,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(
                onClick = {
                    onReset()
                    onDismiss()
                }
            ) {
                Text(stringResource(R.string.action_reset), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    )
}
