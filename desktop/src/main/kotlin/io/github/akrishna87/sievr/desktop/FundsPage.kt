package io.github.akrishna87.sievr.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.akrishna87.sievr.core.mf.CasParser
import io.github.akrishna87.sievr.core.mf.MfHolding
import io.github.akrishna87.sievr.core.mf.MfScheme
import io.github.akrishna87.sievr.core.mf.MutualFunds
import io.github.akrishna87.sievr.core.model.Market
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

private fun pickFile(title: String, vararg extensions: String): File? {
    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
    dialog.setFilenameFilter { _, name -> extensions.any { name.endsWith(it, ignoreCase = true) } }
    dialog.isVisible = true
    return dialog.file?.let { File(dialog.directory, it) }
}

/** What an import found, shown before anything is saved. */
private data class Pending(val holdings: List<MfHolding>, val notes: List<String>)

@Composable
fun FundsPage(market: Market) {
    val app = LocalApp.current
    val user by app.user.data.collectAsState()
    val mf by app.mf.state.collectAsState()
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pending?>(null) }
    var casFile by remember { mutableStateOf<File?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    val schemes = mf.data?.schemes.orEmpty()
    val report = remember(user.mfHoldings, mf.byCode) { MutualFunds.analyze(user.mfHoldings, mf.byCode) }
    val etfIsins = remember(market) { market.stocks.filter { it.isEtf }.mapNotNull { it.data.isin }.toSet() }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        item {
            BackHeader("Mutual funds", (mf.data?.asOf?.ifBlank { null } ?: report.navDate)?.let { "NAVs as of $it · ${schemes.size} schemes" } ?: if (mf.loading) "Loading NAVs…" else "No NAV data yet") {
                OutlinedButton(onClick = { scope.launch { app.mf.refresh() } }, enabled = !mf.loading) { Text(if (mf.loading) "Updating…" else "Refresh NAVs") }
            }
            mf.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            message?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }
        }
        if (user.mfHoldings.isNotEmpty()) item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile("Current value", Fmt.price(report.value), Modifier.width(200.dp))
                Tile("Invested", Fmt.price(report.invested), Modifier.width(200.dp))
                Tile("Gain", Fmt.price(report.gain) + "  (" + Fmt.percent(report.gainPercent, signed = true) + ")", Modifier.width(260.dp))
                Tile("Last day", Fmt.price(report.dayChange) + "  (" + Fmt.percent(report.dayChangePercent, signed = true, decimals = 2) + ")", Modifier.width(260.dp))
            }
        }
        item {
            SectionTitle("Add funds")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = schemes.isNotEmpty(), onClick = {
                    pickFile("Choose your CAS statement (PDF)", ".pdf")?.let { casFile = it }
                }) { Icon(Icons.Filled.Description, null); Spacer(Modifier.width(6.dp)); Text("Import CAS PDF") }
                OutlinedButton(enabled = schemes.isNotEmpty(), onClick = {
                    val f = pickFile("Choose a holdings CSV", ".csv") ?: return@OutlinedButton
                    val r = MutualFunds.parseCsv(f.readText(), schemes)
                    pending = Pending(r.holdings, if (r.unmatched.isEmpty()) emptyList() else listOf("Not found: " + r.unmatched.joinToString(", ")))
                }) { Icon(Icons.Filled.TableChart, null); Spacer(Modifier.width(6.dp)); Text("Import CSV") }
            }
            Text("Your CAS PDF is read on this PC and never uploaded. Request a statement from CAMS, KFintech, MF Central, NSDL or CDSL; its password is usually your PAN (or PAN + date of birth for NSDL/CDSL).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(8.dp))
            AddFund(schemes) { h -> app.user.update { u -> u.copy(mfHoldings = u.mfHoldings.filterNot { it.code == h.code } + h) } }
        }
        if (report.positions.isNotEmpty()) {
            item {
                SectionTitle("Holdings")
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(vertical = 8.dp)) {
                    Text("Scheme", Modifier.weight(3f).padding(start = 12.dp), fontWeight = FontWeight.SemiBold)
                    listOf("Units", "Avg NAV", "NAV", "Value", "Gain", "Gain %", "1D", "Weight").forEach {
                        Text(it, Modifier.weight(if (it == "Value" || it == "Gain") 1.25f else 1f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
                    }
                    Spacer(Modifier.width(48.dp))
                }
            }
            items(report.positions, key = { it.holding.code }) { p ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(3f).padding(start = 12.dp, end = 8.dp)) {
                        Text(p.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text(p.scheme?.let { "${it.subCategory} · ${it.amc.removeSuffix(" Mutual Fund")}" } ?: "Not in the latest AMFI list",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(Fmt.indian(p.holding.units, 3), Modifier.weight(1f), textAlign = TextAlign.End)
                    Text(p.averageNav?.let { "₹" + Fmt.indian(it, 3) } ?: "—", Modifier.weight(1f), textAlign = TextAlign.End)
                    Text(p.scheme?.let { "₹" + Fmt.indian(it.nav, 3) } ?: "—", Modifier.weight(1f), textAlign = TextAlign.End)
                    Text(Fmt.price(p.value), Modifier.weight(1.25f), maxLines = 1, textAlign = TextAlign.End)
                    Box(Modifier.weight(1.25f), contentAlignment = Alignment.CenterEnd) { ChangeText(p.gain, Fmt.price(p.gain)) }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { ChangeText(p.gainPercent, Fmt.percent(p.gainPercent, signed = true)) }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { ChangeText(p.dayChange, Fmt.price(p.dayChange)) }
                    Text(Fmt.percent(p.weight), Modifier.weight(1f), textAlign = TextAlign.End)
                    IconButton(onClick = { app.user.update { u -> u.copy(mfHoldings = u.mfHoldings.filterNot { it.code == p.holding.code }) } }) { Icon(Icons.Filled.Close, "Remove") }
                }
                HorizontalDivider(thickness = 0.5.dp)
            }
            item { Mix("Asset mix", report.assetMix) }
            item { Mix("By category", report.byCategory) }
            item { Mix("By fund house", report.byAmc); Spacer(Modifier.height(32.dp)) }
        }
    }

    casFile?.let { file ->
        var password by remember(file) { mutableStateOf("") }
        var error by remember(file) { mutableStateOf<String?>(null) }
        var busy by remember(file) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!busy) casFile = null },
            title = { Text("Statement password") },
            text = {
                Column {
                    Text(file.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(password, { password = it; error = null }, singleLine = true, label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(), isError = error != null, supportingText = { error?.let { Text(it) } })
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        when (val o = CasReader.read(file, password)) {
                            CasReader.Outcome.WrongPassword -> { error = "Wrong password"; busy = false }
                            is CasReader.Outcome.Failed -> { error = o.message; busy = false }
                            is CasReader.Outcome.Read -> {
                                val r = CasParser.parse(o.text, schemes, etfIsins)
                                val notes = buildList {
                                    if (r.unmatched.isNotEmpty()) add("Not matched to AMFI schemes: " + r.unmatched.joinToString { it.name.ifBlank { it.isin } })
                                    if (r.missingCost > 0) add("${r.missingCost} holdings had no cost in the statement, so their current value was used as the amount invested.")
                                    if (r.etfsSkipped > 0) add("${r.etfsSkipped} ETFs were left out; add them under Portfolio.")
                                }
                                if (r.holdings.isEmpty()) { error = "No mutual funds found in that statement."; busy = false }
                                else { pending = Pending(r.holdings, notes); casFile = null }
                            }
                        }
                    }
                }) { Text(if (busy) "Reading…" else "Import") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { casFile = null }) { Text("Cancel") } },
        )
    }

    pending?.let { p ->
        var replace by remember(p) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Import ${p.holdings.size} funds?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Invested ${Fmt.price(p.holdings.sumOf { it.invested })} across ${p.holdings.size} schemes.")
                    p.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Row(Modifier.clickable { replace = !replace }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(replace, { replace = it })
                        Text("Replace the funds I already have")
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = p.holdings.isNotEmpty(), onClick = {
                    app.user.update { u ->
                        val keep = if (replace) emptyList() else u.mfHoldings.filter { h -> p.holdings.none { it.code == h.code } }
                        // Keep the "since" date entered earlier for a fund that is being updated.
                        u.copy(mfHoldings = keep + p.holdings.map { h -> h.copy(since = h.since ?: u.mfHoldings.firstOrNull { it.code == h.code }?.since) })
                    }
                    message = "Imported ${p.holdings.size} funds."
                    pending = null
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AddFund(schemes: List<MfScheme>, onAdd: (MfHolding) -> Unit) {
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<MfScheme?>(null) }
    var units by remember { mutableStateOf("") }
    var invested by remember { mutableStateOf("") }
    val matches = remember(query, picked, schemes) { if (picked != null || query.length < 3) emptyList() else MutualFunds.search(schemes, query, 8) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(420.dp)) {
            OutlinedTextField(query, { query = it; picked = null }, label = { Text("Fund name, scheme code or ISIN") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            DropdownMenu(expanded = matches.isNotEmpty(), onDismissRequest = {}, properties = androidx.compose.ui.window.PopupProperties(focusable = false)) {
                matches.forEach { s -> DropdownMenuItem(text = { Text(s.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }, onClick = { picked = s; query = s.name }) }
            }
        }
        OutlinedTextField(units, { units = it }, label = { Text("Units") }, singleLine = true, modifier = Modifier.width(130.dp))
        OutlinedTextField(invested, { invested = it }, label = { Text("Amount invested ₹") }, singleLine = true, modifier = Modifier.width(190.dp))
        val u = units.toDoubleOrNull(); val i = invested.toDoubleOrNull()
        Button(enabled = picked != null && u != null && u > 0 && i != null && i >= 0, onClick = {
            onAdd(MfHolding(picked!!.code, u!!, i!!, picked!!.name))
            query = ""; picked = null; units = ""; invested = ""
        }) { Text("Add") }
    }
}

@Composable
private fun Mix(title: String, parts: List<Pair<String, Double>>) {
    SectionTitle(title)
    parts.take(8).forEach { (label, pct) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.width(260.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            LinearProgressIndicator(progress = { (pct / 100).toFloat().coerceIn(0f, 1f) }, Modifier.weight(1f).height(10.dp))
            Text(Fmt.percent(pct), Modifier.width(80.dp), textAlign = TextAlign.End)
        }
    }
}
