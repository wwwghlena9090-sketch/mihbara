package io.github.mihbara;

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

    webView.loadUrl(APP_URL);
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
        final StartAppAd videoAd = new StartAppAd(MainActivity.this);
        videoAd.setVideoListener(new VideoListener() {
          @Override public void onVideoCompleted() {
            runOnUiThread(() -> webView.evaluateJavascript("window.onNativeRewardedSuccess && window.onNativeRewardedSuccess('" + safe + "');", null));
          }
        });
        videoAd.loadAd(StartAppAd.AdMode.REWARDED_VIDEO, new AdEventListener() {
          @Override public void onReceiveAd(Ad a) { videoAd.showAd(); }
          @Override public void onFailedToReceiveAd(Ad a) {
            final StartAppAd fullAd = new StartAppAd(MainActivity.this);
            fullAd.loadAd(StartAppAd.AdMode.AUTOMATIC, new AdEventListener() {
              @Override public void onReceiveAd(Ad b) {
                fullAd.showAd(new AdDisplayListener() {
                  @Override public void adHidden(Ad c) {
                    runOnUiThread(() -> webView.evaluateJavascript("window.onNativeRewardedSuccess && window.onNativeRewardedSuccess('" + safe + "');", null));
                  }
                  @Override public void adDisplayed(Ad c) {}
                  @Override public void adClicked(Ad c) {}
                  @Override public void adNotDisplayed(Ad c) {
                    runOnUiThread(() -> webView.evaluateJavascript("window.onNativeRewardedFallback && window.onNativeRewardedFallback('" + safe + "');", null));
                  }
                });
              }
              @Override public void onFailedToReceiveAd(Ad b) {
                runOnUiThread(() -> webView.evaluateJavascript("window.onNativeRewardedFallback && window.onNativeRewardedFallback('" + safe + "');", null));
              }
            });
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
