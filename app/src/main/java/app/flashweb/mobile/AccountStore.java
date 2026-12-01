package app.flashweb.mobile;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Mitahiry ny compte (laharana + mot de passe) ao anaty fitaovana, voafetra (AES). */
final class AccountStore {

    static final class Account {
        String id;
        String phone = "";
        String pass = "";
        String day = "";   // yyyy-MM-dd farany nidirana
        int count = 0;     // isan'ny fidirana tamin'io andro io
    }

    private static final String KEY = "list";
    private final SharedPreferences sp;
    private final List<Account> accounts = new ArrayList<>();

    AccountStore(Context ctx) {
        SharedPreferences p;
        try {
            MasterKey mk = new MasterKey.Builder(ctx)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            p = EncryptedSharedPreferences.create(
                    ctx, "flash_accounts", mk,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        } catch (Exception e) {
            p = ctx.getSharedPreferences("flash_accounts_fallback", Context.MODE_PRIVATE);
        }
        sp = p;
        load();
    }

    static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    private static String digits(String s) {
        return s == null ? "" : s.replaceAll("\\D", "");
    }

    /** Mitovy ny laharana na misy 0 / +261 / 261 aza eo alohany. */
    static boolean sameNumber(String a, String b) {
        String x = digits(a), y = digits(b);
        if (x.isEmpty() || y.isEmpty()) return false;
        if (x.length() >= 9 && y.length() >= 9) {
            return x.substring(x.length() - 9).equals(y.substring(y.length() - 9));
        }
        return x.equals(y);
    }

    synchronized List<Account> list() {
        return new ArrayList<>(accounts);
    }

    synchronized Account find(String phone) {
        for (Account a : accounts) {
            if (sameNumber(a.phone, phone)) return a;
        }
        return null;
    }

    synchronized int todayCount(Account a) {
        return today().equals(a.day) ? a.count : 0;
    }

    synchronized int increment(String id) {
        for (Account a : accounts) {
            if (a.id.equals(id)) {
                String t = today();
                if (!t.equals(a.day)) {
                    a.day = t;
                    a.count = 0;
                }
                a.count++;
                save();
                return a.count;
            }
        }
        return 0;
    }

    synchronized void upsert(Account acc) {
        if (acc.id == null) {
            acc.id = UUID.randomUUID().toString();
            accounts.add(acc);
        } else {
            boolean found = false;
            for (int i = 0; i < accounts.size(); i++) {
                if (accounts.get(i).id.equals(acc.id)) {
                    accounts.set(i, acc);
                    found = true;
                    break;
                }
            }
            if (!found) accounts.add(acc);
        }
        save();
    }

    synchronized void delete(String id) {
        for (int i = 0; i < accounts.size(); i++) {
            if (accounts.get(i).id.equals(id)) {
                accounts.remove(i);
                break;
            }
        }
        save();
    }

    private void save() {
        try {
            JSONArray arr = new JSONArray();
            for (Account a : accounts) {
                JSONObject o = new JSONObject();
                o.put("id", a.id);
                o.put("phone", a.phone);
                o.put("pass", a.pass);
                o.put("day", a.day);
                o.put("count", a.count);
                arr.put(o);
            }
            sp.edit().putString(KEY, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void load() {
        accounts.clear();
        try {
            String s = sp.getString(KEY, null);
            if (s == null) return;
            JSONArray arr = new JSONArray(s);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Account a = new Account();
                a.id = o.optString("id", UUID.randomUUID().toString());
                a.phone = o.optString("phone", "");
                a.pass = o.optString("pass", "");
                a.day = o.optString("day", "");
                a.count = o.optInt("count", 0);
                accounts.add(a);
            }
        } catch (Exception ignored) {
        }
    }
}
