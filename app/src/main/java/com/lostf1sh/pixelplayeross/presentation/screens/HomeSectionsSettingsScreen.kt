package com.lostf1sh.pixelplayeross.presentation.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.preferences.HomeSection
import com.lostf1sh.pixelplayeross.data.preferences.HomeSections
import com.lostf1sh.pixelplayeross.presentation.components.MiniPlayerHeight
import com.lostf1sh.pixelplayeross.presentation.components.ReorderEntry
import com.lostf1sh.pixelplayeross.presentation.components.ReorderResetDialog
import com.lostf1sh.pixelplayeross.presentation.components.rememberKeyReorderState
import com.lostf1sh.pixelplayeross.presentation.components.reorderableRows
import com.lostf1sh.pixelplayeross.presentation.utils.LocalAppHapticsConfig
import com.lostf1sh.pixelplayeross.presentation.utils.performAppCompatHapticFeedback
import com.lostf1sh.pixelplayeross.presentation.viewmodel.HomeSectionsSettingsViewModel
import kotlinx.collections.immutable.toImmutableList

private val CollapsedTopBarHeight = 64.dp
private val SegmentedRowGap = 2.dp

/** Chooses which sections Home shows and drags them into order. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeSectionsSettingsScreen(
    onBackClick: () -> Unit,
    viewModel: HomeSectionsSettingsViewModel = hiltViewModel()
) {
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    var showResetDialog by rememberSaveable { mutableStateOf(false) }

    val order = sections?.order
    val keys = remember(order) { order.orEmpty().map { it.storageKey }.toImmutableList() }
    val entriesByKey = HomeSection.entries.associate { section ->
        section.storageKey to ReorderEntry(
            key = section.storageKey,
            label = stringResource(section.labelRes()),
            icon = rememberVectorPainter(section.icon())
        )
    }

    val listState = rememberLazyListState()
    val bottomClearance = MiniPlayerHeight +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp
    val reorderState = rememberKeyReorderState(
        listState = listState,
        keys = { viewModel.sections.value?.order.orEmpty().map { it.storageKey } },
        onReorder = viewModel::reorder,
        scrollThresholdPadding = PaddingValues(
            top = CollapsedTopBarHeight + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
            bottom = bottomClearance
        )
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.home_sections_title)) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showResetDialog = true },
                        enabled = sections != null && sections != HomeSections.DEFAULT,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, stringResource(R.string.cd_reset))
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = bottomClearance
            ),
            verticalArrangement = Arrangement.spacedBy(SegmentedRowGap)
        ) {
            item(key = "home_sections_intro", contentType = "intro") {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.home_sections_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.home_sections_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            reorderableRows(
                keys = keys,
                entriesByKey = entriesByKey,
                reorderState = reorderState,
                onDropped = viewModel::save
            ) { key ->
                val section = HomeSection.fromStorageKey(key) ?: return@reorderableRows
                SectionSwitch(
                    label = stringResource(section.labelRes()),
                    checked = sections?.shows(section) == true,
                    onCheckedChange = { viewModel.setVisible(section, it) }
                )
            }
        }
    }

    if (showResetDialog) {
        ReorderResetDialog(
            title = stringResource(R.string.home_sections_reset_title),
            body = stringResource(R.string.home_sections_reset_body),
            onReset = viewModel::reset,
            onDismiss = { showResetDialog = false }
        )
    }
}

@Composable
private fun SectionSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val view = LocalView.current
    val appHapticsConfig = LocalAppHapticsConfig.current
    Switch(
        checked = checked,
        onCheckedChange = { isChecked ->
            performAppCompatHapticFeedback(
                view,
                appHapticsConfig,
                if (isChecked) HapticFeedbackConstantsCompat.TOGGLE_ON else HapticFeedbackConstantsCompat.TOGGLE_OFF
            )
            onCheckedChange(isChecked)
        },
        modifier = Modifier.semantics { contentDescription = label }
    )
}

@StringRes
private fun HomeSection.labelRes(): Int = when (this) {
    HomeSection.YOUR_MIX -> R.string.home_your_mix_queue_name
    HomeSection.RECAP -> R.string.home_sections_recap
    HomeSection.DAILY_MIX -> R.string.presentation_batch_b_daily_mix_title
    HomeSection.RECENTLY_PLAYED -> R.string.presentation_batch_g_recently_played_title
    HomeSection.RECENTLY_ADDED -> R.string.home_recently_added_title
    HomeSection.LISTENING_STATS -> R.string.presentation_batch_g_stats_overview_title
}

private fun HomeSection.icon(): ImageVector = when (this) {
    HomeSection.YOUR_MIX -> Icons.Rounded.Shuffle
    HomeSection.RECAP -> Icons.Rounded.Celebration
    HomeSection.DAILY_MIX -> Icons.Rounded.Today
    HomeSection.RECENTLY_PLAYED -> Icons.Rounded.History
    HomeSection.RECENTLY_ADDED -> Icons.Rounded.LibraryAdd
    HomeSection.LISTENING_STATS -> Icons.Rounded.BarChart
}
