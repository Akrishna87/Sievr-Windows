package io.github.akrishna87.sievr.desktop

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.akrishna87.sievr.core.formula.Formula
import io.github.akrishna87.sievr.core.model.Market
import io.github.akrishna87.sievr.core.nl.PlainEnglish
import io.github.akrishna87.sievr.core.screen.*
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.UUID

@Composable
fun ScreensPage(market: Market) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val user by app.user.data.collectAsState()
    var category by remember { mutableStateOf(Presets.categories.first()) }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        item { Text("Screens", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(vertical = 8.dp)) }
        item { Builder(market) { nav.push(Route.Results(it, saved = false)) } }
        if (user.screens.isNotEmpty()) {
            item { SectionTitle("Your screens") }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    user.screens.forEach { s ->
                        ScreenCard(s, onOpen = { nav.push(Route.Results(s, saved = true)) },
                            onDelete = { app.user.update { u -> u.copy(screens = u.screens.filterNot { it.id == s.id }) } })
                    }
                }
            }
        }
        item { SectionTitle("Ready-made screens") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Presets.categories.forEach { c -> FilterChip(selected = c == category, onClick = { category = c }, label = { Text(c) }) }
            }
            Spacer(Modifier.height(12.dp))
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Presets.all.filter { it.category == category }.forEach { s ->
                    ScreenCard(s, onOpen = { nav.push(Route.Results(s, saved = false)) })
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ScreenCard(screen: Screen, onOpen: () -> Unit, onDelete: (() -> Unit)? = null) {
    Card(onClick = onOpen, modifier = Modifier.width(360.dp).height(150.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(screen.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (onDelete != null) IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) { Icon(Icons.Filled.Delete, "Delete") }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                screen.description.ifBlank { screen.filters.joinToString(" · ") { it.describe() } },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Build a screen from plain English or a formula. */
@Composable
private fun Builder(market: Market, onRun: (Screen) -> Unit) {
    var mode by remember { mutableStateOf(0) }
    var text by remember { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == 0, onClick = { mode = 0; text = "" }, label = { Text("Plain English") })
                FilterChip(selected = mode == 1, onClick = { mode = 1; text = "" }, label = { Text("Formula") })
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text(if (mode == 0) "profitable small caps with low debt, ROE above 20 and rising margins in pharma" else "PE < Industry_PE AND ROCE > 20 AND Price > SMA200") },
            )
            Spacer(Modifier.height(8.dp))
            if (text.isNotBlank()) {
                if (mode == 0) {
                    val r = remember(text) { PlainEnglish.parse(text, market.sectors) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        r.understood.forEach { AssistChip(onClick = {}, label = { Text(it.filter.describe()) }) }
                    }
                    if (r.ignored.isNotEmpty()) Text("Skipped: " + r.ignored.joinToString(" "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(enabled = r.filters.isNotEmpty(), onClick = {
                        onRun(Screen(UUID.randomUUID().toString(), text.trim().take(40), filters = r.filters,
                            sortBy = r.sortBy ?: "mcap", sortDescending = r.sortDescending))
                    }) { Text("Run screen") }
                } else {
                    val check = remember(text) { Formula.check(text) }
                    check.exceptionOrNull()?.let { Text(it.message ?: "Not a valid formula", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Button(enabled = check.isSuccess, onClick = {
                        onRun(Screen(UUID.randomUUID().toString(), "Formula", filters = listOf(FormulaFilter(text.trim()))))
                    }) { Text("Run screen") }
                }
            }
        }
    }
}

@Composable
fun ResultsPage(market: Market, screen: Screen, saved: Boolean) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val sort = remember(screen.id) { SortState(screen.sortBy, screen.sortDescending) }
    val matched = remember(screen, market) { ScreenEngine.run(screen.copy(limit = 0), market.stocks) }
    val rows = remember(matched, sort.by, sort.desc) { sort.apply(matched).let { if (screen.limit > 0) it.take(screen.limit) else it } }
    val columns = remember(screen) { screen.displayColumns() }
    var saveDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        BackHeader(screen.name, "${rows.size} of ${market.stocks.count { !it.isEtf }} stocks match") {
            OutlinedButton(onClick = { nav.push(Route.Backtest(screen)) }) { Icon(Icons.Filled.History, null); Spacer(Modifier.width(6.dp)); Text("Backtest") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { exportCsv(screen.name, rows, columns) }) { Icon(Icons.Filled.Download, null); Spacer(Modifier.width(6.dp)); Text("Export CSV") }
            Spacer(Modifier.width(8.dp))
            if (!saved) Button(onClick = { saveDialog = true }) { Icon(Icons.Filled.Save, null); Spacer(Modifier.width(6.dp)); Text("Save") }
        }
        if (screen.description.isNotBlank()) Text(screen.description, Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            screen.filters.forEach { AssistChip(onClick = {}, label = { Text(it.describe()) }) }
        }
        StockTable(rows, columns, sort.by, sort.desc, onSort = sort::toggle, onOpen = { nav.stock(it.symbol) })
    }

    if (saveDialog) {
        var name by remember { mutableStateOf(screen.name) }
        AlertDialog(
            onDismissRequest = { saveDialog = false },
            title = { Text("Save screen") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    app.user.update { it.copy(screens = it.screens + screen.copy(id = UUID.randomUUID().toString(), name = name.trim(), category = "")) }
                    saveDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { saveDialog = false }) { Text("Cancel") } },
        )
    }
}

private fun exportCsv(name: String, rows: List<io.github.akrishna87.sievr.core.model.Stock>, columns: List<String>) {
    val dialog = FileDialog(null as Frame?, "Export results", FileDialog.SAVE)
    dialog.file = name.replace(Regex("[^A-Za-z0-9 _-]"), "").ifBlank { "screen" } + ".csv"
    dialog.isVisible = true
    val file = dialog.file?.let { File(dialog.directory, it) } ?: return
    fun q(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    val sb = StringBuilder()
    sb.append((listOf("Symbol", "Company", "Sector") + columns.map { io.github.akrishna87.sievr.core.metrics.Metrics[it]?.label ?: it }).joinToString(",") { q(it) }).append("\r\n")
    rows.forEach { s ->
        sb.append((listOf(s.symbol, s.name, s.sector) + columns.map { id -> s[id]?.toString() ?: "" }).joinToString(",") { q(it) }).append("\r\n")
    }
    file.writeText(sb.toString(), Charsets.UTF_8)
}
