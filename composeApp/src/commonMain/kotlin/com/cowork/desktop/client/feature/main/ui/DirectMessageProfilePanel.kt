package com.cowork.desktop.client.feature.main.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cowork.desktop.client.domain.model.UserProfile
import com.cowork.desktop.client.ui.theme.CoworkNotch

@Composable
internal fun DirectMessageProfilePanel(
    user: UserProfile,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val displayName = user.directoryName()
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth()) {
                Spacer(
                    Modifier.fillMaxWidth().height(86.dp)
                        .background(colors.secondaryContainer),
                )
                Box(
                    Modifier.padding(start = 16.dp, top = 50.dp)
                        .background(colors.surface, CoworkNotch.md).padding(4.dp),
                ) {
                    DirectoryAvatar(profile = user, size = 72)
                }
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp)) {
                Text(displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (user.name.isNotBlank() && user.name != displayName) {
                    Text(user.name, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                Text(
                    user.status.directoryStatusLabel(),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                user.statusMessage?.takeIf(String::isNotBlank)?.let {
                    Text(it, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
                }
                user.description?.takeIf(String::isNotBlank)?.let {
                    HorizontalDivider(Modifier.padding(vertical = 16.dp))
                    Text("소개", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(it, modifier = Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
