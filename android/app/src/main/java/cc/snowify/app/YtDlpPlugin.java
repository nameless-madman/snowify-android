package cc.snowify.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import androidx.activity.result.ActivityResult;
import android.app.Activity;
import android.content.Intent;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import org.json.JSONObject;

import java.io.File;
import java.lang.reflect.Method;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Android analogue of the yt-dlp binary used by the desktop (Electron) build.
 *
 * Uses the youtubedl-android library (embedded Python + yt-dlp). yt-dlp is
 * self-updated from GitHub at runtime, because YouTube breaks extractors
 * every few weeks and a yt-dlp frozen inside the APK goes stale quickly.
 *
 * JS API (Capacitor plugin "YtDlp"):
 *   resolve({ videoId, format })  -> { url, userAgent, ext, abr, height, client }
 *   update()                      -> { updated }
 */
@CapacitorPlugin(name = "YtDlp")
public class YtDlpPlugin extends Plugin {

    private static final String TAG = "YtDlp";
    private static final String PREFS = "ytdlp";
    private static final String KEY_LAST_UPDATE = "last_update_ms";
    private static final long UPDATE_INTERVAL_MS = 12L * 60 * 60 * 1000;

    /**
     * extractor-args tried in order. First attempt = yt-dlp defaults (it picks
     * its own best clients). The rest force specific clients that work without
     * a JS runtime / PO token.
     */
    private static final String[][] ATTEMPTS = {
        { "default", null },
        { "android_vr", "youtube:player_client=android_vr" },
        { "mweb", "youtube:player_client=mweb" },
        { "tv", "youtube:player_client=tv" },
    };

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Object initLock = new Object();
    private boolean initialised = false;

    // ─── init / update ───────────────────────────────────────────────────

    private void ensureInit() throws Exception {
        synchronized (initLock) {
            if (initialised) return;
            Context ctx = getContext().getApplicationContext();
            YoutubeDL.getInstance().init(ctx);
            initialised = true;
            Log.i(TAG, "yt-dlp initialised");
            maybeUpdate(ctx, false);
        }
    }

