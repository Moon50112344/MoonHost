package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.common.tr
import com.example.core.data.MinecraftServerProperties
import com.example.core.data.ServerPropertiesCodec
import com.example.ui.theme.LocalLunarColors
import kotlin.random.Random

/**
 * Aternos-style structured editor for server.properties with a Raw file toggle.
 */
@Composable
fun ServerOptionsEditor(
    rawProperties: String,
    onSave: (String) -> Unit,
    serverId: String = "",
    isSaving: Boolean = false
) {
    val lunar = LocalLunarColors.current
    var rawMode by remember(serverId) { mutableStateOf(false) }
    var rawText by remember(serverId) { mutableStateOf(rawProperties) }
    var props by remember(serverId) { mutableStateOf(ServerPropertiesCodec.parse(rawProperties)) }
    var isDirty by remember(serverId) { mutableStateOf(false) }
    var lastSavedSnapshot by remember(serverId) { mutableStateOf(rawProperties) }

    // Only sync incoming server.properties from Termux when user has no unsaved edits,
    // or when the incoming text matches what was just saved.
    androidx.compose.runtime.LaunchedEffect(rawProperties) {
        val normalizedIncoming = rawProperties.replace("\r\n", "\n").replace("\r", "\n")
        if (!isDirty || normalizedIncoming == lastSavedSnapshot) {
            rawText = normalizedIncoming
            props = ServerPropertiesCodec.parse(normalizedIncoming)
            isDirty = false
            lastSavedSnapshot = normalizedIncoming
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TintedIconBadge(if (rawMode) Icons.Rounded.Code else Icons.Rounded.Tune, MaterialTheme.colorScheme.primary, 34.dp)
                Column {
                    Text(
                        if (rawMode) tr("opt_raw_editor") else tr("opt_visual_editor"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (isDirty) {
                        Text(
                            tr("opt_unsaved_changes"),
                            style = MaterialTheme.typography.labelSmall,
                            color = lunar.warning
                        )
                    }
                }
            }
            Surface(
                onClick = {
                    if (rawMode) {
                        props = ServerPropertiesCodec.parse(rawText)
                    } else {
                        rawText = ServerPropertiesCodec.apply(rawText, props)
                    }
                    rawMode = !rawMode
                },
                shape = RoundedCornerShape(14.dp),
                color = lunar.fieldSurface,
                border = BorderStroke(1.dp, lunar.cardBorder),
                modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_raw_properties_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Text(
                        if (rawMode) tr("opt_switch_visual") else tr("opt_switch_raw"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (rawMode) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = lunar.fieldSurface,
                    border = BorderStroke(1.dp, lunar.cardBorder),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    OutlinedTextField(
                        value = rawText,
                        onValueChange = {
                            rawText = it
                            isDirty = true
                        },
                        modifier = Modifier.fillMaxSize().testTag("raw_properties_input"),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        ),
                        placeholder = { Text(tr("opt_raw_placeholder")) }
                    )
                }
                GradientPrimaryButton(
                    text = if (isSaving) tr("opt_saving") else tr("save"),
                    enabled = !isSaving,
                    onClick = {
                        val normalized = rawText.replace("\r\n", "\n").replace("\r", "\n")
                        lastSavedSnapshot = normalized
                        rawText = normalized
                        props = ServerPropertiesCodec.parse(normalized)
                        isDirty = false
                        onSave(normalized)
                    },
                    testTag = "save_properties_button"
                )
                Spacer(Modifier.height(10.dp))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    GlassCard {
                        Text(tr("opt_section_general"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = props.motd,
                            onValueChange = { props = props.copy(motd = it) },
                            label = { Text("MOTD") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = props.maxPlayers.toString(),
                                onValueChange = { v ->
                                    if (v.all(Char::isDigit)) props = props.copy(maxPlayers = (v.toIntOrNull() ?: 1).coerceIn(1, 500))
                                },
                                label = { Text(tr("opt_max_players")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = props.spawnProtection.toString(),
                                onValueChange = { v ->
                                    if (v.all(Char::isDigit)) props = props.copy(spawnProtection = (v.toIntOrNull() ?: 0).coerceIn(0, 256))
                                },
                                label = { Text(tr("opt_spawn_protection")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = props.viewDistance.toString(),
                                onValueChange = { v ->
                                    if (v.all(Char::isDigit)) props = props.copy(viewDistance = (v.toIntOrNull() ?: 8).coerceIn(2, 32))
                                },
                                label = { Text(tr("opt_view_distance")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = props.simulationDistance.toString(),
                                onValueChange = { v ->
                                    if (v.all(Char::isDigit)) props = props.copy(simulationDistance = (v.toIntOrNull() ?: 6).coerceIn(2, 32))
                                },
                                label = { Text(tr("opt_sim_distance")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(tr("opt_gamemode"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ServerPropertiesCodec.GAMEMODES.forEach { gm ->
                                OptionPill(gm.replaceFirstChar { it.uppercase() }, props.gamemode == gm) {
                                    props = props.copy(gamemode = gm)
                                }
                            }
                        }
                        Text(tr("opt_difficulty"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ServerPropertiesCodec.DIFFICULTIES.forEach { df ->
                                OptionPill(df.replaceFirstChar { it.uppercase() }, props.difficulty == df) {
                                    props = props.copy(difficulty = df)
                                }
                            }
                        }
                    }
                }

                item {
                    GlassCard {
                        Text(tr("opt_section_access"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        OptionToggleRow(tr("opt_cracked_title"), tr("opt_cracked_desc"), props.crackedAllowed) {
                            props = props.copy(crackedAllowed = it)
                        }
                        OptionToggleRow(tr("opt_whitelist"), tr("opt_whitelist_desc"), props.whiteList) {
                            props = props.copy(whiteList = it)
                        }
                        OptionToggleRow(tr("opt_pvp"), tr("opt_pvp_desc"), props.pvp) {
                            props = props.copy(pvp = it)
                        }
                        OptionToggleRow(tr("opt_hardcore"), tr("opt_hardcore_desc"), props.hardcore) {
                            props = props.copy(hardcore = it)
                        }
                        OptionToggleRow(tr("opt_force_gamemode"), tr("opt_force_gamemode_desc"), props.forceGamemode) {
                            props = props.copy(forceGamemode = it)
                        }
                        OptionToggleRow(tr("opt_command_blocks"), tr("opt_command_blocks_desc"), props.enableCommandBlock) {
                            props = props.copy(enableCommandBlock = it)
                        }
                        OptionToggleRow(tr("opt_allow_flight"), tr("opt_allow_flight_desc"), props.allowFlight) {
                            props = props.copy(allowFlight = it)
                        }
                        OptionToggleRow(tr("opt_spawn_monsters"), "", props.spawnMonsters) {
                            props = props.copy(spawnMonsters = it)
                        }
                        OptionToggleRow(tr("opt_spawn_animals"), "", props.spawnAnimals) {
                            props = props.copy(spawnAnimals = it)
                        }
                        OptionToggleRow(tr("opt_spawn_npcs"), "", props.spawnNpcs) {
                            props = props.copy(spawnNpcs = it)
                        }
                        OptionToggleRow(tr("opt_allow_nether"), "", props.allowNether) {
                            props = props.copy(allowNether = it)
                        }
                    }
                }

                item {
                    GlassCard {
                        Text(tr("opt_section_world"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = props.levelSeed,
                                onValueChange = { props = props.copy(levelSeed = it) },
                                label = { Text(tr("opt_seed_hint")) },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = { props = props.copy(levelSeed = Random.nextLong(-9999999999L, 9999999999L).toString()) },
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
                            ).forEach { (key, label) ->
                                OptionPill(label, props.levelType == key) {
                                    props = props.copy(levelType = key)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = props.resourcePack,
                            onValueChange = { props = props.copy(resourcePack = it) },
                            label = { Text(tr("opt_resource_pack")) },
                            placeholder = { Text("https://...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                item {
                    GradientPrimaryButton(
                        text = if (isSaving) tr("opt_saving") else tr("save"),
                        enabled = !isSaving,
                        onClick = {
                            val serialized = ServerPropertiesCodec.apply(rawText, props)
                            rawText = serialized
                            lastSavedSnapshot = serialized
                            isDirty = false
                            onSave(serialized)
                        },
                        testTag = "save_properties_button"
                    )
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }
}

@Composable
private fun OptionToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun OptionPill(label: String, selected: Boolean, onClick: () -> Unit) {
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
