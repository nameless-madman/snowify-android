package cc.snowify.app;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.io.FileWriter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lets the user sign in to Google/YouTube inside a WebView, then exports the
 * session cookies in Netscape format so yt-dlp can use them (--cookies).
 * This is the supported way to get past "Sign in to confirm you're not a bot".
 *
 * Tip: use a secondary Google account; heavy automated use of an account can be flagged.
 */
public class YtLoginActivity extends Activity {

    static final String COOKIE_FILE = "ytdlp-cookies.txt";
    private static final String START_URL =
        "https://accounts.google.com/ServiceLogin?service=youtube&hl=en"
        + "&continue=https%3A%2F%2Fwww.youtube.com%2F";
    // Google refuses sign-in inside a WebView UA ("; wv"), so present a normal Chrome UA.
    private static final String CHROME_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
        + "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";

    private WebView webView;

    static File cookieFile(android.content.Context ctx) {
        return new File(ctx.getFilesDir(), COOKIE_FILE);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        webView = new WebView(this);
        root.addView(webView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button done = new Button(this);
        done.setText("Готово — я вошёл в YouTube");
        done.setAllCaps(false);
        done.setGravity(Gravity.CENTER);
        done.setOnClickListener(v -> exportCookiesAndFinish());
        root.addView(done, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setUserAgentString(CHROME_UA);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(webView, true);
        webView.setWebViewClient(new WebViewClient());
        webView.loadUrl(START_URL);
    }

    private void exportCookiesAndFinish() {
        CookieManager cm = CookieManager.getInstance();
        cm.flush();

        // domain -> (name -> value)
        Map<String, Map<String, String>> byDomain = new LinkedHashMap<>();
        collect(cm, "https://www.youtube.com", ".youtube.com", byDomain);
        collect(cm, "https://music.youtube.com", ".youtube.com", byDomain);
        collect(cm, "https://accounts.google.com", ".google.com", byDomain);
        collect(cm, "https://www.google.com", ".google.com", byDomain);

        Map<String, String> yt = byDomain.get(".youtube.com");
        boolean signedIn = yt != null && (yt.containsKey("SAPISID") || yt.containsKey("__Secure-3PSID"));
        if (!signedIn) {
            Toast.makeText(this, "Вход не выполнен — войдите в аккаунт и нажмите ещё раз",
                Toast.LENGTH_LONG).show();
            return;
        }

        long expiry = System.currentTimeMillis() / 1000L + 180L * 24 * 3600;
        try (FileWriter w = new FileWriter(cookieFile(this), false)) {
            w.write("# Netscape HTTP Cookie File\n");
            for (Map.Entry<String, Map<String, String>> d : byDomain.entrySet()) {
                for (Map.Entry<String, String> c : d.getValue().entrySet()) {
                    w.write(d.getKey() + "\tTRUE\t/\tTRUE\t" + expiry + "\t"
                        + c.getKey() + "\t" + c.getValue() + "\n");
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось сохранить cookies: " + e.getMessage(),
                Toast.LENGTH_LONG).show();
            return;
        }
        setResult(RESULT_OK);
        finish();
    }

    private static void collect(CookieManager cm, String url, String domain,
                                Map<String, Map<String, String>> out) {
        String raw = cm.getCookie(url);
        if (raw == null || raw.isEmpty()) return;
        Map<String, String> m = out.get(domain);
        if (m == null) { m = new LinkedHashMap<>(); out.put(domain, m); }
        for (String part : raw.split(";")) {
            String p = part.trim();
            int eq = p.indexOf('=');
            if (eq <= 0) continue;
            m.put(p.substring(0, eq), p.substring(eq + 1));
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) { webView.destroy(); webView = null; }
        super.onDestroy();
    }
}
