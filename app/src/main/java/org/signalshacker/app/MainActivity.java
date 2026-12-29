package org.signalshacker.app;

import android.app.Activity;
import android.content.ContentValues;
import android.content.ContentResolver;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.OutputStream;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Environment;
import android.os.Build;
import java.io.File;
import java.io.FileOutputStream;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private WebView webView;
    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setSupportZoom(false);

        webView.addJavascriptInterface(new ForexBridge(), "AndroidForex");
        webView.addJavascriptInterface(new SignalsBridge(), "AndroidSignals");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());
        webView.loadUrl("file:///android_asset/index.html");
    }


    private class SignalsBridge {
        @JavascriptInterface
        public void exportSignals(final String json) {
            runOnUiThread(() -> writeSignalExport(json));
        }
    }

    private void writeSignalExport(String json) {
        try {
            JSONArray signals = new JSONArray(json);

            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver resolver = getContentResolver();
                String relativePath = Environment.DIRECTORY_DOWNLOADS + "/SignalsHacker/";

                String selection = MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                        + MediaStore.MediaColumns.RELATIVE_PATH + "=?";
                String[] selectionArgs = {"signals.json", relativePath};

                try (android.database.Cursor cursor = resolver.query(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        new String[]{MediaStore.MediaColumns._ID},
                        selection, selectionArgs, null)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        long id = cursor.getLong(0);
                        Uri oldFile = Uri.withAppendedPath(
                                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                String.valueOf(id));
                        resolver.delete(oldFile, null, null);
                    }
                }

                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, "signals.json");
                values.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath);
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);

                Uri fileUri = resolver.insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);

                if (fileUri == null) throw new Exception("Could not create export file");

                try (OutputStream stream = resolver.openOutputStream(fileUri)) {
                    if (stream == null) throw new Exception("Could not open export file");
                    stream.write(signals.toString().getBytes("UTF-8"));
                    stream.flush();
                }

                ContentValues complete = new ContentValues();
                complete.put(MediaStore.MediaColumns.IS_PENDING, 0);
                resolver.update(fileUri, complete, null, null);

            } else {
                File folder = new File(
                        Environment.getExternalStoragePublicDirectory(
                                Environment.DIRECTORY_DOWNLOADS),
                        "SignalsHacker");
                if (!folder.exists() && !folder.mkdirs())
                    throw new Exception("Could not create export folder");

                File output = new File(folder, "signals.json");
                try (FileOutputStream stream = new FileOutputStream(output)) {
                    stream.write(signals.toString().getBytes("UTF-8"));
                    stream.flush();
                }
            }

            android.util.Log.i("SignalsHacker", "Signal export successful");
        } catch (Exception e) {
            android.util.Log.e("SignalsHacker", "Signal export failed", e);
        }
    }

    private class ForexBridge {
        @JavascriptInterface
        public void getForexData(final String symbol, final String timeframe, final int requestId) {
            networkExecutor.execute(() -> {
                String response;
                try {
                    response = downloadYahooCandles(symbol, timeframe);
                } catch (Exception e) {
                    response = new JSONObject() {{
                        try { put("error", e.getMessage() == null ? "Forex data request failed" : e.getMessage()); }
                        catch (Exception ignored) {}
                    }}.toString();
                }
                final String result = response;
                runOnUiThread(() -> {
                    if (webView != null) {
                        String js = "window.onForexDataLoaded(" + requestId + "," +
                                JSONObject.quote(result) + ");";
                        webView.evaluateJavascript(js, null);
                    }
                });
            });
        }
    }

    private String downloadYahooCandles(String pair, String timeframe) throws Exception {
        String yahooSymbol = pair.replace("/", "") + "=X";
        String interval;
        String range;
        if ("1m".equals(timeframe)) { interval = "1m"; range = "5d"; }
        else if ("5m".equals(timeframe)) { interval = "5m"; range = "1mo"; }
        else if ("15m".equals(timeframe)) { interval = "15m"; range = "1mo"; }
        else if ("30m".equals(timeframe)) { interval = "30m"; range = "1mo"; }
        else { interval = "1h"; range = "3mo"; }

        String urlText = "https://query1.finance.yahoo.com/v8/finance/chart/" + yahooSymbol +
                "?range=" + range + "&interval=" + interval + "&includePrePost=false";
        HttpURLConnection connection = (HttpURLConnection) new URL(urlText).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 SignalsHacker/1.1");
        try {
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream));
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
            reader.close();
            if (status < 200 || status >= 300)
                throw new Exception("Yahoo Finance returned HTTP " + status);
            JSONObject root = new JSONObject(body.toString());
            JSONObject chart = root.getJSONObject("chart");
            if (chart.isNull("result")) {
                JSONObject error = chart.optJSONObject("error");
                throw new Exception(error == null ? "No Forex data returned" :
                        error.optString("description", "No Forex data returned"));
            }
            JSONObject result = chart.getJSONArray("result").getJSONObject(0);
            JSONArray times = result.getJSONArray("timestamp");
            JSONObject quote = result.getJSONObject("indicators")
                    .getJSONArray("quote").getJSONObject(0);
            JSONArray opens = quote.getJSONArray("open");
            JSONArray highs = quote.getJSONArray("high");
            JSONArray lows = quote.getJSONArray("low");
            JSONArray closes = quote.getJSONArray("close");
            JSONArray candles = new JSONArray();
            for (int i = 0; i < times.length(); i++) {
                if (opens.isNull(i) || highs.isNull(i) || lows.isNull(i) || closes.isNull(i)) continue;
                JSONObject candle = new JSONObject();
                candle.put("time", times.getLong(i) * 1000L);
                candle.put("open", opens.getDouble(i));
                candle.put("high", highs.getDouble(i));
                candle.put("low", lows.getDouble(i));
                candle.put("close", closes.getDouble(i));
                candles.put(candle);
            }
            if (candles.length() < 60) throw new Exception("Not enough Forex candles returned. Try a longer timeframe.");
            if ("4h".equals(timeframe)) candles = aggregateFourHour(candles);
            return candles.toString();
        } finally {
            connection.disconnect();
        }
    }

    private JSONArray aggregateFourHour(JSONArray source) throws Exception {
        JSONArray out = new JSONArray();
        for (int start = 0; start + 3 < source.length(); start += 4) {
            JSONObject first = source.getJSONObject(start);
            JSONObject last = source.getJSONObject(start + 3);
            double high = first.getDouble("high");
            double low = first.getDouble("low");
            for (int j = start + 1; j <= start + 3; j++) {
                JSONObject item = source.getJSONObject(j);
                high = Math.max(high, item.getDouble("high"));
                low = Math.min(low, item.getDouble("low"));
            }
            JSONObject candle = new JSONObject();
            candle.put("time", first.getLong("time"));
            candle.put("open", first.getDouble("open"));
            candle.put("high", high);
            candle.put("low", low);
            candle.put("close", last.getDouble("close"));
            out.put(candle);
        }
        return out;
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        networkExecutor.shutdownNow();
        super.onDestroy();
    }
}
