package com.example.taikoban.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.example.taikoban.R
import com.example.taikoban.ui.taiko.TaikoColors
import com.example.taikoban.ui.taiko.TaikoIconButton
import com.example.taikoban.viewModels.LocalScoreBoardViewModel

/**
 * Syncs now, and spins whenever a sync is running, even one the app started itself. Only there when
 * signed in: signed out, there's nothing to sync.
 */
@Composable
fun SyncButton(viewModel: LocalScoreBoardViewModel, modifier: Modifier = Modifier) {
    if (!viewModel.account.syncs) return
    TaikoIconButton(
        icon = Icons.Default.Refresh,
        description = stringResource(R.string.syncNow),
        onClick = { viewModel.syncNow() },
        spinning = viewModel.syncing,
        color = TaikoColors.Teal,
        modifier = modifier.testTag("syncButton"),
    )
}
