package io.github.wwwghlena9090.mihbara;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import com.startapp.sdk.adsbase.Ad;
import com.startapp.sdk.adsbase.StartAppAd;
import com.startapp.sdk.adsbase.StartAppSDK;
import com.startapp.sdk.adsbase.adlisteners.AdDisplayListener;
import com.startapp.sdk.adsbase.adlisteners.AdEventListener;
import com.startapp.sdk.adsbase.adlisteners.VideoListener;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
  private static final String APP_URL = "https://wwwghlena9090-sketch.github.io/mihbara/";
  private WebView webView;
  private ValueCallback<Uri[]> fileCallback;
  private static final int FILE_REQ = 1001;

  private StartAppAd preloadedRewarded;
  private StartAppAd preloadedInter;
  private volatile boolean rewardedReady = false;
  private volatile boolean interReady = false;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    StartAppSDK.initParams(this, "210612987").setReturnAdsEnabled(false).init();
    setContentView(R.layout.activity_main);

    webView = findViewById(R.id.webView);
    WebSettings ws = webView.getSettings();
    ws.setJavaScriptEnabled(true);
    ws.setDomStorageEnabled(true);
    ws.setDatabaseEnabled(true);
    ws.setAllowFileAccess(true);
    ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
    webView.clearCache(true);
    webView.addJavascriptInterface(new NativeBridge(), "MihbaraNativeAds");

    webView.setWebViewClient(new WebViewClient() {
      @Override
      public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
        String u = req.getUrl().toString();
        if (u.startsWith("https://wwwghlena9090-sketch.github.io/mihbara")) return false;
        try { startActivity(new Intent(Intent.ACTION_VIEW, req.getUrl())); } catch (Exception ignored) {}
        return true;
      }
    });

    webView.setWebChromeClient(new WebChromeClient() {
      @Override
      public boolean onShowFileChooser(WebView wv, ValueCallback<Uri[]> cb, FileChooserParams params) {
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        fileCallback = cb;
        try { startActivityForResult(params.createIntent(), FILE_REQ); }
        catch (Exception e) { fileCallback = null; return false; }
        return true;
      }
    });

    preloadAds();
    webView.loadUrl(APP_URL);
  }

  private void preloadAds() {
    rewardedReady = false;
    preloadedRewarded = new StartAppAd(this);
    preloadedRewarded.loadAd(StartAppAd.AdMode.REWARDED_VIDEO, new AdEventListener() {
      @Override public void onReceiveAd(Ad ad) { rewardedReady = true; }
      @Override public void onFailedToReceiveAd(Ad ad) { rewardedReady = false; }
    });

    interReady = false;
    preloadedInter = new StartAppAd(this);
    preloadedInter.loadAd(StartAppAd.AdMode.AUTOMATIC, new AdEventListener() {
      @Override public void onReceiveAd(Ad ad) { interReady = true; }
      @Override public void onFailedToReceiveAd(Ad ad) { interReady = false; }
    });
  }

  private void notifySuccess(final String key) {
    runOnUiThread(() -> {
      webView.evaluateJavascript("window.onNativeRewardedSuccess && window.onNativeRewardedSuccess('" + key + "');", null);
      preloadAds();
    });
  }

  private void notifyFallback(final String key, final String msg) {
    final String safeMsg = (msg == null ? "NO_FILL" : msg).replaceAll("[^a-zA-Z0-9_ :.-]", "");
    runOnUiThread(() -> {
      webView.evaluateJavascript("window.onNativeRewardedFallback && window.onNativeRewardedFallback('" + key + "','" + safeMsg + "');", null);
      preloadAds();
    });
  }

  @Override
  protected void onActivityResult(int req, int res, Intent data) {
    if (req == FILE_REQ && fileCallback != null) {
      Uri[] results = null;
      if (res == RESULT_OK && data != null) {
        if (data.getClipData() != null) {
          int cnt = data.getClipData().getItemCount();
          results = new Uri[cnt];
          for (int i = 0; i < cnt; i++) results[i] = data.getClipData().getItemAt(i).getUri();
        } else if (data.getData() != null) {
          results = new Uri[]{data.getData()};
        }
      }
      fileCallback.onReceiveValue(results);
      fileCallback = null;
    }
    super.onActivityResult(req, res, data);
  }

  @Override
  public void onBackPressed() {
    webView.evaluateJavascript("window.mihbaraHandleBack ? window.mihbaraHandleBack() : 'exit'", val -> {
      if (val != null && val.contains("handled")) return;
      if (webView.canGoBack()) webView.goBack();
      else finish();
    });
  }

  class NativeBridge {
    @JavascriptInterface
    public void showRewarded(final String key) {
      final String safe = key == null ? "cite" : key.replaceAll("[^a-zA-Z0-9_]", "");
      runOnUiThread(() -> {
        if (rewardedReady && preloadedRewarded != null) {
          rewardedReady = false;
          final boolean[] completed = {false};
          preloadedRewarded.setVideoListener(new VideoListener() {
            @Override public void onVideoCompleted() { completed[0] = true; notifySuccess(safe); }
          });
          boolean shown = preloadedRewarded.showAd(new AdDisplayListener() {
            @Override public void adHidden(Ad ad) { if (!completed[0]) notifyFallback(safe, "ClosedEarly"); }
            @Override public void adDisplayed(Ad ad) {}
            @Override public void adClicked(Ad ad) {}
            @Override public void adNotDisplayed(Ad ad) { notifyFallback(safe, "NotDisplayed"); }
          });
          if (!shown) notifyFallback(safe, "ShowFalse");
          return;
        }

        if (interReady && preloadedInter != null) {
          interReady = false;
          boolean shown = preloadedInter.showAd(new AdDisplayListener() {
            @Override public void adHidden(Ad ad) { notifySuccess(safe); }
            @Override public void adDisplayed(Ad ad) {}
            @Override public void adClicked(Ad ad) {}
            @Override public void adNotDisplayed(Ad ad) { notifyFallback(safe, "NotDisplayed"); }
          });
          if (!shown) notifyFallback(safe, "ShowFalse");
          return;
        }

        final StartAppAd liveAd = new StartAppAd(MainActivity.this);
        liveAd.loadAd(StartAppAd.AdMode.AUTOMATIC, new AdEventListener() {
          @Override public void onReceiveAd(Ad ad) {
            boolean shown = liveAd.showAd(new AdDisplayListener() {
              @Override public void adHidden(Ad a) { notifySuccess(safe); }
              @Override public void adDisplayed(Ad a) {}
              @Override public void adClicked(Ad a) {}
              @Override public void adNotDisplayed(Ad a) { notifyFallback(safe, "NotDisplayed"); }
            });
            if (!shown) notifyFallback(safe, "ShowFalse");
          }
          @Override public void onFailedToReceiveAd(Ad ad) {
            String err = (ad != null && ad.getErrorMessage() != null) ? ad.getErrorMessage() : "NO_FILL";
            notifyFallback(safe, err);
          }
        });
      });
    }

    @JavascriptInterface
    public void printPage() {
      runOnUiThread(() -> {
        PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
        if (pm != null) {
          PrintDocumentAdapter adapter = webView.createPrintDocumentAdapter("Mihbara-Research");
          pm.print("Mihbara-Research", adapter, new PrintAttributes.Builder().build());
        }
      });
    }

    @JavascriptInterface
    public void saveFile(String dataUrl, String mime, String filename) {
      try {
        int comma = dataUrl.indexOf(',');
        byte[] bytes = Base64.decode(comma >= 0 ? dataUrl.substring(comma + 1) : dataUrl, Base64.DEFAULT);
        if (Build.VERSION.SDK_INT >= 29) {
          ContentValues cv = new ContentValues();
          cv.put(MediaStore.Downloads.DISPLAY_NAME, filename);
          cv.put(MediaStore.Downloads.MIME_TYPE, mime);
          Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
          if (uri != null) {
            try (OutputStream os = getContentResolver().openOutputStream(uri)) { if (os != null) os.write(bytes); }
          }
        } else {
          File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
          File out = new File(dir, filename);
          try (FileOutputStream fos = new FileOutputStream(out)) { fos.write(bytes); }
        }
        runOnUiThread(() -> Toast.makeText(MainActivity.this, "تم الحفظ في التنزيلات: " + filename, Toast.LENGTH_LONG).show());
      } catch (Exception e) {
        runOnUiThread(() -> Toast.makeText(MainActivity.this, "خطأ بالحفظ", Toast.LENGTH_SHORT).show());
      }
    }
  }
}
