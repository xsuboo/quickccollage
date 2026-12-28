package com.xsuboo.xcollage;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.OutputStream;

/** Shows the XCollage web page full screen and saves pictures to the phone's gallery. */
public class MainActivity extends Activity {
    private static final int PICK = 1;
    private WebView web;
    private String home;
    private ValueCallback<Uri[]> waiting;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        home = getString(R.string.home);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        web.addJavascriptInterface(new Saver(), "AndroidApp");
        web.setWebViewClient(new Pages());
        web.setWebChromeClient(new Picker());
        setContentView(web);
        web.loadUrl(home);
    }

    private class Pages extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            // Only the app's own page may run here, because it can write to the gallery.
            // Links to other sites open in the phone's browser.
            Uri to = r.getUrl();
            if (to.toString().startsWith(home)) return false;
            if (r.hasGesture() && "https".equals(to.getScheme())) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, to));
                } catch (RuntimeException e) {
                    // No browser on this phone.
                }
            }
            return true;
        }

        @Override
        public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (!r.isForMainFrame()) return;
            String page = "<meta name=viewport content='width=device-width'><body style='background:#000;color:#fff;"
                    + "font:17px/1.9 sans-serif;text-align:center;padding:40vh 24px'>"
                    + "အင်တာနက်ဖွင့်ပြီး ပြန်စမ်းပါ<p><a style='color:#ffd11a' href='" + home + "'>ပြန်စမ်းရန်</a>";
            v.loadDataWithBaseURL(null, page, "text/html", "UTF-8", null);
        }
    }

    private class Picker extends WebChromeClient {
        @Override
        public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> result, FileChooserParams p) {
            if (waiting != null) waiting.onReceiveValue(null);
            waiting = result;
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
            try {
                startActivityForResult(i, PICK);
            } catch (RuntimeException e) {
                waiting = null;
                return false;
            }
            return true;
        }
    }

    @Override
    protected void onActivityResult(int request, int code, Intent data) {
        super.onActivityResult(request, code, data);
        if (request != PICK || waiting == null) return;
        Uri[] picked = null;
        if (code == RESULT_OK && data != null) {
            ClipData many = data.getClipData();
            if (many != null) {
                picked = new Uri[many.getItemCount()];
                for (int i = 0; i < picked.length; i++) picked[i] = many.getItemAt(i).getUri();
            } else if (data.getData() != null) {
                picked = new Uri[] {data.getData()};
            }
        }
        waiting.onReceiveValue(picked);
        waiting = null;
    }

    private class Saver {
        @JavascriptInterface
        public boolean save(String base64, String name, String type) {
            ContentResolver files = getContentResolver();
            Uri item = null;
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, type);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/XCollage");
                item = files.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (item == null) return false;
                try (OutputStream out = files.openOutputStream(item)) {
                    out.write(bytes);
                }
                return true;
            } catch (Exception e) {
                if (item != null) files.delete(item, null, null);
                return false;
            }
        }
    }
}
