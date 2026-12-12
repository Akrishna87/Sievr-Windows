package io.github.akrishna87.sievr.desktop

import io.github.akrishna87.sievr.core.backtest.Backtester
import io.github.akrishna87.sievr.core.metrics.Enricher
import io.github.akrishna87.sievr.core.model.SnapshotIO
import io.github.akrishna87.sievr.core.screen.Presets
import io.github.akrishna87.sievr.core.screen.ScreenEngine
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SmokeTest {
    @Test
    fun formatsIndianNumbers() {
        assertEquals("₹1,25,037.50", Fmt.price(125037.5))
        assertEquals("₹46,704.35", Fmt.price(46704.35))
        assertEquals("-₹5.00".replace("₹", ""), "-" + Fmt.indian(5.0))
        assertEquals("—", Fmt.metric("pe", null))
    }

    /** Loads the published snapshot (skipped when offline) and runs every preset plus a backtest. */
    @Test
    fun runsPresetsOnLiveData() {
        val bytes = runCatching { Http.get(DATA_URL + "snapshot.json.gz") }.getOrNull()
        assumeTrue("market data not reachable", bytes != null)
        val market = Enricher.enrich(bytes!!.inputStream().use { SnapshotIO.read(it) })
        assertTrue(market.stocks.size > 500)
        val counts = Presets.all.associate { it.name to ScreenEngine.run(it, market.stocks).size }
        println("Preset matches: $counts")
        assertTrue(counts.values.any { it > 0 })
        val r = Backtester.run(Presets.all.first(), market, Backtester.Settings(years = 2))
        println("Backtest CAGR: ${r?.cagr} vs ${r?.benchmarkCagr}")
        assertTrue(r != null && r.curve.size > 10)
    }
}