    /** Updates yt-dlp from GitHub (stable channel). Reflection keeps this independent of library version. */
    private boolean maybeUpdate(Context ctx, boolean force) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long last = prefs.getLong(KEY_LAST_UPDATE, 0);
        long now = System.currentTimeMillis();
        if (!force && now - last < UPDATE_INTERVAL_MS) return false;
        try {
            YoutubeDL yt = YoutubeDL.getInstance();
            Method target = null;
            for (Method m : yt.getClass().getMethods()) {
                if (m.getName().equals("updateYoutubeDL")) {
                    if (target == null || m.getParameterTypes().length > target.getParameterTypes().length) target = m;
                }
            }
            if (target == null) return false;
            Class<?>[] types = target.getParameterTypes();
            Object[] args = new Object[types.length];
            args[0] = ctx;
            for (int i = 1; i < types.length; i++) {
                args[i] = types[i].isPrimitive() ? defaultFor(types[i]) : defaultChannel(types[i]);
            }
            Object status = target.invoke(yt, args);
            Log.i(TAG, "yt-dlp update status: " + status);
            prefs.edit().putLong(KEY_LAST_UPDATE, now).apply();
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "yt-dlp update failed (using bundled version)", t);
            return false;
        }
    }

    private static Object defaultChannel(Class<?> type) {
        try {
            for (String name : new String[] { "_STABLE", "STABLE" }) {
                try {
                    java.lang.reflect.Field f = type.getField(name);
                    return f.get(null);
                } catch (NoSuchFieldException ignored) { }
            }
            // Kotlin object: UpdateChannel.STABLE.INSTANCE
            for (Class<?> inner : type.getClasses()) {
                if (inner.getSimpleName().equals("STABLE")) return inner.getField("INSTANCE").get(null);
            }
        } catch (Throwable ignored) { }
        return null;
    }

    // ─── execute (reflection: survives signature changes between versions) ─

    private YoutubeDLResponse execute(YoutubeDLRequest request) throws Exception {
        YoutubeDL yt = YoutubeDL.getInstance();
        Method target = null;
        for (Method m : yt.getClass().getMethods()) {
            if (!m.getName().equals("execute")) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 0 || p[0] != YoutubeDLRequest.class) continue;
            if (target == null || p.length > target.getParameterTypes().length) target = m;
        }
        if (target == null) throw new IllegalStateException("YoutubeDL.execute not found");
        Class<?>[] ptypes = target.getParameterTypes();
        Object[] args = new Object[ptypes.length];
        args[0] = request;
        for (int i = 1; i < ptypes.length; i++) args[i] = defaultFor(ptypes[i]);
        Log.d(TAG, "execute signature: " + target);
        try {
            return (YoutubeDLResponse) target.invoke(yt, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable c = e.getCause();
            if (c instanceof Exception) throw (Exception) c;
            throw e;
        }
    }

    /** Neutral default for a reflected parameter: false/0 for primitives, null for objects. */
    private static Object defaultFor(Class<?> t) {
        if (!t.isPrimitive()) return null;
        if (t == boolean.class) return Boolean.FALSE;
        if (t == char.class) return (char) 0;
        if (t == byte.class) return (byte) 0;
        if (t == short.class) return (short) 0;
        if (t == int.class) return 0;
        if (t == long.class) return 0L;
        if (t == float.class) return 0f;
        if (t == double.class) return 0d;
        return null;
    }

    // ─── Plugin methods ──────────────────────────────────────────────────

    @PluginMethod
    public void update(PluginCall call) {
        executor.execute(() -> {
            try {
                ensureInit();
                boolean ok = maybeUpdate(getContext().getApplicationContext(), true);
                JSObject r = new JSObject();
                r.put("updated", ok);
                call.resolve(r);
            } catch (Throwable t) {
                call.reject("yt-dlp update failed: " + t.getMessage());
            }
        });
    }

    @PluginMethod
    public void loginYouTube(PluginCall call) {
        Intent intent = new Intent(getContext(), YtLoginActivity.class);
        startActivityForResult(call, intent, "onLoginResult");
    }

    @ActivityCallback
    private void onLoginResult(PluginCall call, ActivityResult result) {
        JSObject r = new JSObject();
        r.put("loggedIn", result != null && result.getResultCode() == Activity.RESULT_OK
            && YtLoginActivity.cookieFile(getContext()).exists());
        call.resolve(r);
    }

    @PluginMethod
    public void cookieStatus(PluginCall call) {
        JSObject r = new JSObject();
        r.put("hasCookies", YtLoginActivity.cookieFile(getContext()).exists());
        call.resolve(r);
    }

    @PluginMethod
    public void clearCookies(PluginCall call) {
        YtLoginActivity.cookieFile(getContext()).delete();
        android.webkit.CookieManager.getInstance().removeAllCookies(null);
        call.resolve();
    }

    @PluginMethod
    public void resolve(PluginCall call) {
        final String videoId = call.getString("videoId");
        final String format = call.getString("format", "bestaudio[ext=m4a]/bestaudio/best");
        if (videoId == null || videoId.isEmpty()) {
            call.reject("videoId is required");
            return;
        }
        executor.execute(() -> {
            try {
                ensureInit();
                JSObject result = resolveBlocking(videoId, format);
                call.resolve(result);
            } catch (Throwable t) {
                Log.e(TAG, "resolve failed", t);
                call.reject(t.getMessage() != null ? t.getMessage() : t.toString());
            }
        });
    }

    private JSObject resolveBlocking(String videoId, String format) throws Exception {
        File cacheDir = new File(getContext().getCacheDir(), "ytdlp-cache");
        //noinspection ResultOfMethodCallIgnored
        cacheDir.mkdirs();

        File cookies = YtLoginActivity.cookieFile(getContext());
        boolean haveCookies = cookies.exists();
        StringBuilder diag = new StringBuilder();
        boolean updatedAfterFailure = false;

        for (int round = 0; round < 2; round++) {
            // With cookies, try authenticated attempts first (this is what beats the bot check),
            // then anonymous clients that do not need cookies.
            for (int pass = 0; pass < (haveCookies ? 2 : 1); pass++) {
                boolean useCookies = haveCookies && pass == 0;
                for (String[] attempt : ATTEMPTS) {
                    String label = attempt[0] + (useCookies ? "+cookies" : "");
                    String extractorArgs = attempt[1];
                    try {
                        YoutubeDLRequest req = new YoutubeDLRequest("https://www.youtube.com/watch?v=" + videoId);
                        req.addOption("--dump-json");
                        req.addOption("--no-playlist");
                        req.addOption("--no-warnings");
                        req.addOption("--no-check-certificates");
                        req.addOption("--socket-timeout", "15");
                        req.addOption("--cache-dir", cacheDir.getAbsolutePath());
                        req.addOption("-f", format);
                        if (useCookies) req.addOption("--cookies", cookies.getAbsolutePath());
                        if (extractorArgs != null) req.addOption("--extractor-args", extractorArgs);

                        YoutubeDLResponse resp = execute(req);
                        JSONObject json = parseLastJson(resp.getOut());
                        if (json == null) throw new IllegalStateException("empty yt-dlp output");

                        String url = json.optString("url", "");
                        if (url.isEmpty()) throw new IllegalStateException("yt-dlp returned no url");

                        String ua = null;
                        JSONObject headers = json.optJSONObject("http_headers");
                        if (headers != null) ua = headers.optString("User-Agent", null);
                        if (ua != null && !ua.isEmpty()) MainActivity.streamUserAgent = ua;

                        JSObject out = new JSObject();
                        out.put("url", url);
                        out.put("userAgent", ua);
                        out.put("ext", json.optString("ext", ""));
                        out.put("abr", json.optDouble("abr", 0));
                        out.put("height", json.optInt("height", 0));
                        out.put("client", label);
                        Log.i(TAG, "resolved " + videoId + " via " + label);
                        return out;
                    } catch (Throwable t) {
                        String msg = t.getMessage() != null ? t.getMessage() : t.toString();
                        Log.w(TAG, "attempt " + label + " failed: " + msg);
                        String shortMsg = msg.replaceAll("\\s+", " ");
                        if (shortMsg.length() > 160) shortMsg = shortMsg.substring(0, 160);
                        diag.append("[").append(label).append("] ").append(shortMsg).append(" | ");
                    }
                }
            }
            // Every client failed: yt-dlp itself may be outdated. Force an update once and retry.
            if (!updatedAfterFailure) {
                updatedAfterFailure = true;
                if (!maybeUpdate(getContext().getApplicationContext(), true)) break;
            } else {
                break;
            }
        }
        throw new Exception("yt-dlp (cookies=" + haveCookies + ", ver=" + ytDlpVersion() + "): " + diag);
    }

    private String ytDlpVersion() {
        try {
            Object v = YoutubeDL.getInstance().getClass().getMethod("version", Context.class)
                .invoke(YoutubeDL.getInstance(), getContext().getApplicationContext());
            return String.valueOf(v);
        } catch (Throwable t) {
            return "?";
        }
    }

    private static JSONObject parseLastJson(String out) {
        if (out == null) return null;
        String[] lines = out.split("\n");
        for (int i = lines.length - 1; i >= 0; i--) {
            String line = lines[i].trim();
            if (line.startsWith("{")) {
                try { return new JSONObject(line); } catch (Exception ignored) { }
            }
        }
        return null;
    }
}
