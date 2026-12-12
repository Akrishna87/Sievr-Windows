package io.github.akrishna87.sievr.desktop

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.akrishna87.sievr.core.metrics.Metrics
import io.github.akrishna87.sievr.core.model.Market
import io.github.akrishna87.sievr.core.model.Stock
import io.github.akrishna87.sievr.core.screen.ScreenEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

val AppState.scope: CoroutineScope get() = appScope
private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
fun CoroutineScope.launchRefresh(app: AppState, force: Boolean) { launch { app.market.refresh(force) } }

@Composable
fun BackHeader(title: String, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val nav = LocalNav.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (nav.stack.size > 1) IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        actions()
    }
}

/** The bar above every page: market search and data status. */
@Composable
fun TopBar(state: MarketState) {
    val app = LocalApp.current
    val nav = LocalNav.current
    var query by remember { mutableStateOf("") }
    val market = (state as? MarketState.Ready)?.market
    val matches = remember(query, market) { if (market == null) emptyList() else searchStocks(market, query) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(420.dp)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Search stocks and ETFs") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                modifier = Modifier.fillMaxWidth().onPreviewKeyEvent {
                    if (it.key == Key.Enter && it.type == KeyEventType.KeyUp && matches.isNotEmpty()) {
                        nav.stock(matches.first().symbol); query = ""; true
                    } else false
                },
            )
            DropdownMenu(expanded = matches.isNotEmpty(), onDismissRequest = { query = "" }, properties = androidx.compose.ui.window.PopupProperties(focusable = false)) {
                matches.forEach { s ->
                    DropdownMenuItem(
                        text = { Text("${s.symbol}  ·  ${s.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        onClick = { nav.stock(s.symbol); query = "" },
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (market != null) {
            val st = state as MarketState.Ready
            Text(
                when {
                    st.error != null -> st.error
                    st.refreshing -> "Updating…"
                    else -> "Data as of ${market.snapshot.asOf}  ·  ${market.stocks.size} stocks"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (st.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = { app.scope.launchRefresh(app, false) }, enabled = !st.refreshing) { Icon(Icons.Filled.Refresh, "Check for new data") }
        }
    }
}

fun searchStocks(market: Market, query: String, limit: Int = 8): List<Stock> {
    val q = query.trim()
    if (q.length < 2) return emptyList()
    val sym = market.stocks.filter { it.symbol.startsWith(q, ignoreCase = true) }
    val name = market.stocks.filter { it.name.contains(q, ignoreCase = true) && it !in sym }
    return (sym + name).sortedByDescending { it["mcap"] ?: 0.0 }.take(limit).let { top -> (sym.take(limit) + top).distinct().take(limit) }
}

@Composable
fun ChangeText(value: Double?, text: String = Fmt.percent(value, signed = true, decimals = 2), style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium) {
    val color = when {
        value == null -> MaterialTheme.colorScheme.onSurfaceVariant
        value > 0 -> gain
        value < 0 -> loss
        else -> MaterialTheme.colorScheme.onSurface
    }
    Text(text, color = color, style = style, maxLines = 1)
}

/** Tint a metric value green/red when it is a signed move. */
private fun signed(id: String) = id.startsWith("ret") || id.startsWith("chg") || id.endsWith("Change") || id == "relStrength" || id.endsWith("Upside")

private val nameWidth = 230.dp
private val colWidth = 112.dp

/** Sortable table of stocks: one row per stock, one column per metric id. */
@Composable
fun StockTable(
    stocks: List<Stock>,
    columns: List<String>,
    sortBy: String?,
    descending: Boolean,
    onSort: (String) -> Unit,
    onOpen: (Stock) -> Unit,
    trailing: (@Composable (Stock) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val hScroll = rememberScrollState()
    Box(modifier.fillMaxSize().horizontalScroll(hScroll)) {
        Column {
            Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Company", Modifier.width(nameWidth).padding(start = 16.dp), fontWeight = FontWeight.SemiBold)
                columns.forEach { id ->
                    val label = Metrics[id]?.label ?: id
                    Row(Modifier.width(colWidth).clickable { onSort(id) }.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        if (sortBy == id) Icon(if (descending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward, null, Modifier.size(14.dp))
                        Text(label, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (trailing != null) Spacer(Modifier.width(56.dp))
            }
            LazyColumn(Modifier.fillMaxHeight()) {
                items(stocks, key = { it.symbol }) { s ->
                    Row(Modifier.clickable { onOpen(s) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(nameWidth).padding(start = 16.dp, end = 8.dp)) {
                            Text(s.symbol, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(s.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        columns.forEach { id ->
                            val v = s[id]
                            Box(Modifier.width(colWidth).padding(horizontal = 6.dp), contentAlignment = Alignment.CenterEnd) {
                                if (signed(id)) ChangeText(v, Fmt.metric(id, v)) else Text(Fmt.metric(id, v), maxLines = 1)
                            }
                        }
                        trailing?.let { Box(Modifier.width(56.dp)) { it(s) } }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

/** Holds the sort order for a table. */
class SortState(initial: String?, initialDesc: Boolean) {
    var by by mutableStateOf(initial)
    var desc by mutableStateOf(initialDesc)
    fun toggle(id: String) {
        if (by == id) desc = !desc else { by = id; desc = Metrics[id]?.higherIsBetter != false }
    }
    fun apply(stocks: List<Stock>): List<Stock> = by?.let { ScreenEngine.sort(stocks, it, desc) } ?: stocks
}

@Composable
fun Tile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}

@Composable
fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
