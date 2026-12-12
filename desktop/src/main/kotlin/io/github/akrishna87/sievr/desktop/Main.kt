package io.github.akrishna87.sievr.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.unit.DpSize
import io.github.akrishna87.sievr.core.model.Market
import io.github.akrishna87.sievr.core.screen.Screen

sealed interface Route {
    data object Screens : Route
    data object Watchlist : Route
    data object Portfolio : Route
    data object Funds : Route
    data object About : Route
    data class Results(val screen: Screen, val saved: Boolean) : Route
    data class StockPage(val symbol: String) : Route
    data class Backtest(val screen: Screen) : Route
}

class Nav {
    var stack by mutableStateOf<List<Route>>(listOf(Route.Screens))
        private set
    val current: Route get() = stack.last()
    fun push(r: Route) { stack = stack + r }
    fun back() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun tab(r: Route) { stack = listOf(r) }
    fun stock(symbol: String) = push(Route.StockPage(symbol))
}

val LocalNav = staticCompositionLocalOf<Nav> { error("no nav") }
val LocalApp = staticCompositionLocalOf<AppState> { error("no app") }

class AppState {
    val market = MarketRepository()
    val mf = MfRepository()
    val user = UserStore()
}

private val green = Color(0xFF1B8A5A)
private val red = Color(0xFFD64545)
val gain: Color get() = green
val loss: Color get() = red

@Composable
fun SievrTheme(dark: Boolean, content: @Composable () -> Unit) {
    val scheme = if (dark) darkColorScheme(primary = Color(0xFF4FD1A0), secondary = Color(0xFF8AB4F8))
    else lightColorScheme(primary = Color(0xFF0F7B55), secondary = Color(0xFF1A5FB4))
    MaterialTheme(colorScheme = scheme, content = content)
}

fun main() = application {
    val app = remember { AppState() }
    Window(
        onCloseRequest = ::exitApplication,
        title = "Sievr",
        state = WindowState(size = DpSize(1280.dp, 820.dp)),
    ) {
        val user by app.user.data.collectAsState()
        val dark = user.dark ?: androidx.compose.foundation.isSystemInDarkTheme()
        SievrTheme(dark) {
            CompositionLocalProvider(LocalApp provides app) { Root() }
        }
    }
}

private data class Tab(val route: Route, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Route.Screens, "Screens", Icons.Filled.FilterAlt),
    Tab(Route.Watchlist, "Watchlist", Icons.AutoMirrored.Filled.List),
    Tab(Route.Portfolio, "Portfolio", Icons.Filled.PieChart),
    Tab(Route.Funds, "Funds", Icons.Filled.AccountBalance),
    Tab(Route.About, "About", Icons.Filled.Info),
)

@Composable
fun Root() {
    val app = LocalApp.current
    val nav = remember { Nav() }
    val state by app.market.state.collectAsState()
    val user by app.user.data.collectAsState()
    LaunchedEffect(Unit) { app.market.start() }
    LaunchedEffect(Unit) { app.mf.start() }

    if (!user.acceptedDisclaimer) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Welcome to Sievr") },
            text = {
                Text(
                    "Sievr is a free stock screener for companies listed on NSE and BSE. It works out every ratio, score and " +
                        "screen on your computer from end-of-day market data that updates each weekday evening.\n\n" +
                        "Sievr is a research tool, not investment advice. It is not registered with SEBI as an investment " +
                        "adviser or research analyst. Data can be late, incomplete or wrong; check important figures with " +
                        "company filings before you act.",
                    Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = { TextButton(onClick = { app.user.update { it.copy(acceptedDisclaimer = true) } }) { Text("I understand") } },
        )
    }

    CompositionLocalProvider(LocalNav provides nav) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Row(Modifier.fillMaxSize()) {
                NavigationRail {
                    Spacer(Modifier.height(8.dp))
                    tabs.forEach { t ->
                        val selected = nav.stack.first() == t.route
                        NavigationRailItem(selected = selected, onClick = { nav.tab(t.route) }, icon = { Icon(t.icon, null) }, label = { Text(t.label) })
                    }
                    Spacer(Modifier.weight(1f))
                    val dark = user.dark ?: androidx.compose.foundation.isSystemInDarkTheme()
                    IconButton(onClick = { app.user.update { it.copy(dark = !dark) } }) {
                        Icon(if (dark) Icons.Filled.LightMode else Icons.Filled.DarkMode, "Toggle theme")
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Column(Modifier.fillMaxSize()) {
                    TopBar(state)
                    when (val s = state) {
                        MarketState.Loading -> Centered { CircularProgressIndicator(); Spacer(Modifier.height(12.dp)); Text("Loading market data…") }
                        is MarketState.Failed -> Centered {
                            Text(s.message, color = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { app.scope.launchRefresh(app, true) }) { Text("Try again") }
                        }
                        is MarketState.Ready -> Page(s.market, nav)
                    }
                }
            }
        }
    }
}

@Composable
private fun Page(market: Market, nav: Nav) {
    when (val r = nav.current) {
        Route.Screens -> ScreensPage(market)
        Route.Watchlist -> WatchlistPage(market)
        Route.Portfolio -> PortfolioPage(market)
        Route.Funds -> FundsPage(market)
        Route.About -> AboutPage(market)
        is Route.Results -> ResultsPage(market, r.screen, r.saved)
        is Route.StockPage -> StockPage(market, r.symbol)
        is Route.Backtest -> BacktestPage(market, r.screen)
    }
}

@Composable
fun Centered(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally, content = content)
