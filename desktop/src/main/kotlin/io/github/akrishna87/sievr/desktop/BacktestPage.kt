package io.github.akrishna87.sievr.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.akrishna87.sievr.core.backtest.Backtester
import io.github.akrishna87.sievr.core.metrics.Metrics
import io.github.akrishna87.sievr.core.model.Market
import io.github.akrishna87.sievr.core.screen.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BacktestPage(market: Market, screen: Screen) {
    var years by remember { mutableStateOf(3) }
    var weeks by remember { mutableStateOf(4) }
    var maxHoldings by remember { mutableStateOf(20) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Backtester.Result?>(null) }
    var ran by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        item {
            BackHeader("Backtest: ${screen.name}", "Replay the screen over past years against the Nifty 50")
            Text("Fundamentals are only known as they are today, so filters on them look ahead, and only today's listed stocks are tested (survivorship bias). Treat results as indicative.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Choice("History", listOf(1, 2, 3, 5), years, { "$it y" }) { years = it }
            Choice("Rebalance", listOf(1, 4, 13), weeks, { when (it) { 1 -> "Weekly"; 4 -> "Monthly"; else -> "Quarterly" } }) { weeks = it }
            Choice("Max holdings", listOf(10, 20, 30, 50), maxHoldings, { "$it" }) { maxHoldings = it }
            Spacer(Modifier.height(8.dp))
            Button(enabled = !running, onClick = {
                running = true; ran = true
                scope.launch {
                    val r = withContext(Dispatchers.Default) {
                        Backtester.run(screen, market, Backtester.Settings(years = years, rebalanceWeeks = weeks, maxHoldings = maxHoldings))
                    }
                    result = r; running = false
                }
            }) { Text(if (running) "Running…" else "Run backtest") }
            if (running) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        val r = result
        if (r != null) {
            item {
                SectionTitle("Result")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tile("CAGR", Fmt.percent(r.cagr), Modifier.width(150.dp))
                    Tile("${r.benchmarkName} CAGR", Fmt.percent(r.benchmarkCagr), Modifier.width(190.dp))
                    Tile("Total return", Fmt.percent(r.totalReturn), Modifier.width(150.dp))
                    Tile("Max drawdown", Fmt.percent(r.maxDrawdown), Modifier.width(150.dp))
                    Tile("Volatility", Fmt.percent(r.volatility), Modifier.width(150.dp))
                    Tile("Sharpe", Fmt.number(r.sharpe), Modifier.width(150.dp))
                    Tile("Beat benchmark", Fmt.percent(r.winRate, decimals = 0), Modifier.width(150.dp))
                    Tile("Avg holdings", Fmt.number(r.averageHoldings, 1), Modifier.width(150.dp))
                }
                Spacer(Modifier.height(12.dp))
                LineChart(
                    r.curve.map { it.epochDay },
                    listOf(Series("Strategy", gain, r.curve.map { it.strategy }), Series(r.benchmarkName, Color(0xFF8A8F98), r.curve.map { it.benchmark })),
                    format = { Fmt.number(it, 1) },
                )
                if (r.lookAheadMetrics.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Look-ahead: today's values were used for " + r.lookAheadMetrics.joinToString { Metrics[it]?.label ?: it } + ".",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(24.dp))
            }
        } else if (ran && !running) {
            item { Text("Not enough price history to test this screen.", Modifier.padding(top = 16.dp), color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun <T> Choice(label: String, options: List<T>, selected: T, text: (T) -> String, onPick: (T) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Text(label, Modifier.width(120.dp), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { o -> FilterChip(selected = o == selected, onClick = { onPick(o) }, label = { Text(text(o)) }) }
        }
    }
}
