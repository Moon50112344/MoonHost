package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.common.tr
import com.example.core.network.MinecraftSoftwareCatalog
import com.example.ui.components.AuthTopBar
import com.example.ui.components.FrostedTextField
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalLunarColors
import com.example.ui.viewmodel.MoonHostUiState

@Composable
fun CreateServerWizard(
    state: MoonHostUiState,
    onFetchVersions: (String) -> Unit,
    onCreateServer: (name: String, software: String, version: String, ramMb: Int, port: Int, eulaAccepted: Boolean) -> Unit,
    onDone: () -> Unit
) {
    val lunar = LocalLunarColors.current
    var step by remember { mutableIntStateOf(0) }
    var serverName by remember { mutableStateOf("Lunar Survival") }
    var portText by remember { mutableStateOf("25565") }
    var ramMbFloat by remember {
        mutableFloatStateOf((state.hardwareMetrics?.recommendedRamMb?.toFloat() ?: 2048f).coerceIn(512f, 6144f))
    }
    var selectedSoftware by remember { mutableStateOf("PAPER") }
    var selectedVersion by remember { mutableStateOf("1.21.4") }
    var eulaAccepted by remember { mutableStateOf(false) }

    LaunchedEffect(step, selectedSoftware) {
        if (step == 2) onFetchVersions(selectedSoftware)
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
                        1 -> tr("nav_create")
                        2 -> tr("nav_create")
                        else -> tr("create_server")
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
                                Text("Basic Configuration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            FrostedTextField(
                                value = serverName,
                                onValueChange = { if (it.length <= 40) serverName = it },
                                placeholder = "Server Name",
                                leadingIcon = Icons.Rounded.Dns,
                                testTag = "create_server_name_input"
                            )
                            FrostedTextField(
                                value = portText,
                                onValueChange = { if (it.all(Char::isDigit)) portText = it },
                                placeholder = "Minecraft Port (default 25565)",
                                leadingIcon = Icons.Rounded.Public,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TintedIconBadge(Icons.Rounded.Memory, lunar.violet, 32.dp)
                                    Text("Allocated RAM (-Xmx)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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
                            val hw = state.hardwareMetrics
                            Text(
                                text = if (hw != null) {
                                    "Detected: ${hw.availableRamMb} MB free RAM, ${hw.availableDiskMb / 1024} GB free disk. ${MinecraftSoftwareCatalog.arm64CompatibilityNote(hw.architecture)}"
                                } else {
                                    "Connect Termux SSH for live RAM/Disk/ARM64 probes. CPU & disk sliders are advisory on Android/Termux."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    items(MinecraftSoftwareCatalog.softwareList, key = { it.id }) { def ->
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
                    item {
                        GradientPrimaryButton(
                            text = tr("next"),
                            onClick = { step = 2 },
                            testTag = "create_step_next"
                        )
                    }
                }

                2 -> {
                    item {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Available $selectedSoftware Versions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                OutlinedButton(
                                    onClick = { onFetchVersions(selectedSoftware) },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(tr("refresh"))
                                }
                            }
                            if (state.isFetchingVersions) {
                                Row(modifier = Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.Center) {
                                    CircularProgressIndicator()
                                }
                            } else if (state.softwareVersions.isEmpty()) {
                                Text(
                                    "Live version list unavailable right now — enter a version manually below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FrostedTextField(
                                    value = selectedVersion,
                                    onValueChange = { selectedVersion = it },
                                    placeholder = "Minecraft Version (e.g. 1.21.4)"
                                )
                            }
                        }
                    }
                    items(state.softwareVersions, key = { "${it.minecraftVersion}_${it.buildLabel}" }) { opt ->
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
                                if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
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

                3 -> {
                    item {
                        val javaMajor = MinecraftSoftwareCatalog.recommendedJavaMajor(selectedVersion)
                        GlassCard {
                            Text("Review Server Configuration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            SummaryRow("Name", serverName)
                            SummaryRow("Software", "$selectedSoftware $selectedVersion")
                            SummaryRow("Required Java", "OpenJDK $javaMajor (ARM64)")
                            SummaryRow("Memory / Port", "${ramMbFloat.toInt()} MB (-Xmx) • :${portText.ifBlank { "25565" }}")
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
                                onCreateServer(
                                    serverName,
                                    selectedSoftware,
                                    selectedVersion,
                                    ramMbFloat.toInt(),
                                    portText.toIntOrNull() ?: 25565,
                                    eulaAccepted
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
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}
