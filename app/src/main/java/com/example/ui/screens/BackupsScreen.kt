package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.tr
import com.example.core.data.BackupDestination
import com.example.core.data.BackupMetadata
import com.example.core.data.BackupScheduleType
import com.example.core.data.ServerMetadata
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FrostedPillButton
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalLunarColors
import com.example.ui.viewmodel.MoonHostUiState

@Composable
fun BackupsScreen(
    state: MoonHostUiState,
    onCreateBackup: (ServerMetadata, BackupDestination) -> Unit,
    onRestoreBackup: (ServerMetadata, String) -> Unit,
    onUpdateSchedule: (ServerMetadata, BackupScheduleType) -> Unit,
    onRunSchedulerNow: () -> Unit
) {
    val lunar = LocalLunarColors.current
    val selectedServer = state.activeServer ?: state.servers.firstOrNull()
    var selectedDestination by remember { mutableStateOf(BackupDestination.DEVICE) }
    var pendingRestore by remember { mutableStateOf<BackupMetadata?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    tr("backups_title"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    "Termux-side POSIX traps guarantee save-on recovery even if SSH drops mid-backup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (selectedServer != null) {
            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            TintedIconBadge(Icons.Rounded.Shield, lunar.online, 40.dp)
                            Column {
                                Text(tr("target_server"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(selectedServer.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Text(
                        text = tr("backup_destination_label"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple(BackupDestination.DEVICE, tr("backup_dest_device"), Icons.Rounded.PhoneAndroid),
                            Triple(BackupDestination.GOOGLE_DRIVE, tr("backup_dest_drive"), Icons.Rounded.CloudUpload)
                        ).forEach { (dest, label, icon) ->
                            val selected = selectedDestination == dest
                            Surface(
                                onClick = { selectedDestination = dest },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
                                border = if (selected) null else BorderStroke(1.dp, lunar.cardBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("backup_dest_${dest.name.lowercase()}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) Color.White else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = if (selectedDestination == BackupDestination.GOOGLE_DRIVE) {
                            tr("backup_dest_drive_desc")
                        } else {
                            tr("backup_dest_device_desc")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (state.isBackingUpToDrive) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(tr("backup_preparing_drive"), style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        GradientPrimaryButton(
                            text = if (selectedDestination == BackupDestination.GOOGLE_DRIVE) {
                                tr("back_up_to_drive")
                            } else {
                                tr("back_up_to_device")
                            },
                            icon = if (selectedDestination == BackupDestination.GOOGLE_DRIVE) {
                                Icons.Rounded.CloudUpload
                            } else {
                                Icons.Rounded.Backup
                            },
                            onClick = { onCreateBackup(selectedServer, selectedDestination) },
                            testTag = "backups_create_now_button"
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text("Termux Schedule (Persists across restarts)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            BackupScheduleType.OFF,
                            BackupScheduleType.HOURS_6,
                            BackupScheduleType.HOURS_12,
                            BackupScheduleType.HOURS_24
                        ).forEach { sched ->
                            val selected = state.profile?.autoBackupDefaultInterval == sched.name
                            Surface(
                                onClick = { onUpdateSchedule(selectedServer, sched) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
                                border = if (selected) null else BorderStroke(1.dp, lunar.cardBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = sched.label.replace("Every ", "").replace(" hours", "h"),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    FrostedPillButton(
                        text = "Check Missed Jobs Now",
                        onClick = onRunSchedulerNow
                    )
                }
            }
        }

        if (state.backups.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Backup,
                    title = "No backups recorded yet",
                    subtitle = "Backups are stored locally on Termux (~/MoonHost/backups) and verified with SHA-256 checksums. Only metadata syncs to the cloud."
                )
            }
        } else {
            items(state.backups, key = { it.id }) { bkp ->
                val isIncomplete = bkp.archiveName.endsWith(".part") || bkp.status != "COMPLETE"
                val ownerSrv = state.servers.firstOrNull { it.id == bkp.serverId }
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            val isDrive = bkp.storageLocation == BackupDestination.GOOGLE_DRIVE.storageLocation
                            TintedIconBadge(
                                icon = if (isDrive) Icons.Rounded.CloudUpload else Icons.Rounded.PhoneAndroid,
                                tint = if (isIncomplete) lunar.warning else if (isDrive) MaterialTheme.colorScheme.primary else lunar.online,
                                size = 38.dp
                            )
                            Column {
                                Text(bkp.archiveName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${bkp.software ?: "Minecraft"} ${bkp.minecraftVersion ?: ""} • ${if (isDrive) tr("backup_dest_drive") else tr("backup_dest_device")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusPill(
                            label = if (isIncomplete) "Incomplete" else "Verified",
                            color = if (isIncomplete) lunar.warning else lunar.online
                        )
                    }
                    if (!isIncomplete && ownerSrv != null && bkp.storageLocation != BackupDestination.GOOGLE_DRIVE.storageLocation) {
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                onClick = { pendingRestore = bkp },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(tr("safe_restore"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    val toRestore = pendingRestore
    if (toRestore != null) {
        val srv = state.servers.firstOrNull { it.id == toRestore.serverId }
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            shape = RoundedCornerShape(24.dp),
            icon = { TintedIconBadge(Icons.Rounded.Restore, MaterialTheme.colorScheme.primary, 46.dp) },
            title = { Text(tr("safe_restore"), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "MoonHost will verify checksum & archive paths, protect internal lock/state files, create a rollback snapshot, and swap files from ${toRestore.archiveName}.\n\nEnsure the server is stopped first."
                )
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        if (srv != null) onRestoreBackup(srv, toRestore.archiveName)
                        pendingRestore = null
                    }
                ) { Text(tr("restore")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) { Text(tr("cancel")) }
            }
        )
    }
}
