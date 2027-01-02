package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.tr
import com.example.core.data.ServerMetadata
import com.example.core.data.ServerPropertiesCodec
import com.example.core.network.MinecraftSoftwareCatalog
import com.example.core.network.MinecraftSoftwareDef
import com.example.ui.components.FrostedPillButton
import com.example.ui.components.FrostedTextField
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalLunarColors
import com.example.ui.viewmodel.MoonHostUiState
import kotlin.random.Random

@Composable
fun AternosPlayersTab(onSendCommand: (String) -> Unit) {
    val lunar = LocalLunarColors.current
    var playerName by remember { mutableStateOf("") }
    var ipAddress by remember { mutableStateOf("") }

    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TintedIconBadge(Icons.Rounded.Group, lunar.teal, 38.dp)
                    Text(tr("players_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(tr("players_desc"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FrostedTextField(
                    value = playerName,
                    onValueChange = { playerName = it },
                    placeholder = tr("players_username_hint"),
                    leadingIcon = Icons.Rounded.Group,
                    testTag = "players_name_input"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { if (playerName.isNotBlank()) onSendCommand("op ${playerName.trim()}") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("OP") }
                    OutlinedButton(onClick = { if (playerName.isNotBlank()) onSendCommand("deop ${playerName.trim()}") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("De-OP") }
                    OutlinedButton(onClick = { if (playerName.isNotBlank()) onSendCommand("kick ${playerName.trim()}") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Kick") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { if (playerName.isNotBlank()) onSendCommand("ban ${playerName.trim()}") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Ban") }
                    OutlinedButton(onClick = { if (playerName.isNotBlank()) onSendCommand("pardon ${playerName.trim()}") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Pardon") }
                    OutlinedButton(onClick = { onSendCommand("list") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("List") }
                }
            }
        }

        item {
            GlassCard {
                Text(tr("players_whitelist_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { onSendCommand("whitelist on") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(tr("btn_on")) }
                    OutlinedButton(onClick = { onSendCommand("whitelist off") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(tr("btn_off")) }
                    OutlinedButton(onClick = { onSendCommand("whitelist reload") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(tr("refresh")) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { if (playerName.isNotBlank()) onSendCommand("whitelist add ${playerName.trim()}") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(tr("players_wl_add")) }
                    OutlinedButton(onClick = { if (playerName.isNotBlank()) onSendCommand("whitelist remove ${playerName.trim()}") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(tr("players_wl_remove")) }
                }
            }
        }

        item {
            GlassCard {
                Text(tr("players_ip_ban_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FrostedTextField(
                    value = ipAddress,
                    onValueChange = { ipAddress = it },
                    placeholder = "203.0.113.10",
                    leadingIcon = Icons.Rounded.Public
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { if (ipAddress.isNotBlank()) onSendCommand("ban-ip ${ipAddress.trim()}") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Ban IP") }
                    OutlinedButton(onClick = { if (ipAddress.isNotBlank()) onSendCommand("pardon-ip ${ipAddress.trim()}") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Pardon IP") }
                }
            }
        }
    }
}

@Composable
fun AternosSoftwareTab(
    server: ServerMetadata,
    def: MinecraftSoftwareDef,
    state: MoonHostUiState,
    onFetchVersions: (String) -> Unit,
    onSwitchSoftwareVersion: (softwareId: String, mcVersion: String, customJarUrl: String, backupFirst: Boolean) -> Unit
) {
    val lunar = LocalLunarColors.current
    var targetSoftware by remember(server.id, server.software) { mutableStateOf(server.software) }
    var targetVersion by remember(server.id, server.minecraftVersion) { mutableStateOf(server.minecraftVersion) }
    var customJarUrl by remember { mutableStateOf("") }
    var channelFilter by remember { mutableStateOf("RELEASE") }
    var versionQuery by remember { mutableStateOf("") }
    var backupFirst by remember { mutableStateOf(true) }
    var showConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(targetSoftware) {
        if (!MinecraftSoftwareCatalog.requiresCustomUrl(targetSoftware)) {
            channelFilter = when (targetSoftware) {
                "SNAPSHOT", "BEDROCK_PREVIEW" -> "SNAPSHOT"
                "ARCLIGHT", "BEDROCK" -> "ALL"
                else -> "RELEASE"
            }
            onFetchVersions(targetSoftware)
        }
    }

    val filteredVersions = remember(state.softwareVersions, channelFilter, versionQuery) {
        state.softwareVersions.filter { opt ->
            val chOk = when (channelFilter) {
                "RELEASE" -> opt.channel == "RELEASE"
                "SNAPSHOT" -> opt.channel == "SNAPSHOT"
                "OLD" -> opt.channel == "OLD_BETA" || opt.channel == "OLD_ALPHA" || opt.minecraftVersion.startsWith("1.1") || opt.minecraftVersion.startsWith("1.8") || opt.minecraftVersion.startsWith("1.7")
                else -> true
            }
            val qOk = versionQuery.isBlank() || opt.minecraftVersion.contains(versionQuery.trim(), true)
            chOk && qOk
        }
    }

    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TintedIconBadge(Icons.Rounded.Code, lunar.violet, 40.dp)
                    Column {
                        Text("${def.displayName} ${server.minecraftVersion}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(def.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(def.supportKind.name, MaterialTheme.colorScheme.primary, dot = false)
                    StatusPill("Java ${server.javaMajor}", lunar.teal, dot = false)
                }
                Text(tr("sw_single_download_note"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        item {
            GlassCard {
                Text(tr("sw_change_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(tr("sw_change_desc"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MinecraftSoftwareCatalog.groupedSoftware.forEach { (category, list) ->
                    Text(
                        text = tr(category.labelKey),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        list.forEach { sw ->
                            SmallFilterPill(sw.displayName, targetSoftware == sw.id) { targetSoftware = sw.id }
                        }
                    }
                }
                val selectedDef = MinecraftSoftwareCatalog.definitionFor(targetSoftware)
                if (selectedDef.notice != null) {
                    Text(selectedDef.notice, style = MaterialTheme.typography.labelSmall, color = lunar.warning)
                }
                if (MinecraftSoftwareCatalog.requiresCustomUrl(targetSoftware)) {
                    FrostedTextField(
                        value = customJarUrl,
                        onValueChange = { customJarUrl = it },
                        placeholder = "https://example.com/custom-server.jar",
                        leadingIcon = Icons.Rounded.Link
                    )
                    FrostedTextField(
                        value = targetVersion,
                        onValueChange = { targetVersion = it },
                        placeholder = tr("sw_custom_version_label"),
                        leadingIcon = Icons.Rounded.Code
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FrostedTextField(
                            value = versionQuery,
                            onValueChange = { versionQuery = it },
                            placeholder = tr("sw_search_version_hint"),
                            leadingIcon = Icons.Rounded.Search,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = { onFetchVersions(targetSoftware) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = tr("refresh"), modifier = Modifier.size(18.dp))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "RELEASE" to tr("sw_filter_release"),
                            "SNAPSHOT" to tr("sw_filter_snapshot"),
                            "OLD" to tr("sw_filter_old_beta"),
                            "ALL" to tr("sw_filter_all")
                        ).forEach { (k, label) -> SmallFilterPill(label, channelFilter == k) { channelFilter = k } }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = lunar.fieldSurface,
                    border = BorderStroke(1.dp, lunar.cardBorder),
                    modifier = Modifier.fillMaxWidth().clickable { backupFirst = !backupFirst }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Checkbox(checked = backupFirst, onCheckedChange = { backupFirst = it })
                        Text(tr("sw_backup_before_switch"), style = MaterialTheme.typography.bodySmall)
                    }
                }
                GradientPrimaryButton(
                    text = tr("sw_apply_button", "${selectedDef.displayName} $targetVersion"),
                    enabled = !state.isLoading && (!MinecraftSoftwareCatalog.requiresCustomUrl(targetSoftware) || customJarUrl.trim().startsWith("https://", true)),
                    onClick = { showConfirm = true },
                    testTag = "sw_apply_version_button"
                )
            }
        }

        if (!MinecraftSoftwareCatalog.requiresCustomUrl(targetSoftware)) {
            if (state.isFetchingVersions) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                items(filteredVersions.take(80), key = { "${it.minecraftVersion}_${it.buildLabel}_${it.channel}" }) { opt ->
                    val selected = targetVersion == opt.minecraftVersion
                    Surface(
                        onClick = { targetVersion = opt.minecraftVersion },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else lunar.glassCard,
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else lunar.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(opt.minecraftVersion, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("${opt.buildLabel} • Java ${opt.recommendedJavaMajor}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            shape = RoundedCornerShape(24.dp),
            icon = { TintedIconBadge(Icons.Rounded.WarningAmber, lunar.warning, 46.dp) },
            title = { Text(tr("sw_confirm_title"), fontWeight = FontWeight.Bold) },
            text = {
                Text(tr("sw_confirm_body", "${server.software} ${server.minecraftVersion}", "$targetSoftware $targetVersion"))
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        showConfirm = false
                        onSwitchSoftwareVersion(targetSoftware, targetVersion, customJarUrl.trim(), backupFirst)
                    }
                ) { Text(tr("confirm")) }
            },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text(tr("cancel")) } }
        )
    }
}

@Composable
fun AternosWorldsTab(
    onBackup: () -> Unit,
    onSendCommand: (String) -> Unit,
    onResetOrCreateWorld: (worldFolder: String, worldType: String, seed: String, backupFirst: Boolean) -> Unit
) {
    val lunar = LocalLunarColors.current
    var customWorldName by remember { mutableStateOf("world") }
    var worldType by remember { mutableStateOf(ServerPropertiesCodec.WORLD_TYPE_NORMAL) }
    var seed by remember { mutableStateOf("") }
    var backupFirst by remember { mutableStateOf(true) }
    var pendingResetFolder by remember { mutableStateOf<String?>(null) }

    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TintedIconBadge(Icons.Rounded.Public, lunar.online, 38.dp)
                    Text(tr("worlds_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(tr("worlds_desc"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FrostedPillButton(text = tr("worlds_flush"), onClick = { onSendCommand("save-all flush") })
                FrostedPillButton(text = tr("worlds_force_save_on"), onClick = { onSendCommand("save-on") })
                GradientPrimaryButton(text = tr("create_backup"), icon = Icons.Rounded.Backup, onClick = onBackup)
            }
        }

        // Standard dimensions reset buttons (Overworld, Nether, The End)
        item {
            GlassCard {
                Text(tr("worlds_dimensions_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                listOf(
                    "world" to tr("world_overworld"),
                    "world_nether" to tr("world_nether"),
                    "world_the_end" to tr("world_end")
                ).forEach { (folder, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(folder, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(
                            onClick = { pendingResetFolder = folder },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("worlds_reset_short"))
                        }
                    }
                }
            }
        }

        // Create / Generate New World (Normal / Flat / Large Biomes / Amplified / Void)
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TintedIconBadge(Icons.Rounded.Add, MaterialTheme.colorScheme.primary, 36.dp)
                    Text(tr("worlds_create_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = customWorldName,
                    onValueChange = { customWorldName = it },
                    label = { Text(tr("worlds_folder_name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("world_name_input")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = seed,
                        onValueChange = { seed = it },
                        label = { Text(tr("opt_seed_hint")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = { seed = Random.nextLong(-9999999999L, 9999999999L).toString() },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Casino, contentDescription = tr("world_random_seed"), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ServerPropertiesCodec.WORLD_TYPE_NORMAL to tr("world_type_normal"),
                        ServerPropertiesCodec.WORLD_TYPE_FLAT to tr("world_type_flat"),
                        ServerPropertiesCodec.WORLD_TYPE_LARGE_BIOMES to tr("world_type_large"),
                        ServerPropertiesCodec.WORLD_TYPE_AMPLIFIED to tr("world_type_amplified"),
                        ServerPropertiesCodec.WORLD_TYPE_VOID to tr("world_type_void")
                    ).forEach { (k, label) -> SmallFilterPill(label, worldType == k) { worldType = k } }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = lunar.fieldSurface,
                    border = BorderStroke(1.dp, lunar.cardBorder),
                    modifier = Modifier.fillMaxWidth().clickable { backupFirst = !backupFirst }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Checkbox(checked = backupFirst, onCheckedChange = { backupFirst = it })
                        Text(tr("sw_backup_before_switch"), style = MaterialTheme.typography.bodySmall)
                    }
                }
                GradientPrimaryButton(
                    text = tr("worlds_generate_button"),
                    enabled = customWorldName.isNotBlank(),
                    onClick = { pendingResetFolder = customWorldName.trim() },
                    testTag = "worlds_generate_button"
                )
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    val target = pendingResetFolder
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingResetFolder = null },
            shape = RoundedCornerShape(24.dp),
            icon = { TintedIconBadge(Icons.Rounded.WarningAmber, MaterialTheme.colorScheme.error, 46.dp) },
            title = { Text(tr("worlds_confirm_title", target), fontWeight = FontWeight.Bold) },
            text = { Text(tr("worlds_confirm_body", target, worldType)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        pendingResetFolder = null
                        onResetOrCreateWorld(target, worldType, seed.trim(), backupFirst)
                    }
                ) { Text(tr("confirm")) }
            },
            dismissButton = { TextButton(onClick = { pendingResetFolder = null }) { Text(tr("cancel")) } }
        )
    }
}

@Composable
private fun SmallFilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val lunar = LocalLunarColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
        border = if (selected) null else BorderStroke(1.dp, lunar.cardBorder),
        modifier = Modifier.heightIn(min = 42.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
