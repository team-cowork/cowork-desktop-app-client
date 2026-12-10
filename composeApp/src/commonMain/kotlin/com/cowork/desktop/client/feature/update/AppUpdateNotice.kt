package com.cowork.desktop.client.feature.update

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
internal fun AppUpdateNotice(updates: AppUpdateState, isConnected: Boolean, modifier: Modifier = Modifier) {
    LaunchedEffect(updates, isConnected) {
        if (isConnected && updates.latest == null) updates.check()
    }
    val release = updates.available ?: return
    var expanded by remember(release.tag) { mutableStateOf(true) }
    val timeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
        originalTimeoutMillis = 8_000, containsIcons = true, containsText = true, containsControls = true,
    ) ?: 8_000L
    LaunchedEffect(release.tag, expanded, updates.busy, updates.failure, timeout) {
        if (expanded && !updates.busy && updates.failure == null) {
            delay(timeout)
            expanded = false
        }
    }

    if (!expanded) {
        AssistChip(
            onClick = { expanded = true },
            label = { Text(if (updates.busy) "업데이트 중…" else "업데이트") },
            leadingIcon = { Icon(Icons.Rounded.SystemUpdateAlt, null, Modifier.size(16.dp)) },
            colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = modifier,
        )
        return
    }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Icon(Icons.Rounded.SystemUpdateAlt, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Text("cowork ${release.version} 업데이트", style = MaterialTheme.typography.titleSmall)
            }
            updates.failure?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { expanded = false }) { Text(if (updates.busy) "접기" else "나중에") }
                Button(onClick = updates::installAvailable, enabled = !updates.busy) {
                    Text(when {
                        updates.busy -> "업데이트 중…"
                        release.installerUrl == null -> "릴리스 열기"
                        else -> "지금 업데이트"
                    })
                }
            }
        }
    }
}
