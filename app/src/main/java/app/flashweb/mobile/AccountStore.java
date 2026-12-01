package app.flashweb.mobile;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Mitahiry ny compte (laharana + mot de passe) sy ny retrait ao anaty fitaovana, voafetra (AES). */
final class AccountStore {

    static final class Account {
        String id;
        String phone = "";
        String pass = "";
        String day = "";   // yyyy-MM-dd farany nidirana
        int count = 0;     // isan'ny fidirana tamin'io andro io
    }

    static final class Withdrawal {
        long ts;
        String day = "";
        long amount;
        String accId = "";
        String phone = "";
    }

    private static final String KEY = "list";
    private static final String KEY_WD = "wd";
    private static final String KEY_ACTIVE = "active";
    private final SharedPreferences sp;
    private final List<Account> accounts = new ArrayList<>();
    private final List<Withdrawal> withdrawals = new ArrayList<>();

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
        loadWd();
    }

    static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    static String formatAr(long v) {
        DecimalFormatSymbols s = new DecimalFormatSymbols(Locale.US);
        s.setGroupingSeparator('\u00A0');
        return new DecimalFormat("#,##0", s).format(v) + " Ar";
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

    synchronized Account findById(String id) {
        if (id == null) return null;
        for (Account a : accounts) {
            if (a.id.equals(id)) return a;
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

    /** Mamafa ny compte fotsiny ; ijanona ao amin'ny tatitra ny retrait efa vita taminy. */
    synchronized void delete(String id) {
        for (int i = 0; i < accounts.size(); i++) {
            if (accounts.get(i).id.equals(id)) {
                accounts.remove(i);
                break;
            }
        }
        if (id.equals(getActiveId())) setActiveId(null);
        save();
    }

    // ----------------------------------------------------- Compte miasa (farany niditra)

    synchronized String getActiveId() {
        return sp.getString(KEY_ACTIVE, null);
    }

    synchronized void setActiveId(String id) {
        SharedPreferences.Editor e = sp.edit();
        if (id == null) e.remove(KEY_ACTIVE);
        else e.putString(KEY_ACTIVE, id);
        e.apply();
    }

    // ---------------------------------------------------------------- Retrait

    synchronized void addWithdrawal(Account a, long amount) {
        Withdrawal w = new Withdrawal();
        w.ts = System.currentTimeMillis();
        w.day = today();
        w.amount = amount;
        w.accId = a != null ? a.id : "";
        w.phone = a != null ? a.phone : "?";
        withdrawals.add(w);
        saveWd();
    }

    /** accId = null => totale rehetra androany. */
    synchronized long todayTotal(String accId) {
        String t = today();
        long sum = 0;
        for (Withdrawal w : withdrawals) {
            if (!t.equals(w.day)) continue;
            if (accId == null || accId.equals(w.accId)) sum += w.amount;
        }
        return sum;
    }

    synchronized List<Withdrawal> withdrawals() {
        return new ArrayList<>(withdrawals);
    }

    // ----------------------------------------------------------------- Save/Load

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

    private void saveWd() {
        try {
            JSONArray arr = new JSONArray();
            for (Withdrawal w : withdrawals) {
                JSONObject o = new JSONObject();
                o.put("ts", w.ts);
                o.put("day", w.day);
                o.put("amount", w.amount);
                o.put("accId", w.accId);
                o.put("phone", w.phone);
                arr.put(o);
            }
            sp.edit().putString(KEY_WD, arr.toString()).apply();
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

    private void loadWd() {
        withdrawals.clear();
        try {
            String s = sp.getString(KEY_WD, null);
            if (s == null) return;
            JSONArray arr = new JSONArray(s);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Withdrawal w = new Withdrawal();
                w.ts = o.optLong("ts", 0L);
                w.day = o.optString("day", "");
                w.amount = o.optLong("amount", 0L);
                w.accId = o.optString("accId", "");
                w.phone = o.optString("phone", "");
                withdrawals.add(w);
            }
        } catch (Exception ignored) {
        }
    }
}
