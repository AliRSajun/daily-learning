package app.dailylearning;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.Map;

/** Shows the bundled page. Files are served from inside the app under a private https address, so saved progress works normally. */
public class MainActivity extends Activity {
    private static final String BASE = "https://appassets.androidplatform.net/";
    private WebView web;
    private int restarts;
    private long lastCheck;
    private PageStore pages;
    private volatile byte[] page;
    private volatile boolean ready;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        byte[] builtIn;
        try (InputStream in = getAssets().open("index.html")) {
            builtIn = PageStore.all(in);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        pages = new PageStore(getFilesDir(), builtIn);
        showPage();
    }

    private void showPage() {
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.page));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        // Follow the phone's font size up to 125%; the page's own text is already large.
        web.getSettings().setTextZoom(Math.round(100 * Math.min(1.25f, Math.max(1f, getResources().getConfiguration().fontScale))));
        web.addJavascriptInterface(new Phone(), "Phone");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String url = r.getUrl().toString();
                String path = r.getUrl().getPath();
                if (!url.startsWith(BASE) || path == null) return empty();
                if (path.equals("/")) {
                    Map<String, String> headers = Collections.singletonMap("Cache-Control", "no-store");
                    return new WebResourceResponse("text/html", "utf-8", 200, "OK", headers, new ByteArrayInputStream(page));
                }
                String name = path.substring(1);
                try {
                    return new WebResourceResponse(type(name), "utf-8", getAssets().open(name));
                } catch (IOException e) {
                    return empty();
                }
            }
            /** By now the page has run and called ready(). If it has not, a bad update is dropped and the last good page returns. */
            @Override public void onPageFinished(WebView v, String url) {
                if (v == web && !ready && pages.failed()) load();
            }
            /** Phones short of memory can stop the page. Show it again instead of closing the app. */
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                ((ViewGroup) v.getParent()).removeView(v);
                v.destroy();
                if (!ready) pages.failed();
                if (++restarts > 3) finish(); else showPage();
                return true;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return !r.getUrl().toString().startsWith(BASE);
            }
        });
        setContentView(web);
        load();
    }

    /** Checks for a newer page at most once an hour. It is shown the next time the person is on the home screen. */
    private void checkForUpdate() {
        long now = SystemClock.elapsedRealtime();
        if (BuildConfig.PAGE_URL.isEmpty() || (lastCheck != 0 && now - lastCheck < 3_600_000)) return;
        lastCheck = now;
        new Thread(() -> pages.update(BuildConfig.PAGE_URL)).start();
    }

    @Override protected void onStart() {
        super.onStart();
        if (ready && pages.hasNewer())
            web.evaluateJavascript("window.phoneIdle ? phoneIdle() : false", idle -> { if ("true".equals(idle)) load(); });
        checkForUpdate();
    }

    private void load() {
        ready = false;
        page = pages.choose();
        web.loadUrl(BASE);
    }

    private static WebResourceResponse empty() {
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not found", null, new ByteArrayInputStream(new byte[0]));
    }

    private static String type(String n) {
        return n.endsWith(".woff2") ? "font/woff2" : "text/plain";
    }

    /** Back returns to the home screen first, and leaves the app only from there. */
    @Override public void onBackPressed() {
        web.evaluateJavascript("window.phoneBack ? phoneBack() : false", went -> { if (!"true".equals(went)) finish(); });
    }

    @Override protected void onPause() { web.onPause(); super.onPause(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); }
    /** The page is taken off the screen before it is shut down, as WebView asks. It is already off if it stopped too many times. */
    @Override protected void onDestroy() {
        ViewGroup parent = (ViewGroup) web.getParent();
        if (parent != null) parent.removeView(web);
        web.destroy();
        super.onDestroy();
    }

    private class Phone {
        @JavascriptInterface public void ready() {
            ready = true;
            pages.started();
        }

        @JavascriptInterface public void share(String text) {
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
            runOnUiThread(() -> startActivity(Intent.createChooser(send, "Send to family")));
        }
    }
}
