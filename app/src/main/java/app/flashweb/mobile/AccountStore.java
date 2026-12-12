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
import java.util.Collections;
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
        int grp = 0;       // lisitra: 0 = 1,2,3  ; 1 = 1',2',3'  ; 2 = 1",2",3" ; 3+ = nampiana
        String name = "";  // anarana (tsy tsy maintsy)
        int color = 0;     // loko hanamarihana: 0 = par défaut, 1..8 = loko (jereo AccountsUi.PALETTE)
    }

    static final class Withdrawal {
        long ts;
        String day = "";
        long amount;
        String accId = "";
        String phone = "";
        String code = "";  // code transaction (ohatra 2311999829)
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
        } catch (Throwable e) {
            p = ctx.getSharedPreferences("flash_accounts_fallback", Context.MODE_PRIVATE);
        }
        sp = p;
        loadGroups();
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


    // ------------------------------------------------- Lisitra (sokajy) sy laharana

    /** Endrika (suffixe) isaky ny lisitra: "" = 1,2,3 ; "'" = 1',2',3' ; "\"" ; ary ireo nampiana ("#", "*"...). */
    private final List<String> suffixes = new ArrayList<>();

    int groupCount() {
        return suffixes.size();
    }

    String suffix(int g) {
        return (g >= 0 && g < suffixes.size()) ? suffixes.get(g) : "";
    }

    String sample(int g) {
        String s = suffix(g);
        return "1" + s + " 2" + s + " 3" + s;
    }

    String label(int grp, int n) {
        return n + suffix(grp);
    }

    private static String norm(String s) {
        return s.replace("\u2019\u2019", "\"").replace("''", "\"").replace("\u201D", "\"")
                .replace("\u2033", "\"").replace("\u2019", "'").replace("\u2032", "'");
    }

    /** raw = "1#" na "#" ... ; -1 = tsy mety ; -2 = efa misy ; hafa = index vaovao. */
    synchronized int addGroup(String raw) {
        String t = raw == null ? "" : raw.trim();
        int i = 0;
        while (i < t.length() && Character.isDigit(t.charAt(i))) i++;
        String sfx = t.substring(i).trim();
        if (sfx.isEmpty() || sfx.length() > 4) return -1;
        for (int k = 0; k < sfx.length(); k++) {
            char c = sfx.charAt(k);
            if (Character.isDigit(c) || Character.isWhitespace(c)) return -1;
        }
        String key = norm(sfx);
        for (String e : suffixes) {
            if (norm(e).equals(key)) return -2;
        }
        suffixes.add(sfx);
        saveGroups();
        return suffixes.size() - 1;
    }

    /** Mamafa ny lisitra nampiana farany raha foana. */
    synchronized boolean removeLastGroup() {
        int g = suffixes.size() - 1;
        if (g < 3 || !listGroup(g).isEmpty()) return false;
        suffixes.remove(g);
        saveGroups();
        return true;
    }

    private void saveGroups() {
        try {
            JSONArray arr = new JSONArray();
            for (String e : suffixes) arr.put(e);
            sp.edit().putString("gsuf", arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void loadGroups() {
        suffixes.clear();
        try {
            String s = sp.getString("gsuf", null);
            if (s != null) {
                JSONArray arr = new JSONArray(s);
                for (int i = 0; i < arr.length(); i++) suffixes.add(arr.getString(i));
            }
        } catch (Exception ignored) {
        }
        if (suffixes.size() < 3) {
            suffixes.clear();
            suffixes.add("");
            suffixes.add("'");
            suffixes.add("\"");
        }
    }

    // ---------------------------------------------------------- Clé d'accès

    synchronized boolean isActivated(String devHash) {
        return sp.getInt("actkey", 0) > 0 && devHash.equals(sp.getString("actdev", null));
    }

    synchronized void setActivated(int keyId, String devHash) {
        sp.edit().putInt("actkey", keyId).putString("actdev", devHash).apply();
    }

    /** 9 chiffre farany: fototra hitadiavana laharana mitovy. */
    static String normKey(String s) {
        String d = digits(s);
        return d.length() > 9 ? d.substring(d.length() - 9) : d;
    }

    private int idx(Account a) {
        if (a == null || a.id == null) return -1;
        for (int i = 0; i < accounts.size(); i++) {
            if (a.id.equals(accounts.get(i).id)) return i;
        }
        return -1;
    }

    synchronized List<Account> listGroup(int g) {
        List<Account> out = new ArrayList<>();
        for (Account a : accounts) {
            if (a.grp == g) out.add(a);
        }
        return out;
    }

    synchronized int indexInGroup(Account a) {
        int n = 0;
        for (Account x : accounts) {
            if (x.grp == a.grp) n++;
            if (x.id != null && x.id.equals(a.id)) return n;
        }
        return 0;
    }

    synchronized String labelOf(Account a) {
        return label(a.grp, indexInGroup(a));
    }

    /** "2", "3'", "1\"" => compte mifanaraka amin'io laharana io. */
    synchronized Account findByLabel(String s) {
        if (s == null) return null;
        String t = s.trim();
        int i = 0;
        while (i < t.length() && Character.isDigit(t.charAt(i))) i++;
        if (i == 0) return null;
        int n;
        try {
            n = Integer.parseInt(t.substring(0, i));
        } catch (NumberFormatException e) {
            return null;
        }
        String r = norm(t.substring(i).trim());
        int g = -1;
        for (int k = 0; k < suffixes.size(); k++) {
            if (norm(suffixes.get(k)).equals(r)) {
                g = k;
                break;
            }
        }
        if (g < 0) return null;
        List<Account> l = listGroup(g);
        return (n >= 1 && n <= l.size()) ? l.get(n - 1) : null;
    }

    /** Mifanakalo toerana (ary lisitra raha samy hafa) ny compte roa. */
    synchronized void swapWith(Account a, Account b) {
        int ia = idx(a), ib = idx(b);
        if (ia < 0 || ib < 0 || ia == ib) return;
        Account x = accounts.get(ia), y = accounts.get(ib);
        int g = x.grp;
        x.grp = y.grp;
        y.grp = g;
        Collections.swap(accounts, ia, ib);
        save();
    }

    /** dir = -1 (miakatra) na +1 (midina) ao anatin'ny lisitra. */
    synchronized void move(Account a, int dir) {
        List<Account> g = listGroup(a.grp);
        int pos = -1;
        for (int i = 0; i < g.size(); i++) {
            if (g.get(i).id.equals(a.id)) pos = i;
        }
        int np = pos + dir;
        if (pos < 0 || np < 0 || np >= g.size()) return;
        swapWith(g.get(pos), g.get(np));
    }

    /** Afindra any amin'ny faran'ny lisitra iray hafa. */
    synchronized void moveToGroup(Account a, int g) {
        int i = idx(a);
        if (i < 0 || g < 0 || g >= suffixes.size()) return;
        Account x = accounts.get(i);
        if (x.grp == g) return;
        accounts.remove(i);
        x.grp = g;
        accounts.add(x);
        save();
    }

    synchronized int getLastGroup() {
        int g = sp.getInt("lastgrp", 0);
        return (g < 0 || g >= suffixes.size()) ? 0 : g;
    }

    synchronized void setLastGroup(int g) {
        sp.edit().putInt("lastgrp", g).apply();
    }

    // ----------------------------------------------------- Compte miasa (farany niditra)

    private volatile boolean activeVerified = false;

    /** true = efa voamarina tamin'ity fampiasana ity fa miditra tokoa ilay compte. */
    boolean isActiveVerified() {
        return activeVerified;
    }

    void setActiveVerified(boolean v) {
        activeVerified = v;
    }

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

    synchronized boolean hasCode(String code) {
        if (code == null || code.isEmpty()) return false;
        for (Withdrawal w : withdrawals) {
            if (code.equals(w.code)) return true;
        }
        return false;
    }

    synchronized void addWithdrawal(Account a, long amount) {
        addWithdrawal(a, amount, "");
    }

    /** Mamerina true raha nosoloina retrait teo aloha (tsy nahomby) voasoratra tsy misy code. */
    synchronized boolean addWithdrawal(Account a, long amount, String code) {
        boolean replaced = false;
        String accId = a != null ? a.id : "";
        long now = System.currentTimeMillis();
        if (code != null && !code.isEmpty()) {
            // Retrait teo aloha tsy misy code, mitovy compte sy montant, tao anatin'ny 15 minitra:
            // matetika tsy nahomby izany, ka soloina fa tsy ampiana indroa.
            for (int i = withdrawals.size() - 1; i >= 0; i--) {
                Withdrawal o = withdrawals.get(i);
                long age = now - o.ts;
                // mitovy montant ao anatin'ny 15 minitra, na (montant hafa aza) ao anatin'ny 3 minitra: retrait tsy nahomby aloha
                if (o.code.isEmpty() && o.accId.equals(accId)
                        && ((o.amount == amount && age <= 15 * 60 * 1000L) || age <= 3 * 60 * 1000L)) {
                    withdrawals.remove(i);
                    replaced = true;
                    break;
                }
            }
        }
        Withdrawal w = new Withdrawal();
        w.code = code == null ? "" : code;
        w.ts = System.currentTimeMillis();
        w.day = today();
        w.amount = amount;
        w.accId = a != null ? a.id : "";
        w.phone = a != null ? a.phone : "?";
        withdrawals.add(w);
        saveWd();
        return replaced;
    }

    synchronized void updateWithdrawalAmount(Withdrawal w, long amount) {
        if (withdrawals.contains(w) && amount > 0) {
            w.amount = amount;
            saveWd();
        }
    }

    synchronized void deleteWithdrawal(Withdrawal w) {
        if (withdrawals.remove(w)) saveWd();
    }

    /** Totale retrait androany an'ny compte rehetra ao amin'ny lisitra (sokajy) iray. */
    synchronized long groupTodayTotal(int g) {
        long sum = 0;
        for (Account a : accounts) {
            if (a.grp == g) sum += todayTotal(a.id);
        }
        return sum;
    }

    /** Averina ho par défaut ny loko rehetra ao amin'ny lisitra (sokajy) iray. Mamerina ny isan'ny compte novana. */
    synchronized int resetColors(int g) {
        int n = 0;
        for (Account a : accounts) {
            if (a.grp == g && a.color != 0) {
                a.color = 0;
                n++;
            }
        }
        if (n > 0) save();
        return n;
    }

    synchronized void setColor(String id, int color) {
        for (Account a : accounts) {
            if (a.id.equals(id)) {
                a.color = color;
                save();
                return;
            }
        }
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

    // ----------------------------------------------------------------- Backup

    synchronized String exportJson() throws Exception {
        JSONObject root = new JSONObject();
        root.put("v", 1);
        JSONArray gs = new JSONArray();
        for (String e : suffixes) gs.put(e);
        root.put("groups", gs);
        JSONArray arr = new JSONArray();
        for (Account a : accounts) {
            JSONObject o = new JSONObject();
            o.put("id", a.id);
            o.put("phone", a.phone);
            o.put("pass", a.pass);
            o.put("name", a.name);
            o.put("color", a.color);
            o.put("day", a.day);
            o.put("count", a.count);
            o.put("gs", a.grp >= 0 && a.grp < suffixes.size() ? suffixes.get(a.grp) : "");
            arr.put(o);
        }
        root.put("accounts", arr);
        JSONArray wa = new JSONArray();
        for (Withdrawal w : withdrawals) {
            JSONObject o = new JSONObject();
            o.put("ts", w.ts);
            o.put("day", w.day);
            o.put("amount", w.amount);
            o.put("accId", w.accId);
            o.put("phone", w.phone);
            o.put("code", w.code);
            wa.put(o);
        }
        root.put("withdrawals", wa);
        return root.toString();
    }

    private int groupIndexFor(String sfx) {
        String k = norm(sfx);
        for (int i = 0; i < suffixes.size(); i++) {
            if (norm(suffixes.get(i)).equals(k)) return i;
        }
        suffixes.add(sfx);
        return suffixes.size() - 1;
    }

    /** Miverina {compte vaovao, retrait vaovao}. replace = fafana aloha ny rehetra ao amin'ity finday ity. */
    synchronized int[] importJson(String json, boolean replace) throws Exception {
        JSONObject root = new JSONObject(json);
        if (replace) {
            accounts.clear();
            withdrawals.clear();
            setActiveId(null);
        }
        JSONArray gs = root.optJSONArray("groups");
        if (gs != null) {
            for (int i = 0; i < gs.length(); i++) groupIndexFor(gs.optString(i, ""));
        }
        java.util.HashMap<String, String> idMap = new java.util.HashMap<>();
        int na = 0, nw = 0, nu = 0;
        JSONArray accs = root.optJSONArray("accounts");
        if (accs != null) {
            for (int i = 0; i < accs.length(); i++) {
                JSONObject o = accs.getJSONObject(i);
                String oldId = o.optString("id", "");
                String phone = o.optString("phone", "");
                Account ex = null;
                for (Account x : accounts) {
                    if (sameNumber(x.phone, phone)) {
                        ex = x;
                        break;
                    }
                }
                if (ex != null) {
                    idMap.put(oldId, ex.id);
                    boolean ch = false;
                    String ip = o.optString("pass", "");
                    String in = o.optString("name", "");
                    int ic = o.optInt("color", 0);
                    if (ex.pass.isEmpty() && !ip.isEmpty()) { ex.pass = ip; ch = true; }
                    if (ex.name.isEmpty() && !in.isEmpty()) { ex.name = in; ch = true; }
                    if (ex.color == 0 && ic > 0 && ic <= 8) { ex.color = ic; ch = true; }
                    String idd = o.optString("day", "");
                    int icn = o.optInt("count", 0);
                    if (idd.compareTo(ex.day) > 0) { ex.day = idd; ex.count = icn; ch = true; }
                    else if (idd.equals(ex.day) && icn > ex.count) { ex.count = icn; ch = true; }
                    if (ch) nu++;
                    continue;
                }
                Account a = new Account();
                a.id = (oldId.isEmpty() || findById(oldId) != null) ? UUID.randomUUID().toString() : oldId;
                a.phone = phone;
                a.pass = o.optString("pass", "");
                a.name = o.optString("name", "");
                a.color = o.optInt("color", 0);
                if (a.color < 0 || a.color > 8) a.color = 0;
                a.day = o.optString("day", "");
                a.count = o.optInt("count", 0);
                a.grp = groupIndexFor(o.optString("gs", ""));
                accounts.add(a);
                idMap.put(oldId, a.id);
                na++;
            }
        }
        JSONArray wa = root.optJSONArray("withdrawals");
        if (wa != null) {
            for (int i = 0; i < wa.length(); i++) {
                JSONObject o = wa.getJSONObject(i);
                Withdrawal w = new Withdrawal();
                w.ts = o.optLong("ts", 0L);
                w.day = o.optString("day", "");
                w.amount = o.optLong("amount", 0L);
                String old = o.optString("accId", "");
                w.accId = idMap.containsKey(old) ? idMap.get(old) : old;
                w.phone = o.optString("phone", "");
                w.code = o.optString("code", "");
                boolean dup = false;
                for (Withdrawal x : withdrawals) {
                    if (x.ts == w.ts && x.phone.equals(w.phone)) {
                        dup = true;
                        break;
                    }
                }
                if (!dup) {
                    withdrawals.add(w);
                    nw++;
                }
            }
        }
        saveGroups();
        save();
        saveWd();
        return new int[]{na, nw, nu};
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
                o.put("grp", a.grp);
                o.put("name", a.name);
                o.put("color", a.color);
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
                o.put("code", w.code);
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
                a.grp = o.optInt("grp", 0);
                if (a.grp < 0 || a.grp >= suffixes.size()) a.grp = 0;
                a.name = o.optString("name", "");
                a.color = o.optInt("color", 0);
                if (a.color < 0 || a.color > 8) a.color = 0;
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
                w.code = o.optString("code", "");
                withdrawals.add(w);
            }
        } catch (Exception ignored) {
        }
    }
}
