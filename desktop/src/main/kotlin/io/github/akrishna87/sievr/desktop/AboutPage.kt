package io.github.akrishna87.sievr.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.akrishna87.sievr.core.model.Market

@Composable
fun AboutPage(market: Market) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Sievr for Windows", style = MaterialTheme.typography.headlineMedium)
        Text("Version $APP_VERSION. A free stock screener for Indian markets (NSE and BSE). No account and no paywall: every ratio, score and screen is " +
            "calculated on this computer from one end-of-day data file rebuilt each weekday evening.")
        Text("Data as of ${market.snapshot.asOf} · ${market.stocks.size} stocks and ETFs. Your watchlist, saved screens and portfolio are stored only on this computer, in ${AppDir.dir}.")
        Text("Sievr is a research tool, not investment advice. It is not registered with SEBI as an investment adviser or research analyst. " +
            "Data can be late, incomplete or wrong; check important figures with company filings before you act.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Formula examples", style = MaterialTheme.typography.titleMedium)
        Text("PE < Industry_PE AND ROCE > 20 AND Price > SMA200\nROE > 15 AND DE < 0.5 AND Piotroski >= 7")
    }
}
