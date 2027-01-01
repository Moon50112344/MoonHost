package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.common.ConsoleFilter
import com.example.core.common.ConsoleLevel
import com.example.core.common.ConsoleLogEntry
import com.example.core.common.tr
import com.example.ui.components.FrostedTextField
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalLunarColors
import com.example.ui.theme.TerminalViewportBg
import com.example.ui.viewmodel.MoonHostUiState

@Composable
fun ProConsoleTab(
    state: MoonHostUiState,
    onSendCommand: (String) -> Unit,
    onReconnectStream: () -> Unit,
    onClearConsole: () -> Unit,
    onClearHistory: () -> Unit,
    onExportLog: () -> Unit
) {
    val lunar = LocalLunarColors.current
    var cmd by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(ConsoleFilter.ALL) }
    var autoScroll by remember { mutableStateOf(true) }
    var showHistoryRow by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()

    val filteredEntries by remember(state.consoleEntries, activeFilter, search) {
        derivedStateOf {
            val q = search.trim()
            state.consoleEntries.filter { entry ->
                entry.matchesFilter(activeFilter) &&
                    (q.isEmpty() ||
                        entry.message.contains(q, ignoreCase = true) ||
                        entry.source.contains(q, ignoreCase = true) ||
                        entry.level.tag.contains(q, ignoreCase = true))
            }
        }
    }

    LaunchedEffect(filteredEntries.size, autoScroll) {
        if (autoScroll && filteredEntries.isNotEmpty()) {
            listState.animateScrollToItem(filteredEntries.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top status + actions bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(
                label = if (state.isConsoleStreaming) tr("console_stream_live") else tr("console_stream_idle"),
                color = if (state.isConsoleStreaming) lunar.online else lunar.warning,
                dot = true
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { autoScroll = !autoScroll },
                    modifier = Modifier.testTag("console_autoscroll_button")
                ) {
                    Icon(
                        Icons.Rounded.VerticalAlignBottom,
                        contentDescription = tr("console_autoscroll"),
                        tint = if (autoScroll) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onReconnectStream,
                    modifier = Modifier.testTag("console_reconnect_button")
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = tr("reconnect"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onExportLog,
                    modifier = Modifier.testTag("console_download_button")
                ) {
                    Icon(
                        Icons.Rounded.Download,
                        contentDescription = tr("console_export_log"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onClearConsole,
                    modifier = Modifier.testTag("console_clear_button")
                ) {
                    Icon(
                        Icons.Rounded.DeleteSweep,
                        contentDescription = tr("console_clear"),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Level filter chips: ALL, [INFO], [WARN], [ERROR], [MoonHost], [CMD]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ConsoleFilter.entries.forEach { filter ->
                val selected = activeFilter == filter
                val chipAccent = when (filter) {
                    ConsoleFilter.ALL -> MaterialTheme.colorScheme.primary
                    ConsoleFilter.INFO -> Color(0xFF0EA5E9)
                    ConsoleFilter.WARN -> Color(0xFFF59E0B)
                    ConsoleFilter.ERROR -> Color(0xFFEF4444)
                    ConsoleFilter.MOONHOST -> Color(0xFF6366F1)
                    ConsoleFilter.CMD -> Color(0xFFA855F7)
                }
                Surface(
                    onClick = { activeFilter = filter },
                    shape = RoundedCornerShape(50),
                    color = if (selected) chipAccent else lunar.fieldSurface,
                    border = if (selected) null else BorderStroke(1.dp, lunar.cardBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 38.dp)
                        .testTag("console_filter_${filter.name.lowercase()}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Search input
        FrostedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = tr("console_search_hint"),
            leadingIcon = Icons.Rounded.Search,
            testTag = "console_search_input"
        )

        // Color-coded high-contrast monospace terminal viewport
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = TerminalViewportBg,
            border = BorderStroke(1.dp, Color(0xFF1F3868)),
            shadowElevation = 6.dp
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (filteredEntries.isEmpty()) {
                    item {
                        Text(
                            text = if (state.consoleEntries.isEmpty()) {
                                tr("console_empty_hint")
                            } else {
                                tr("console_filter_empty")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFF93C5FD)
                        )
                    }
                } else {
                    items(filteredEntries, key = { it.id }) { entry ->
                        ColoredConsoleLine(entry)
                    }
                }
            }
        }

        // Command history quick chips + Clear History
        val history = state.localPrefs.consoleCommandHistory
        if (history.isNotEmpty() && showHistoryRow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Rounded.History,
                    contentDescription = tr("console_history"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    history.take(10).forEach { histCmd ->
                        Surface(
                            onClick = { cmd = histCmd },
                            shape = RoundedCornerShape(10.dp),
                            color = lunar.fieldSurface,
                            border = BorderStroke(1.dp, lunar.cardBorder),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = histCmd,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Surface(
                    onClick = onClearHistory,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.10f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("console_clear_history_button")
                ) {
                    Text(
                        text = tr("console_clear_history"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Command input bar
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            FrostedTextField(
                value = cmd,
                onValueChange = { cmd = it },
                placeholder = tr("console_cmd_hint"),
                leadingIcon = Icons.Rounded.Code,
                modifier = Modifier.weight(1f),
                testTag = "console_command_input"
            )
            Surface(
                onClick = {
                    val toSend = cmd.trim()
                    if (toSend.isNotEmpty()) {
                        onSendCommand(toSend)
                        cmd = ""
                    }
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(52.dp)
                    .testTag("console_send_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send command",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
fun ColoredConsoleLine(entry: ConsoleLogEntry) {
    val levelColor = when (entry.level) {
        ConsoleLevel.INFO -> Color(0xFF38BDF8)
        ConsoleLevel.WARN -> Color(0xFFFBBF24)
        ConsoleLevel.ERROR -> Color(0xFFF87171)
        ConsoleLevel.SUCCESS -> Color(0xFF4ADE80)
        ConsoleLevel.CMD -> Color(0xFFC084FC)
        ConsoleLevel.DEBUG -> Color(0xFF94A3B8)
    }
    val sourceColor = when {
        entry.source.equals("MoonHost", ignoreCase = true) -> Color(0xFF818CF8)
        entry.source.equals("Tunnel", ignoreCase = true) -> Color(0xFF2DD4BF)
        entry.source.equals("Command", ignoreCase = true) -> Color(0xFFD8B4FE)
        else -> Color(0xFFCBD5E1)
    }
    val msgColor = when (entry.level) {
        ConsoleLevel.ERROR -> Color(0xFFFECACA)
        ConsoleLevel.WARN -> Color(0xFFFEF3C7)
        ConsoleLevel.SUCCESS -> Color(0xFFDCFCE7)
        ConsoleLevel.CMD -> Color(0xFFE9D5FF)
        else -> Color(0xFFE6EEFF)
    }

    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color(0xFF64748B))) {
                append("[${entry.timestamp}] ")
            }
            withStyle(SpanStyle(color = levelColor, fontWeight = FontWeight.Bold)) {
                append("[${entry.level.tag}]")
            }
            append(" ")
            withStyle(SpanStyle(color = sourceColor, fontWeight = FontWeight.SemiBold)) {
                append("[${entry.source}]: ")
            }
            withStyle(SpanStyle(color = msgColor)) {
                append(entry.message)
            }
        },
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        lineHeight = 17.sp
    )
}
