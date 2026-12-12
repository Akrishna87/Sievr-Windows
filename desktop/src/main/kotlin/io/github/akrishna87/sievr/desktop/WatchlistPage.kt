package io.github.akrishna87.sievr.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.akrishna87.sievr.core.model.Market

private val watchColumns = listOf("price", "chg1d", "ret1m", "ret1y", "mcap", "pe", "roe", "roce", "de", "divYield", "rsi14", "fromHigh52")

@Composable
fun WatchlistPage(market: Market) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val user by app.user.data.collectAsState()
    val sort = remember { SortState(null, true) }
    val stocks = remember(user.watchlist, market) { user.watchlist.mapNotNull { market[it] } }
    val rows = remember(stocks, sort.by, sort.desc) { sort.apply(stocks) }
    Column(Modifier.fillMaxSize()) {
        BackHeader("Watchlist", "${stocks.size} stocks")
        if (stocks.isEmpty()) {
            Text("Nothing here yet. Search for a stock and press Watch.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            StockTable(rows, watchColumns, sort.by, sort.desc, sort::toggle, { nav.stock(it.symbol) }, trailing = { s ->
                IconButton(onClick = { app.user.update { u -> u.copy(watchlist = u.watchlist - s.symbol) } }) { Icon(Icons.Filled.Close, "Remove") }
            })
        }
    }
}
