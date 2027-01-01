package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.common.tr
import com.example.core.data.ServerMetadata
import com.example.core.network.ModrinthSearchItem
import com.example.core.network.ResolvedAddonFile
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FrostedTextField
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalLunarColors
import com.example.ui.viewmodel.MoonHostUiState

/**
 * Plugins & Mods Browser backed by real Modrinth v2 trending/search API.
 * - Automatically displays popular/trending compatible projects on open.
 * - Typing searches Modrinth live.
 * - Pasting an https:// link automatically falls back to direct URL resolution (GitHub, GitLab, Modrinth, .jar/.zip).
 * - One-tap Install downloads directly into Termux plugins/ or mods/ via non-root curl.
 */
@Composable
fun ServerAddonsBrowserTab(
    isPluginTab: Boolean,
    isCompatibleServer: Boolean,
    server: ServerMetadata,
    state: MoonHostUiState,
    onSearchAddons: (query: String, software: String, mcVersion: String, isPluginTab: Boolean) -> Unit,
    onResolveUrl: (url: String, software: String, mcVersion: String) -> Unit,
    onInstallModrinth: (ModrinthSearchItem, Boolean) -> Unit,
    onInstallResolvedFile: (ResolvedAddonFile, Boolean) -> Unit,
    onDismissError: () -> Unit
) {
    val lunar = LocalLunarColors.current
    var searchInput by remember(server.id, isPluginTab) { mutableStateOf("") }
    val trimmed = searchInput.trim()
    val isUrlMode = trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)

    // Automatically load trending/popular compatible plugins or mods when the tab opens
    LaunchedEffect(server.id, server.software, server.minecraftVersion, isPluginTab) {
        onSearchAddons("", server.software, server.minecraftVersion, isPluginTab)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        TintedIconBadge(Icons.Rounded.Extension, lunar.violet, 38.dp)
                        Column {
                            Text(
                                text = if (isPluginTab) tr("addons_plugins_title") else tr("addons_mods_title"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${server.software} • ${server.minecraftVersion}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        label = if (isUrlMode) "URL" else "Modrinth",
                        color = if (isUrlMode) lunar.teal else lunar.online,
                        dot = false
                    )
                }

                if (!isCompatibleServer) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = lunar.warning.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, lunar.warning.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            tr("addons_incompatible_hint", server.software),
                            style = MaterialTheme.typography.labelSmall,
                            color = lunar.warning,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                FrostedTextField(
                    value = searchInput,
                    onValueChange = { searchInput = it },
                    placeholder = if (isPluginTab) tr("addons_search_plugins_hint") else tr("addons_search_mods_hint"),
                    leadingIcon = if (isUrlMode) Icons.Rounded.Link else Icons.Rounded.Search,
                    testTag = if (isPluginTab) "plugins_search_input" else "mods_search_input"
                )

                val busy = if (isUrlMode) state.isResolvingAddon else state.isSearchingAddons
                GradientPrimaryButton(
                    text = if (isUrlMode) tr("addons_resolve_url_btn") else tr("addons_search_btn"),
                    enabled = !busy,
                    icon = if (busy) null else if (isUrlMode) Icons.Rounded.Link else Icons.Rounded.Search,
                    leadingContent = if (busy) {
                        { CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp) }
                    } else null,
                    onClick = {
                        if (isUrlMode) {
                            onResolveUrl(trimmed, server.software, server.minecraftVersion)
                        } else {
                            onSearchAddons(trimmed, server.software, server.minecraftVersion, isPluginTab)
                        }
                    },
                    testTag = if (isPluginTab) "plugins_search_button" else "mods_search_button"
                )

                Text(
                    tr("addons_url_fallback_tip"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (state.addonError != null) {
            item {
                ErrorBanner(error = state.addonError, onDismiss = onDismissError)
            }
        }

        // URL Resolver Results (when user pastes a direct link)
        if (isUrlMode || state.resolvedAddons.isNotEmpty() && isUrlMode) {
            items(state.resolvedAddons, key = { it.downloadUrl }) { file ->
                val installing = state.installingAddonKey == file.downloadUrl
                GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TintedIconBadge(Icons.Rounded.Link, lunar.teal, 42.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(file.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${file.source.label} • ${file.fileName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (file.compatibilityWarning != null) {
                                Text(file.compatibilityWarning, style = MaterialTheme.typography.labelSmall, color = lunar.warning)
                            }
                        }
                        Button(
                            onClick = { onInstallResolvedFile(file, isPluginTab) },
                            enabled = state.installingAddonKey == null,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            if (installing) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                            else {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("addons_install_btn"))
                            }
                        }
                    }
                }
            }
        }

        // Trending / Search Catalog Results (auto-populated from Modrinth v2!)
        if (!isUrlMode) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (trimmed.isBlank()) tr("addons_trending_label") else tr("addons_results_label", state.addonSearchResults.size),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (state.isSearchingAddons && state.addonSearchResults.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else if (state.addonSearchResults.isEmpty()) {
                item {
                    GlassCard {
                        Text(
                            tr("addons_empty_search"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(state.addonSearchResults, key = { it.slug }) { item ->
                    val installing = state.installingAddonKey == item.slug
                    GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (!item.iconUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = item.iconUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(lunar.fieldSurface)
                                )
                            } else {
                                TintedIconBadge(Icons.Rounded.Extension, MaterialTheme.colorScheme.primary, 48.dp)
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatDownloads(item.downloads)} • ${item.author}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    item.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { onInstallModrinth(item, isPluginTab) },
                                enabled = state.installingAddonKey == null,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("install_addon_${item.slug}")
                            ) {
                                if (installing) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr("addons_install_btn"), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

private fun formatDownloads(count: Long): String = when {
    count >= 1_000_000L -> String.format("%.1fM", count / 1_000_000.0)
    count >= 1_000L -> String.format("%.1fK", count / 1_000.0)
    else -> count.toString()
}
