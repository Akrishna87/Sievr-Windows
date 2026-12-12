package io.github.akrishna87.sievr.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.akrishna87.sievr.core.model.Market

@Composable
fun PortfolioPage(market: Market) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val user by app.user.data.collectAsState()
    data class Row(val h: Holding, val price: Double?, val value: Double?, val cost: Double, val name: String, val sector: String, val chg: Double?)
    val rows = user.holdings.map { h ->
        val s = market[h.symbol]
        val p = s?.get("price")
        Row(h, p, p?.times(h.qty), h.qty * h.avgPrice, s?.name ?: h.symbol, s?.sector ?: "Other", s?.get("chg1d"))
    }
    val value = rows.sumOf { it.value ?: it.cost }
    val cost = rows.sumOf { it.cost }
    val day = rows.sumOf { r -> r.value?.let { v -> r.chg?.let { c -> v - v / (1 + c / 100) } } ?: 0.0 }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        item { BackHeader("Portfolio", "${rows.size} holdings") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile("Current value", Fmt.price(value), Modifier.width(200.dp))
                Tile("Invested", Fmt.price(cost), Modifier.width(200.dp))
                Tile("Gain", Fmt.price(value - cost) + "  (" + Fmt.percent(if (cost > 0) (value / cost - 1) * 100 else null, signed = true) + ")", Modifier.width(260.dp))
                Tile("Today", Fmt.price(day), Modifier.width(200.dp))
            }
            AddHolding(market)
        }
        if (rows.isNotEmpty()) {
            item {
                SectionTitle("Holdings")
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(vertical = 8.dp)) {
                    Text("Company", Modifier.weight(2f).padding(start = 12.dp), fontWeight = FontWeight.SemiBold)
                    listOf("Qty", "Avg cost", "Price", "Value", "Gain", "Gain %").forEach {
                        Text(it, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
                    }
                    Spacer(Modifier.width(48.dp))
                }
            }
            items(rows, key = { it.h.symbol }) { r ->
                val gain = r.value?.minus(r.cost)
                Row(Modifier.fillMaxWidth().clickable { nav.stock(r.h.symbol) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(2f).padding(start = 12.dp)) {
                        Text(r.h.symbol, fontWeight = FontWeight.SemiBold)
                        Text(r.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Text(Fmt.number(r.h.qty, 0), Modifier.weight(1f), textAlign = TextAlign.End)
                    Text(Fmt.price(r.h.avgPrice), Modifier.weight(1f), textAlign = TextAlign.End)
                    Text(Fmt.price(r.price), Modifier.weight(1f), textAlign = TextAlign.End)
                    Text(Fmt.price(r.value), Modifier.weight(1f), textAlign = TextAlign.End)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { ChangeText(gain, Fmt.price(gain)) }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { ChangeText(gain, Fmt.percent(gain?.let { it / r.cost * 100 }, signed = true)) }
                    IconButton(onClick = { app.user.update { u -> u.copy(holdings = u.holdings.filterNot { it.symbol == r.h.symbol }) } }) { Icon(Icons.Filled.Close, "Remove") }
                }
                HorizontalDivider(thickness = 0.5.dp)
            }
            item {
                SectionTitle("By sector")
                val bySector = rows.groupBy { it.sector }.mapValues { (_, v) -> v.sumOf { it.value ?: it.cost } }.entries.sortedByDescending { it.value }
                bySector.forEach { (sector, v) ->
                    val frac = if (value > 0) v / value else 0.0
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(sector, Modifier.width(220.dp))
                        LinearProgressIndicator(progress = { frac.toFloat() }, Modifier.weight(1f).height(10.dp))
                        Text(Fmt.percent(frac * 100), Modifier.width(80.dp), textAlign = TextAlign.End)
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun AddHolding(market: Market) {
    val app = LocalApp.current
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<String?>(null) }
    var qty by remember { mutableStateOf("") }
    var avg by remember { mutableStateOf("") }
    val matches = remember(query, picked) { if (picked != null) emptyList() else searchStocks(market, query) }
    SectionTitle("Add a holding")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(280.dp)) {
            OutlinedTextField(query, { query = it; picked = null }, label = { Text("Stock") }, singleLine = true)
            DropdownMenu(expanded = matches.isNotEmpty(), onDismissRequest = {}, properties = androidx.compose.ui.window.PopupProperties(focusable = false)) {
                matches.forEach { s -> DropdownMenuItem(text = { Text("${s.symbol} · ${s.name}", maxLines = 1) }, onClick = { picked = s.symbol; query = s.symbol }) }
            }
        }
        OutlinedTextField(qty, { qty = it }, label = { Text("Quantity") }, singleLine = true, modifier = Modifier.width(130.dp))
        OutlinedTextField(avg, { avg = it }, label = { Text("Average price ₹") }, singleLine = true, modifier = Modifier.width(170.dp))
        val q = qty.toDoubleOrNull(); val a = avg.toDoubleOrNull()
        Button(enabled = picked != null && q != null && q > 0 && a != null && a >= 0, onClick = {
            app.user.update { u ->
                // Adding to an existing holding merges quantities and averages the cost.
                val old = u.holdings.firstOrNull { it.symbol == picked }
                val merged = if (old == null) Holding(picked!!, q!!, a!!)
                else Holding(old.symbol, old.qty + q!!, (old.qty * old.avgPrice + q * a!!) / (old.qty + q))
                u.copy(holdings = u.holdings.filterNot { it.symbol == picked } + merged)
            }
            query = ""; picked = null; qty = ""; avg = ""
        }) { Text("Add") }
    }
}
