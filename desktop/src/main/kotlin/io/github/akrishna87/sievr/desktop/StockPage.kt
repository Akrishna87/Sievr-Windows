package io.github.akrishna87.sievr.desktop

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.akrishna87.sievr.core.metrics.Category
import io.github.akrishna87.sievr.core.metrics.Metrics
import io.github.akrishna87.sievr.core.model.Market
import io.github.akrishna87.sievr.core.model.Stock

private enum class Range(val label: String, val days: Int) {
    M1("1M", 31), M3("3M", 92), M6("6M", 183), Y1("1Y", 366), Y3("3Y", 1096), Y5("5Y", 1827)
}

@Composable
fun StockPage(market: Market, symbol: String) {
    val stock = market[symbol]
    val app = LocalApp.current
    val user by app.user.data.collectAsState()
    if (stock == null) {
        BackHeader(symbol, "Not found in the latest data")
        return
    }
    val watched = stock.symbol in user.watchlist
    val nav = LocalNav.current

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        item {
            BackHeader(stock.name, "${stock.symbol}  ·  ${stock.exchanges.joinToString("/")}  ·  ${stock.sector}  ·  ${stock.industry}") {
                if (watched) OutlinedButton(onClick = { app.user.update { u -> u.copy(watchlist = u.watchlist - stock.symbol) } }) { Icon(Icons.Filled.Star, null); Spacer(Modifier.width(6.dp)); Text("Watching") }
                else Button(onClick = { app.user.update { u -> u.copy(watchlist = u.watchlist + stock.symbol) } }) { Icon(Icons.Filled.StarBorder, null); Spacer(Modifier.width(6.dp)); Text("Watch") }
            }
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(start = 4.dp)) {
                Text(Fmt.price(stock["price"]), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(12.dp))
                ChangeText(stock["chg1d"], style = MaterialTheme.typography.titleLarge)
            }
        }
        item { PriceChart(market, stock) }
        item {
            SectionTitle("Sievr scores")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("qualityScore", "valueScore", "growthScore", "momentumScore", "safetyScore", "sievrScore").forEach { id ->
                    Tile(Metrics[id]?.label ?: id, Fmt.metric(id, stock[id]), Modifier.width(150.dp))
                }
            }
        }
        Category.entries.filter { it != Category.PATTERNS && it != Category.SCORES }.forEach { cat ->
            val ms = Metrics.inCategory(cat).filter { stock[it.id] != null && !it.isFlag }
            if (ms.isNotEmpty()) item(key = cat.name) {
                SectionTitle(cat.label)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ms.forEach { m -> Tile(m.label, Fmt.metric(m.id, stock[m.id]), Modifier.width(170.dp)) }
                }
            }
        }
        if (stock.patterns.isNotEmpty()) item {
            SectionTitle("Candlestick patterns")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                stock.patterns.forEach { AssistChip(onClick = {}, label = { Text(Metrics[it]?.label ?: it) }) }
            }
        }
        if (stock.data.fin.isNotEmpty()) item { Financials(stock) }
        val peers = market.peers(stock, 8)
        if (peers.isNotEmpty()) item {
            SectionTitle("Peers in ${stock.industry}")
            Column {
                peers.forEach { p ->
                    Row(Modifier.fillMaxWidth().clickable { nav.stock(p.symbol) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.symbol, Modifier.width(140.dp), fontWeight = FontWeight.SemiBold)
                        Text(p.name, Modifier.weight(1f), maxLines = 1)
                        Text(Fmt.metric("mcap", p["mcap"]), Modifier.width(140.dp))
                        Text("P/E " + Fmt.metric("pe", p["pe"]), Modifier.width(100.dp))
                        ChangeText(p["chg1d"])
                    }
                    HorizontalDivider(thickness = 0.5.dp)
                }
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun PriceChart(market: Market, stock: Stock) {
    var range by remember { mutableStateOf(Range.Y1) }
    val snap = market.snapshot
    val last = snap.dailyDates.lastOrNull() ?: return
    val cutoff = last - range.days
    // Daily closes cover recent history; fall back to weekly closes for longer ranges.
    val dailyStart = snap.dailyDates.firstOrNull() ?: last
    val useDaily = dailyStart <= cutoff + 7 || snap.weeklyDates.isEmpty()
    val dates = if (useDaily) snap.dailyDates else snap.weeklyDates
    val closes = if (useDaily) stock.data.c else stock.data.w
    val first = dates.indexOfFirst { it >= cutoff }.coerceAtLeast(0)
    val days = dates.drop(first)
    val values = closes.drop(first).take(days.size)
    val up = (values.lastOrNull { it != null } ?: 0.0) >= (values.firstOrNull { it != null } ?: 0.0)
    SectionTitle("Price")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Range.entries.forEach { r -> FilterChip(selected = r == range, onClick = { range = r }, label = { Text(r.label) }) }
    }
    Spacer(Modifier.height(8.dp))
    LineChart(days, listOf(Series("Price", if (up) gain else loss, values)), format = { Fmt.price(it) })
}

@Composable
private fun Financials(stock: Stock) {
    val fin = stock.data.fin.takeLast(5)
    SectionTitle("Financials (₹ crore)")
    data class Row(val label: String, val get: (io.github.akrishna87.sievr.core.model.AnnualFinancials) -> Double?)
    val rows = listOf(
        Row("Revenue") { it.revenue }, Row("EBITDA") { it.ebitda }, Row("Net income") { it.netIncome }, Row("EPS (₹)") { it.eps },
        Row("Total assets") { it.totalAssets }, Row("Equity") { it.equity }, Row("Debt") { it.debt }, Row("Cash") { it.cash },
        Row("Operating cash flow") { it.operatingCashFlow }, Row("Capex") { it.capex },
    ).filter { r -> fin.any { r.get(it) != null } }
    Column {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(vertical = 6.dp)) {
            Text("", Modifier.width(200.dp).padding(start = 12.dp))
            fin.forEach { Text("FY${it.year}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.End) }
        }
        rows.forEach { r ->
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text(r.label, Modifier.width(200.dp).padding(start = 12.dp))
                fin.forEach { f -> Text(r.get(f)?.let { Fmt.indian(it, if (r.label.startsWith("EPS")) 2 else 0) } ?: "—", Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End) }
            }
            HorizontalDivider(thickness = 0.5.dp)
        }
    }
    stock.data.holding?.let { h ->
        SectionTitle("Shareholding" + (h.asOf?.let { " (quarter ending $it)" } ?: ""))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Promoter" to h.promoter, "Pledged" to h.pledged, "FII" to h.fii, "DII" to h.dii, "Mutual funds" to h.mf, "Retail" to h.retail, "Public" to h.public)
                .filter { it.second != null }.forEach { (l, v) -> Tile(l, Fmt.percent(v), Modifier.width(150.dp)) }
        }
    }
}
