package sg.trackplan.test;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.provider.MediaStore;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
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
    File photo;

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
                try { startActivityForResult(chooser(p), OPEN); } catch (Exception e) { pick = null; return false; }
                return true;
            }
        });
        if (state != null) web.restoreState(state); else web.loadUrl(URL);
    }

    // Android's own picker filters by file type, and a page's ".json" or ".csv" can hide every file.
    // So: file extensions mean any file; image types also offer the camera.
    Intent chooser(WebChromeClient.FileChooserParams p) {
        List<String> mimes = new ArrayList<>();
        boolean ext = false;
        for (String a : p.getAcceptTypes()) for (String t : a.split(",")) {
            t = t.trim().toLowerCase();
            if (t.isEmpty()) continue;
            if (t.startsWith(".")) ext = true; else mimes.add(t);
        }
        boolean img = !mimes.isEmpty() && !ext;
        for (String m : mimes) if (!m.startsWith("image/")) img = false;
        Intent get = new Intent(Intent.ACTION_GET_CONTENT);
        get.addCategory(Intent.CATEGORY_OPENABLE);
        if (ext || mimes.isEmpty()) get.setType("*/*");
        else if (mimes.size() == 1) get.setType(mimes.get(0));
        else { get.setType("*/*"); get.putExtra(Intent.EXTRA_MIME_TYPES, mimes.toArray(new String[0])); }
        if (p.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) get.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        Intent ch = Intent.createChooser(get, img ? "Take or choose a photo" : "Choose a file");
        photo = null;
        if (img) {
            File d = PhotoProvider.dir(this);
            File[] old = d.listFiles();
            if (old != null) for (File f : old) f.delete();
            photo = new File(d, "receipt-" + System.currentTimeMillis() + ".jpg");
            Uri u = PhotoProvider.uriFor(photo);
            Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            cam.putExtra(MediaStore.EXTRA_OUTPUT, u);
            cam.setClipData(ClipData.newRawUri("", u));
            cam.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ch.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[] { cam });
        }
        return ch;
    }

    Uri[] picked(int res, Intent d) {
        if (res != RESULT_OK) return null;
        if (d != null && d.getClipData() != null) {
            ClipData c = d.getClipData();
            Uri[] r = new Uri[c.getItemCount()];
            for (int i = 0; i < r.length; i++) r[i] = c.getItemAt(i).getUri();
            if (r.length > 0 && r[0] != null && !r[0].toString().startsWith("content://" + PhotoProvider.AUTH)) return r;
        }
        if (d != null && d.getData() != null) return new Uri[] { d.getData() };
        if (photo != null && photo.length() > 0) return new Uri[] { PhotoProvider.uriFor(photo) };
        return null;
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
            if (pick != null) { pick.onReceiveValue(picked(res, d)); pick = null; }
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
