package sg.trackplan.test;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

// Opens the Track & Plan page from GitHub Pages. Everything the tester enters stays in this app's storage on the phone.
public class MainActivity extends Activity {
    static final String URL = "https://benjaminchuash-coder.github.io/track-plan/";
    static final int SAVE = 1, OPEN = 2;
    static final String OFFLINE = "<html><body style='font:18px sans-serif;padding:24px'><h2>No connection</h2>"
        + "<p>Connect to the internet once to set up Track &amp; Plan. After that it also works offline.</p>"
        + "<p><a href='" + URL + "'>Try again</a></p></body></html>";
    WebView web;
    ValueCallback<Uri[]> pick;
    String pending;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUserAgentString(s.getUserAgentString() + " TrackPlanAndroid/1");
        web.addJavascriptInterface(new Bridge(), "TPAndroid");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (u.toString().startsWith(URL)) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
                return true;
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) v.loadDataWithBaseURL(null, OFFLINE, "text/html", "utf-8", null);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (pick != null) pick.onReceiveValue(null);
                pick = cb;
                try { startActivityForResult(p.createIntent(), OPEN); } catch (Exception e) { pick = null; return false; }
                return true;
            }
        });
        if (state != null) web.restoreState(state); else web.loadUrl(URL);
    }

    // Called by the page: "Save backup file" opens Android's save dialog.
    class Bridge {
        @JavascriptInterface public void saveFile(String name, String data) {
            pending = data;
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/json");
                i.putExtra(Intent.EXTRA_TITLE, name);
                try { startActivityForResult(i, SAVE); } catch (Exception e) { pending = null; done(false); }
            });
        }
    }

    void done(boolean ok) { web.post(() -> web.evaluateJavascript("window.tpSaved&&window.tpSaved(" + ok + ")", null)); }

    @Override protected void onActivityResult(int req, int res, Intent d) {
        super.onActivityResult(req, res, d);
        if (req == OPEN) {
            if (pick != null) { pick.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, d)); pick = null; }
        } else if (req == SAVE) {
            boolean ok = false;
            if (res == RESULT_OK && d != null && d.getData() != null && pending != null) {
                try (OutputStream o = getContentResolver().openOutputStream(d.getData())) {
                    o.write(pending.getBytes(StandardCharsets.UTF_8));
                    ok = true;
                } catch (Exception e) { }
            }
            pending = null;
            done(ok);
        }
    }

    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }
    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); web.saveState(out); }
}
