SIGNALS HACKER — ANDROID PROJECT

This is a native Android WebView wrapper around the Signals Hacker dashboard.
It loads app/src/main/assets/index.html locally, so no website hosting is needed.

Build in Code on the Go:
1. Extract this ZIP into a folder.
2. In Code on the Go, choose Open Existing Project.
3. Select the extracted SignalsHacker folder (the one containing settings.gradle).
4. Wait for Gradle sync.
5. Use Build/Run or the APK build action to create a debug APK.
6. Export the APK from Code on the Go and install it.

Project uses Android Gradle Plugin 8.7.3, compileSdk 35, minSdk 23.
Internet permission is required for live market data.
The dashboard stores its settings/history in WebView local storage.
Browser Notification API support inside WebView varies; alert button may not work in this first APK.
This project does not execute trades and does not guarantee profitable signals.

Market list update: 50 Binance USDT symbols and 56 Forex pairs.
Updated for Code on the Go Gradle 9.6.1: Android Gradle Plugin 9.4.0 and compileSdk 36.


FOREX REPAIR (version 1.1):
- Forex no longer asks for a Twelve Data API key.
- The Android WebView calls a native Java HTTPS bridge to retrieve Yahoo Finance chart candles, avoiding browser CORS restrictions.
- Supports 56 configured Forex pairs, including major, minor and selected exotic pairs (availability depends on Yahoo Finance).
- 1m, 5m, 15m, 30m and 1h intervals are requested from Yahoo; 4h candles are aggregated from 1h candles.
- Crypto/Binance scanning logic is unchanged.
- Yahoo Finance is an unofficial public feed; it may be delayed, rate-limited, unavailable, or change without notice.
- The project version is now 1.2 / versionCode 3. Build a new APK from this project in Code on the Go.
- To install as an update, the APK must be signed with the same signing key as the installed app. If Code on the Go uses a different key, Android will still report a package conflict. Do not uninstall the old app unless you have backed up its local data.


SCANNING FIX (version 1.3):
- Market scan now validates candle data and reports clear timeout/network/data errors instead of silently appearing stuck.
- Forex bridge requests have a 20-second timeout so a missing native callback cannot leave the scan waiting indefinitely.
- Binance requests have a 15-second timeout and validate the returned candle count.
- Signal logic no longer requires an additional MACD acceleration/crossover condition; BUY/SELL still require trend, RSI and MACD agreement. WAIT remains valid when indicators are mixed or the market is ranging.
- WAIT signals are no longer added to recent signal history.
- Added a GitHub Actions workflow at .github/workflows/android-build.yml. Upload the contents of this project folder to the root of a GitHub repository; then use Actions > Build SignalsHacker APK > Run workflow. The generated debug APK is available as an Actions artifact.
- JavaScript syntax was checked. A full Android APK build and live-market test have not yet been run in this environment.
