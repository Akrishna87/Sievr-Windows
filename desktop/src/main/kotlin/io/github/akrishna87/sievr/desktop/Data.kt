package io.github.akrishna87.sievr.desktop

import io.github.akrishna87.sievr.core.metrics.Enricher
import io.github.akrishna87.sievr.core.mf.MfData
import io.github.akrishna87.sievr.core.mf.MfHolding
import io.github.akrishna87.sievr.core.mf.MfScheme
import io.github.akrishna87.sievr.core.model.Market
import io.github.akrishna87.sievr.core.model.SnapshotIO
import io.github.akrishna87.sievr.core.screen.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

const val APP_VERSION = "0.1"
const val DATA_URL = "https://github.com/Akrishna87/Sievr/releases/download/data-latest/"

/** Where the app keeps its files: %APPDATA%\Sievr on Windows, ~/.sievr elsewhere. */
object AppDir {
    val dir: File by lazy {
        val appData = System.getenv("APPDATA")
        (if (appData != null) File(appData, "Sievr") else File(System.getProperty("user.home"), ".sievr")).also { it.mkdirs() }
    }
}

object Http {
    fun get(url: String, redirects: Int = 5): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 20_000
        conn.readTimeout = 60_000
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("User-Agent", "Sievr/$APP_VERSION (Windows)")
        try {
            val code = conn.responseCode
            if (code in 300..399 && redirects > 0) {
                val next = conn.getHeaderField("Location") ?: throw IOException("Redirect without location")
                return get(URL(URL(url), next).toString(), redirects - 1)
            }
            if (code != 200) throw IOException("HTTP $code for $url")
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }
}

sealed interface MarketState {
    data object Loading : MarketState
    data class Ready(val market: Market, val refreshing: Boolean = false, val error: String? = null) : MarketState
    data class Failed(val message: String) : MarketState
}

@Serializable
private data class Meta(val asOf: String = "", val generatedAt: String = "")

/** Keeps the last downloaded snapshot on disk, enriches it in memory and checks for a newer one. */
class MarketRepository {
    private val file = File(AppDir.dir, "snapshot.json.gz")
    private val versionFile = File(AppDir.dir, "snapshot.version")
    private val mutex = Mutex()
    private val _state = MutableStateFlow<MarketState>(MarketState.Loading)
    val state: StateFlow<MarketState> = _state.asStateFlow()
    val market: Market? get() = (state.value as? MarketState.Ready)?.market

    suspend fun start() {
        if (market == null && file.exists()) runCatching { load() }.onFailure { file.delete() }
        refresh(force = false)
    }

    suspend fun refresh(force: Boolean): Boolean = mutex.withLock {
        setRefreshing(true)
        try {
            val bust = "?refresh=${System.currentTimeMillis()}"
            val meta = withContext(Dispatchers.IO) {
                SnapshotIO.json.decodeFromString(Meta.serializer(), String(Http.get(DATA_URL + "meta.json" + bust)))
            }
            val have = versionFile.takeIf { it.exists() }?.readText()
            if (!force && have == meta.generatedAt && file.exists()) {
                if (market == null) load()
                setRefreshing(false)
                return false
            }
            withContext(Dispatchers.IO) {
                val tmp = File(AppDir.dir, "snapshot.download")
                tmp.writeBytes(Http.get(DATA_URL + "snapshot.json.gz" + bust))
                // Parse it before replacing the good copy.
                val downloaded = tmp.inputStream().use { SnapshotIO.read(it) }
                if (downloaded.generatedAt != meta.generatedAt) {
                    tmp.delete()
                    throw IllegalStateException("Downloaded snapshot does not match the latest metadata")
                }
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
                versionFile.writeText(meta.generatedAt)
            }
            load()
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = if (e is IOException) "Couldn't reach the market data server. Check your connection."
            else "The new market data couldn't be read, so you're seeing the last good copy. (${e.message?.take(80)})"
            _state.value = when (val s = _state.value) {
                is MarketState.Ready -> s.copy(refreshing = false, error = message)
                else -> MarketState.Failed(message)
            }
            false
        }
    }

    private suspend fun load() {
        val market = withContext(Dispatchers.Default) {
            Enricher.enrich(file.inputStream().use { SnapshotIO.read(it) })
        }
        _state.value = MarketState.Ready(market)
    }

    private fun setRefreshing(on: Boolean) {
        _state.value = when (val s = _state.value) {
            is MarketState.Ready -> s.copy(refreshing = on, error = null)
            else -> s
        }
    }
}

@Serializable
data class Holding(val symbol: String, val qty: Double, val avgPrice: Double)

@Serializable
data class UserData(
    val acceptedDisclaimer: Boolean = false,
    val dark: Boolean? = null,
    val watchlist: List<String> = emptyList(),
    val screens: List<Screen> = emptyList(),
    val holdings: List<Holding> = emptyList(),
    val mfHoldings: List<MfHolding> = emptyList(),
)

/** Watchlist, saved screens and portfolio, as one JSON file in the app folder. */
class UserStore {
    private val file = File(AppDir.dir, "user.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private val _data = MutableStateFlow(read())
    val data: StateFlow<UserData> = _data.asStateFlow()

    private fun read(): UserData = runCatching { json.decodeFromString(UserData.serializer(), file.readText()) }.getOrDefault(UserData())

    fun update(change: (UserData) -> UserData) {
        val next = change(_data.value)
        _data.value = next
        runCatching {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json.encodeToString(UserData.serializer(), next))
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}

/** Latest NAVs for every mutual fund scheme (AMFI, rebuilt nightly), kept in one file that each update replaces. */
class MfRepository {
    data class State(
        val data: MfData? = null,
        val byCode: Map<Int, MfScheme> = emptyMap(),
        val loading: Boolean = false,
        val error: String? = null,
    )

    private val file = File(AppDir.dir, "mf.json.gz")
    private val stamp = File(AppDir.dir, "mf.checked")
    private val mutex = Mutex()
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Loads the saved NAVs, then downloads new ones if the saved copy is a few hours old. */
    suspend fun start() {
        if (_state.value.data == null && file.exists()) runCatching { load() }.onFailure { file.delete() }
        val checked = stamp.takeIf { it.exists() }?.readText()?.toLongOrNull() ?: 0L
        if (System.currentTimeMillis() - checked > 3 * 3600_000L || _state.value.data == null) refresh()
    }

    suspend fun refresh(): Boolean = mutex.withLock {
        _state.value = _state.value.copy(loading = true, error = null)
        try {
            withContext(Dispatchers.IO) {
                val tmp = File(AppDir.dir, "mf.download")
                tmp.writeBytes(Http.get(DATA_URL + "mf.json.gz?refresh=${System.currentTimeMillis()}"))
                read(tmp) // make sure it parses before replacing the good copy
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
                stamp.writeText(System.currentTimeMillis().toString())
            }
            load()
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                loading = false,
                error = if (e is IOException) "Couldn't download the latest NAVs. Check your connection." else "NAV data couldn't be read.",
            )
            false
        }
    }

    private suspend fun load() {
        val data = withContext(Dispatchers.IO) { read(file) }
        _state.value = State(data, data.schemes.associateBy { it.code })
    }

    private fun read(f: File): MfData = java.util.zip.GZIPInputStream(f.inputStream().buffered()).use {
        SnapshotIO.json.decodeFromString(MfData.serializer(), it.readBytes().decodeToString())
    }
}
