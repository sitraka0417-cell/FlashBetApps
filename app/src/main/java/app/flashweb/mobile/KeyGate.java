package app.flashweb.mobile;

import android.content.Context;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Clé d'accès: ny lisitra (SHA-256) dia ao amin'ny app (assets/fb_keys.txt) ;
 * ny GitHub Issues no mitahiry hoe iza appareil no efa nampiasa ny clé iray.
 */
final class KeyGate {

    static final int OK = 0;
    static final int INVALID = 1;
    static final int USED_ELSEWHERE = 2;
    static final int NO_NETWORK = 3;
    static final int ERROR = 4;

    private KeyGate() {
    }

    private static List<String> hashes(Context ctx) {
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(ctx.getAssets().open("fb_keys.txt"), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim().toLowerCase(Locale.ROOT);
                if (line.length() == 64) out.add(line);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** false = tsy misy lisitra clé: tsy misy fanaraha-maso. */
    static boolean enabled(Context ctx) {
        return !hashes(ctx).isEmpty();
    }

    private static String sha256(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static String normalize(String s) {
        return s == null ? "" : s.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    /** Laharana clé (1..N) na 0 raha tsy marina. */
    static int keyId(Context ctx, String raw) {
        String n = normalize(raw);
        if (n.isEmpty()) return 0;
        String h = sha256(n);
        List<String> all = hashes(ctx);
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).equals(h)) return i + 1;
        }
        return 0;
    }

    static String deviceHash(Context ctx) {
        String id = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ANDROID_ID);
        return sha256(id + "|" + ctx.getPackageName()).substring(0, 16);
    }

    private static String http(String method, String url, String body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setRequestMethod(method);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("User-Agent", "FlashBetApp");
            c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            if (!BuildConfig.GH_TOKEN.isEmpty()) {
                c.setRequestProperty("Authorization", "Bearer " + BuildConfig.GH_TOKEN);
            }
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream os = c.getOutputStream()) {
                    os.write(body.getBytes("UTF-8"));
                }
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String text = "";
            if (in != null) {
                try (InputStream is = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
                    text = out.toString("UTF-8");
                }
            }
            if (code >= 400) throw new IOException("HTTP " + code + " " + text);
            return text;
        } finally {
            c.disconnect();
        }
    }

    /** Mombamomba ny appareil (tsy misy angona manokana) ho an'ny AdminFlashBet. */
    private static String deviceInfo() {
        String model = (Build.MANUFACTURER == null ? "" : Build.MANUFACTURER) + " " + (Build.MODEL == null ? "" : Build.MODEL);
        return "Modèle: " + model.trim()
                + "\nAndroid: " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")"
                + "\nApp: " + BuildConfig.VERSION_NAME;
    }

    private static String prefix(int keyId) {
        return String.format(Locale.US, "KEY-%03d DEV-", keyId);
    }

    /** Appareil nandray voalohany ny clé (issue laharana kely indrindra) na null. */
    private static String firstOwner(int keyId) throws Exception {
        String pre = prefix(keyId);
        int best = Integer.MAX_VALUE;
        String owner = null;
        for (int page = 1; page <= 5; page++) {
            String json = http("GET", "https://api.github.com/repos/" + BuildConfig.GH_REPO
                    + "/issues?state=all&per_page=100&page=" + page, null);
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String t = o.optString("title", "");
                if (t.startsWith(pre)) {
                    int n = o.optInt("number", Integer.MAX_VALUE);
                    if (n < best) {
                        best = n;
                        owner = t.substring(pre.length()).trim();
                    }
                }
            }
            if (arr.length() < 100) break;
        }
        return owner;
    }

    /** Manamarina ary mamono ny clé amin'ity appareil ity (mila internet). */
    static int activate(Context ctx, String raw) {
        int id = keyId(ctx, raw);
        if (id <= 0) return INVALID;
        if (BuildConfig.GH_TOKEN.isEmpty()) return OK; // tsy misy rejistra GitHub: fanaraha-maso eo an-toerana fotsiny
        String dev = deviceHash(ctx);
        try {
            String owner = firstOwner(id);
            if (owner == null) {
                JSONObject body = new JSONObject();
                body.put("title", prefix(id) + dev);
                body.put("body", deviceInfo());
                http("POST", "https://api.github.com/repos/" + BuildConfig.GH_REPO + "/issues", body.toString());
                owner = firstOwner(id); // averina jerena raha nisy appareil hafa nanao miaraka
            }
            if (owner != null && !owner.equals(dev)) return USED_ELSEWHERE;
            return OK;
        } catch (UnknownHostException | SocketTimeoutException | ConnectException e) {
            return NO_NETWORK;
        } catch (Exception e) {
            return ERROR;
        }
    }
}
