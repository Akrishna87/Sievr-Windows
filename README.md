# Sievr for Windows

**A free stock screener for Indian markets (NSE and BSE), as a native Windows app.** No account, no paywall: every
ratio, score and screen is calculated on your PC from the same end-of-day data file that powers the
[Android app](https://github.com/Akrishna87/Sievr), rebuilt every weekday evening.

**Download:** `Sievr-Setup.msi` (or `.exe`) from the [`app-latest` release](../../releases/tag/app-latest). It installs per user,
needs no admin rights, and each new build upgrades the previous one.

## What's in it

- **Screens**: 40 ready-made screens (Magic Formula, Graham, Coffee Can, Piotroski 8+, golden cross, promoters buying…),
  **plain-English** screens ("profitable small caps with low debt and ROE above 20 in pharma") and **custom formulas**
  (`PE < Industry_PE AND ROCE > 20 AND Price > SMA200`). Sort by any column, save your own, export to CSV.
- **Stock pages**: interactive price chart (1M–5Y), Sievr scores, 120+ metrics by category, candlestick patterns,
  financial statements, shareholding and peers.
- **Backtesting**: replay any screen over 1–5 years against the Nifty 50 (CAGR, drawdown, volatility, Sharpe, win rate),
  with the same look-ahead and survivorship-bias warnings as the Android app.
- **Watchlist** and **Portfolio** (holdings, gains, day change, sector mix).
- Light and dark themes. Search any stock or ETF from the bar at the top.

Your watchlist, saved screens and portfolio live in `%APPDATA%\Sievr\user.json`, never leaving your PC. Market data is
cached in the same folder and refreshed when a newer file is published.

- **Mutual funds**: import your CAS statement PDF (CAMS, KFintech, MF Central, NSDL or CDSL; read on your PC, never
  uploaded), a holdings CSV, or add funds by name with units and amount invested. Values refresh with AMFI's NAVs, with
  gains, the last day's change, and asset, category and fund-house mix.

Not yet in the Windows app (they exist on Android): demat share-statement import, family folders, price alerts,
compare view and the DCF calculators.

## How it's built

```
core/      The screening engine: plain Kotlin, vendored unchanged from Akrishna87/Sievr (scripts/sync-core.sh refreshes it)
desktop/   Compose Multiplatform for Desktop UI, packaged to MSI/EXE with jpackage
```

- Run it: `./gradlew :desktop:run` (any OS with JDK 17+)
- Tests: `./gradlew :core:test :desktop:test` (the desktop test also runs every preset on the live data file when online)
- Windows installers: `./gradlew :desktop:packageMsi :desktop:packageExe` on Windows (WiX is preinstalled on GitHub's Windows runners);
  the `Windows` workflow does this on every push to `main` and publishes the `app-latest` release.

Sievr is a research tool, not investment advice, and is not registered with SEBI.

## Code signing

The workflow signs both installers with `signtool` when two repository secrets exist: `WINDOWS_CERT_PFX_BASE64` (a code-signing
`.pfx`, base64-encoded) and `WINDOWS_CERT_PASSWORD`. It verifies each signature and fails the build if signing fails. With no
certificate configured, the build still succeeds but the release notes say the installers are unsigned.
