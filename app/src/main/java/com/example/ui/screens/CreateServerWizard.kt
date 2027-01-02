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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.common.tr
import com.example.core.data.MinecraftServerProperties
import com.example.core.data.ServerNetworkMode
import com.example.core.data.ServerPropertiesCodec
import com.example.core.network.MinecraftSoftwareCatalog
import com.example.ui.components.AuthTopBar
import com.example.ui.components.FrostedTextField
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.NetworkModeEditor
import com.example.ui.components.StatusPill
import com.example.ui.components.TintedIconBadge
import com.example.ui.components.labelKey
import com.example.ui.theme.LocalLunarColors
import com.example.ui.viewmodel.MoonHostUiState
import kotlin.random.Random

@Composable
fun CreateServerWizard(
    state: MoonHostUiState,
    onFetchVersions: (String) -> Unit,
    onDetectPublicIp: (((String) -> Unit) -> Unit) = {},
    onCreateServer: (
        name: String,
        software: String,
        version: String,
        ramMb: Int,
        port: Int,
        eulaAccepted: Boolean,
        networkMode: ServerNetworkMode,
        publicAddress: String,
        publicPort: Int,
        externalRelayNote: String,
        customJarUrl: String,
        initialProps: MinecraftServerProperties
    ) -> Unit,
    onDone: () -> Unit
) {
    val lunar = LocalLunarColors.current
    var step by remember { mutableIntStateOf(0) }
    var serverName by remember { mutableStateOf("Lunar Survival") }
    var portText by remember { mutableStateOf("25565") }
    var networkMode by remember { mutableStateOf(ServerNetworkMode.LAN_IP) }
    var publicAddress by remember { mutableStateOf(state.activeConnection?.host.orEmpty()) }
    var publicPortText by remember { mutableStateOf("25565") }
    var externalRelayNote by remember { mutableStateOf("") }
    var ramMbFloat by remember {
        mutableFloatStateOf((state.hardwareMetrics?.recommendedRamMb?.toFloat() ?: 2048f).coerceIn(512f, 6144f))
    }

    // Gameplay & world options (Aternos-style)
    var maxPlayersText by remember { mutableStateOf("20") }
    var gamemode by remember { mutableStateOf("survival") }
    var difficulty by remember { mutableStateOf("normal") }
    var crackedAllowed by remember { mutableStateOf(false) }
    var worldSeed by remember { mutableStateOf("") }
    var worldType by remember { mutableStateOf(ServerPropertiesCodec.WORLD_TYPE_NORMAL) }

    // Software & version
    var selectedSoftware by remember { mutableStateOf("PAPER") }
    var selectedVersion by remember { mutableStateOf("1.21.4") }
    var customJarUrl by remember { mutableStateOf("") }
    var versionChannelFilter by remember { mutableStateOf("RELEASE") } // RELEASE, SNAPSHOT, OLD, ALL
    var versionQuery by remember { mutableStateOf("") }
    var eulaAccepted by remember { mutableStateOf(false) }

    LaunchedEffect(step, selectedSoftware) {
        if (step == 2 && !MinecraftSoftwareCatalog.requiresCustomUrl(selectedSoftware)) {
            if (selectedSoftware == "SNAPSHOT" || selectedSoftware == "BEDROCK_PREVIEW") {
                versionChannelFilter = "SNAPSHOT"
            } else if (selectedSoftware == "ARCLIGHT" || selectedSoftware == "BEDROCK") {
                versionChannelFilter = "ALL"
            }
            onFetchVersions(selectedSoftware)
        }
    }

    val filteredVersions = remember(state.softwareVersions, versionChannelFilter, versionQuery) {
        state.softwareVersions.filter { opt ->
            val channelMatch = when (versionChannelFilter) {
                "RELEASE" -> opt.channel == "RELEASE"
                "SNAPSHOT" -> opt.channel == "SNAPSHOT"
                "OLD" -> opt.channel == "OLD_BETA" || opt.channel == "OLD_ALPHA" || opt.minecraftVersion.startsWith("1.1") || opt.minecraftVersion.startsWith("1.8") || opt.minecraftVersion.startsWith("1.7")
                else -> true
            }
            val queryMatch = versionQuery.isBlank() ||
                opt.minecraftVersion.contains(versionQuery.trim(), ignoreCase = true) ||
                opt.buildLabel.contains(versionQuery.trim(), ignoreCase = true)
            channelMatch && queryMatch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 700.dp)
    ) {
        AuthTopBar(
            onBack = if (step > 0) { { step-- } } else null,
            stepText = "${step + 1} / 4",
            progress = (step + 1) / 4f
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = when (step) {
                        0 -> tr("create_server")
                        1 -> tr("create_choose_software")
                        2 -> tr("create_choose_version")
                        else -> tr("create_review_title")
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            when (step) {
                0 -> {
                    item {
                        GlassCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TintedIconBadge(Icons.Rounded.Dns, MaterialTheme.colorScheme.primary, 38.dp)
                                Text(tr("create_basic_config"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            FrostedTextField(
                                value = serverName,
                                onValueChange = { if (it.length <= 40) serverName = it },
                                placeholder = tr("create_server_name_hint"),
                                leadingIcon = Icons.Rounded.Dns,
                                testTag = "create_server_name_input"
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FrostedTextField(
                                    value = portText,
                                    onValueChange = { if (it.all(Char::isDigit) && it.length <= 5) portText = it },
                                    placeholder = tr("create_port_hint"),
                                    leadingIcon = Icons.Rounded.Public,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                                FrostedTextField(
                                    value = maxPlayersText,
                                    onValueChange = { if (it.all(Char::isDigit) && it.length <= 3) maxPlayersText = it },
                                    placeholder = tr("opt_max_players"),
                                    leadingIcon = Icons.Rounded.Tune,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TintedIconBadge(Icons.Rounded.Memory, lunar.violet, 32.dp)
                                    Text(tr("create_ram_label"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                }
                                StatusPill("${ramMbFloat.toInt()} MB", MaterialTheme.colorScheme.primary, dot = false)
                            }
                            Slider(
                                value = ramMbFloat,
                                onValueChange = { ramMbFloat = it },
                                valueRange = 512f..8192f,
                                steps = 14,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        // World & Gameplay Settings Card
                        GlassCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TintedIconBadge(Icons.Rounded.Tune, lunar.violet, 38.dp)
                                Text(tr("create_world_gameplay"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr("opt_cracked_title"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                    Text(tr("opt_cracked_desc"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = crackedAllowed,
                                    onCheckedChange = { crackedAllowed = it },
                                    modifier = Modifier.testTag("create_cracked_switch")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FrostedTextField(
                                    value = worldSeed,
                                    onValueChange = { worldSeed = it },
                                    placeholder = tr("opt_seed_hint"),
                                    leadingIcon = Icons.Rounded.Public,
                                    modifier = Modifier.weight(1f),
                                    testTag = "create_seed_input"
                                )
                                Surface(
                                    onClick = { worldSeed = Random.nextLong(-9999999999L, 9999999999L).toString() },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier.size(52.dp).testTag("create_random_seed_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Casino,
                                            contentDescription = tr("world_random_seed"),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            Text(tr("opt_world_type"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    ServerPropertiesCodec.WORLD_TYPE_NORMAL to tr("world_type_normal"),
                                    ServerPropertiesCodec.WORLD_TYPE_FLAT to tr("world_type_flat"),
                                    ServerPropertiesCodec.WORLD_TYPE_LARGE_BIOMES to tr("world_type_large"),
                                    ServerPropertiesCodec.WORLD_TYPE_AMPLIFIED to tr("world_type_amplified"),
                                    ServerPropertiesCodec.WORLD_TYPE_VOID to tr("world_type_void")
                                ).forEach { (key, label) ->
                                    SelectChip(label = label, selected = worldType == key, onClick = { worldType = key })
                                }
                            }

                            Text(tr("opt_gamemode"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ServerPropertiesCodec.GAMEMODES.forEach { gm ->
                                    SelectChip(
                                        label = gm.replaceFirstChar { it.uppercase() },
                                        selected = gamemode == gm,
                                        onClick = { gamemode = gm }
                                    )
                                }
                            }

                            Text(tr("opt_difficulty"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ServerPropertiesCodec.DIFFICULTIES.forEach { df ->
                                    SelectChip(
                                        label = df.replaceFirstChar { it.uppercase() },
                                        selected = difficulty == df,
                                        onClick = { difficulty = df }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        GlassCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TintedIconBadge(Icons.Rounded.Public, lunar.teal, 38.dp)
                                Text(tr("net_section_title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            NetworkModeEditor(
                                mode = networkMode,
                                address = publicAddress,
                                portText = publicPortText,
                                note = externalRelayNote,
                                isDetectingIp = state.isDetectingPublicIp,
                                onModeChange = { networkMode = it },
                                onAddressChange = { publicAddress = it },
                                onPortChange = { publicPortText = it },
                                onNoteChange = { externalRelayNote = it },
                                onDetectPublicIp = {
                                    onDetectPublicIp { detected -> publicAddress = detected }
                                }
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        GradientPrimaryButton(
                            text = tr("next"),
                            onClick = { step = 1 },
                            testTag = "create_step_next"
                        )
                    }
                }

                1 -> {
                    val grouped = MinecraftSoftwareCatalog.groupedSoftware
                    grouped.forEach { (category, list) ->
                        item(key = "cat_${category.name}") {
                            Text(
                                text = tr(category.labelKey),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
                            )
                        }
                        items(list, key = { it.id }) { def ->
                            val selected = selectedSoftware == def.id
                            Surface(
                                onClick = { selectedSoftware = def.id },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else lunar.glassCard,
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else lunar.cardBorder
                                ),
                                shadowElevation = if (selected) 8.dp else 3.dp
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(def.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            if (def.isRecommended) StatusPill("Recommended", lunar.online, dot = false)
                                            if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Text(def.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (def.notice != null) {
                                        Text(def.notice, style = MaterialTheme.typography.labelSmall, color = lunar.warning)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        GradientPrimaryButton(
                            text = tr("next"),
                            onClick = { step = 2 },
                            testTag = "create_step_next"
                        )
                    }
                }

                2 -> {
                    if (MinecraftSoftwareCatalog.requiresCustomUrl(selectedSoftware)) {
                        item {
                            GlassCard {
                                Text(tr("sw_custom_jar_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    tr("sw_custom_jar_desc"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FrostedTextField(
                                    value = customJarUrl,
                                    onValueChange = { customJarUrl = it },
                                    placeholder = "https://example.com/server.jar",
                                    leadingIcon = Icons.Rounded.Link,
                                    testTag = "create_custom_jar_url_input"
                                )
                                FrostedTextField(
                                    value = selectedVersion,
                                    onValueChange = { selectedVersion = it },
                                    placeholder = tr("sw_custom_version_label"),
                                    leadingIcon = Icons.Rounded.Dns
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            GradientPrimaryButton(
                                text = tr("next"),
                                enabled = customJarUrl.trim().startsWith("https://", ignoreCase = true),
                                onClick = { step = 3 },
                                testTag = "create_step_next"
                            )
                        }
                    } else {
                        item {
                            GlassCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("$selectedSoftware ${tr("sw_versions_label")}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    OutlinedButton(
                                        onClick = { onFetchVersions(selectedSoftware) },
                                        shape = RoundedCornerShape(14.dp)
                                    ) { Text(tr("refresh")) }
                                }
                                Text(
                                    tr("sw_single_download_note"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                FrostedTextField(
                                    value = versionQuery,
                                    onValueChange = { versionQuery = it },
                                    placeholder = tr("sw_search_version_hint"),
                                    leadingIcon = Icons.Rounded.Search
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        "RELEASE" to tr("sw_filter_release"),
                                        "SNAPSHOT" to tr("sw_filter_snapshot"),
                                        "OLD" to tr("sw_filter_old_beta"),
                                        "ALL" to tr("sw_filter_all")
                                    ).forEach { (key, label) ->
                                        SelectChip(
                                            label = label,
                                            selected = versionChannelFilter == key,
                                            onClick = { versionChannelFilter = key }
                                        )
                                    }
                                }
                                if (state.isFetchingVersions) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.Center) {
                                        CircularProgressIndicator()
                                    }
                                } else if (filteredVersions.isEmpty()) {
                                    Text(
                                        tr("sw_manual_version_hint"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FrostedTextField(
                                        value = selectedVersion,
                                        onValueChange = { selectedVersion = it },
                                        placeholder = "1.21.4 / 1.8.8 / b1.7.3"
                                    )
                                }
                            }
                        }
                        items(filteredVersions, key = { "${it.minecraftVersion}_${it.buildLabel}_${it.channel}" }) { opt ->
                            val selected = selectedVersion == opt.minecraftVersion
                            Surface(
                                onClick = { selectedVersion = opt.minecraftVersion },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else lunar.glassCard,
                                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else lunar.cardBorder),
                                shadowElevation = if (selected) 6.dp else 2.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(opt.minecraftVersion, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${opt.buildLabel} • Java ${opt.recommendedJavaMajor}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (opt.channel != "RELEASE") {
                                            StatusPill(opt.channel, lunar.warning, dot = false)
                                        }
                                        if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                        item {
                            GradientPrimaryButton(
                                text = tr("next"),
                                onClick = { step = 3 },
                                testTag = "create_step_next"
                            )
                        }
                    }
                }

                3 -> {
                    item {
                        val javaMajor = MinecraftSoftwareCatalog.recommendedJavaMajor(selectedVersion)
                        val localPort = portText.toIntOrNull() ?: 25565
                        val extPort = publicPortText.toIntOrNull() ?: localPort
                        val maxPlayers = maxPlayersText.toIntOrNull()?.coerceIn(1, 500) ?: 20
                        GlassCard {
                            Text(tr("create_review_title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            SummaryRow("Name", serverName)
                            SummaryRow("Software", "$selectedSoftware $selectedVersion")
                            SummaryRow("Required Java", "OpenJDK $javaMajor (ARM64)")
                            SummaryRow("RAM / Port", "${ramMbFloat.toInt()} MB • :$localPort • $maxPlayers slots")
                            SummaryRow(tr("opt_cracked_title"), if (crackedAllowed) "ON (online-mode=false)" else "OFF (online-mode=true)")
                            SummaryRow(tr("opt_world_type"), worldType)
                            if (worldSeed.isNotBlank()) SummaryRow("Seed", worldSeed)
                            SummaryRow(tr("net_section_title"), tr(networkMode.labelKey()))
                            if (publicAddress.isNotBlank()) {
                                SummaryRow(tr("net_player_address"), "$publicAddress:$extPort")
                            }
                            Text(
                                tr("sw_single_download_note"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = lunar.fieldSurface,
                                border = BorderStroke(1.dp, lunar.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { eulaAccepted = !eulaAccepted }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Checkbox(
                                        checked = eulaAccepted,
                                        onCheckedChange = { eulaAccepted = it },
                                        colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                                        modifier = Modifier.testTag("create_eula_checkbox")
                                    )
                                    Text(
                                        "I accept the official Minecraft EULA (https://aka.ms/MinecraftEULA)",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        GradientPrimaryButton(
                            text = tr("create_server"),
                            enabled = eulaAccepted && !state.isLoading,
                            onClick = {
                                val initProps = MinecraftServerProperties(
                                    motd = "$serverName — Hosted via MoonHost",
                                    maxPlayers = maxPlayers,
                                    serverPort = localPort,
                                    gamemode = gamemode,
                                    difficulty = difficulty,
                                    crackedAllowed = crackedAllowed,
                                    levelSeed = worldSeed.trim(),
                                    levelType = worldType
                                )
                                onCreateServer(
                                    serverName,
                                    selectedSoftware,
                                    selectedVersion,
                                    ramMbFloat.toInt(),
                                    localPort,
                                    eulaAccepted,
                                    networkMode,
                                    publicAddress.trim(),
                                    extPort,
                                    externalRelayNote.trim(),
                                    customJarUrl.trim(),
                                    initProps
                                )
                                onDone()
                            },
                            testTag = "create_server_submit_button"
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun SelectChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val lunar = LocalLunarColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
        border = if (selected) null else BorderStroke(1.dp, lunar.cardBorder),
        modifier = Modifier.heightIn(min = 42.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}
