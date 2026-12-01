package app.flashweb.mobile;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Dialog natifs (tsy ao anaty tranonkala) hitantanana ny compte sy ny tatitra retrait. */
final class AccountsUi {

    interface OnPick {
        /** a = compte voasafidy/voatahiry ; null = nisy fanovana (fafana) fotsiny. */
        void pick(AccountStore.Account a);
    }

    private static final int ACCENT = 0xFFE30613;
    private static final int GREEN = 0xFF2ECC71;
    private static final int ORANGE = 0xFFFFB300;
    private static final int GRAY = 0xFF9E9E9E;

    private AccountsUi() {
    }

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static void showList(final Activity act, final AccountStore store, String title,
                         final boolean autoPickNew, final OnPick onPick, final Runnable onDismiss) {
        final LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(act, 8), dp(act, 4), dp(act, 8), dp(act, 4));
        ScrollView scroll = new ScrollView(act);
        scroll.addView(root);

        final AlertDialog dialog = new AlertDialog.Builder(act)
                .setTitle(title)
                .setView(scroll)
                .setPositiveButton("+ Compte vaovao", null)
                .setNeutralButton("\uD83D\uDCCA Tatitra", null)
                .setNegativeButton("Akatona", null)
                .create();

        final Runnable[] refresh = new Runnable[1];
        refresh[0] = new Runnable() {
            @Override
            public void run() {
                root.removeAllViews();
                List<AccountStore.Account> list = store.list();
                if (list.isEmpty()) {
                    TextView t = new TextView(act);
                    t.setText("Tsy mbola misy compte voatahiry.\nTsindrio ny \"+ Compte vaovao\".");
                    t.setTextColor(GRAY);
                    t.setTextSize(14);
                    t.setPadding(dp(act, 12), dp(act, 16), dp(act, 12), dp(act, 16));
                    root.addView(t);
                }
                int i = 1;
                for (AccountStore.Account a : list) {
                    root.addView(buildRow(act, store, a, i, dialog, onPick, refresh[0]));
                    i++;
                }
                // Totale retrait androany (compte rehetra, anisan'ny efa voafafa)
                View line = new View(act);
                line.setBackgroundColor(0x33FFFFFF);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 1));
                llp.setMargins(0, dp(act, 8), 0, dp(act, 4));
                root.addView(line, llp);
                TextView total = new TextView(act);
                total.setText("Totale retrait androany: " + AccountStore.formatAr(store.todayTotal(null)));
                total.setTextColor(ORANGE);
                total.setTextSize(15);
                total.setTypeface(null, Typeface.BOLD);
                total.setPadding(dp(act, 8), dp(act, 8), dp(act, 8), dp(act, 8));
                root.addView(total);
            }
        };

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener(x -> showEdit(act, store, null, acc -> {
                        refresh[0].run();
                        if (autoPickNew && acc != null) {
                            dialog.dismiss();
                            onPick.pick(acc);
                        }
                    }));
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
                    .setOnClickListener(x -> showReport(act, store));
        });
        dialog.setOnDismissListener(d -> {
            if (onDismiss != null) onDismiss.run();
        });

        refresh[0].run();
        dialog.show();
    }

    private static View buildRow(final Activity act, final AccountStore store,
                                 final AccountStore.Account a, int index, final AlertDialog dialog,
                                 final OnPick onPick, final Runnable refresh) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(act, 4), dp(act, 10), dp(act, 4), dp(act, 10));
        TypedValue tv = new TypedValue();
        if (act.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
            row.setBackgroundResource(tv.resourceId);
        }
        int today = store.todayCount(a);
        long wdToday = store.todayTotal(a.id);

        TextView num = new TextView(act);
        num.setText(index + ".");
        num.setTextColor(GRAY);
        num.setTextSize(15);
        num.setTypeface(null, Typeface.BOLD);
        num.setGravity(Gravity.CENTER);
        row.addView(num, new LinearLayout.LayoutParams(dp(act, 30),
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView mark = new TextView(act);
        mark.setText(today > 0 ? "\u2713" : "");
        mark.setTextColor(GREEN);
        mark.setTextSize(18);
        mark.setTypeface(null, Typeface.BOLD);
        mark.setGravity(Gravity.CENTER);
        row.addView(mark, new LinearLayout.LayoutParams(dp(act, 20),
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView phone = new TextView(act);
        phone.setText(a.phone);
        phone.setTextSize(17);
        phone.setTextColor(Color.WHITE);
        phone.setTypeface(null, Typeface.BOLD);
        TextView sub = new TextView(act);
        sub.setText(today > 0 ? "Efa nidirana androany" : "Mbola tsy nidirana androany");
        sub.setTextSize(12);
        sub.setTextColor(today > 0 ? GREEN : GRAY);
        col.addView(phone);
        col.addView(sub);
        if (wdToday > 0) {
            TextView wd = new TextView(act);
            wd.setText("Retrait androany: " + AccountStore.formatAr(wdToday));
            wd.setTextSize(13);
            wd.setTextColor(ORANGE);
            wd.setTypeface(null, Typeface.BOLD);
            col.addView(wd);
        }
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (today > 0) {
            TextView badge = new TextView(act);
            badge.setText(String.valueOf(today));
            badge.setTextColor(Color.WHITE);
            badge.setTextSize(12);
            badge.setTypeface(null, Typeface.BOLD);
            badge.setGravity(Gravity.CENTER);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(ACCENT);
            bg.setCornerRadius(dp(act, 12));
            badge.setBackground(bg);
            badge.setMinWidth(dp(act, 24));
            badge.setMinHeight(dp(act, 24));
            badge.setPadding(dp(act, 6), 0, dp(act, 6), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(act, 6), 0, dp(act, 2), 0);
            row.addView(badge, lp);
        }

        TextView edit = new TextView(act);
        edit.setText("\u270E");
        edit.setTextSize(20);
        edit.setTextColor(GRAY);
        edit.setPadding(dp(act, 8), dp(act, 8), dp(act, 8), dp(act, 8));
        edit.setOnClickListener(x -> showEdit(act, store, a, acc -> refresh.run()));
        row.addView(edit);

        TextView del = new TextView(act);
        del.setText("\uD83D\uDDD1");
        del.setTextSize(18);
        del.setPadding(dp(act, 8), dp(act, 8), dp(act, 6), dp(act, 8));
        del.setOnClickListener(x -> confirm(act, "Fafana ve ny compte?",
                a.phone + "\n\nIjanona ao amin'ny tatitra ny retrait efa vita taminy.", () -> {
                    store.delete(a.id);
                    refresh.run();
                }));
        row.addView(del);

        row.setOnClickListener(x -> {
            dialog.dismiss();
            onPick.pick(a);
        });
        return row;
    }

    static void showEdit(final Activity act, final AccountStore store,
                         final AccountStore.Account existing, final OnPick onSaved) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(act, 20), dp(act, 8), dp(act, 20), 0);

        final EditText phone = new EditText(act);
        phone.setHint("Laharana (araka ny soratana amin'ny site)");
        phone.setInputType(InputType.TYPE_CLASS_PHONE);
        phone.setSingleLine(true);
        final EditText pass = new EditText(act);
        pass.setHint("Mot de passe");
        pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        pass.setSingleLine(true);
        if (existing != null) {
            phone.setText(existing.phone);
            pass.setText(existing.pass);
        }
        box.addView(phone, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(pass, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog.Builder b = new AlertDialog.Builder(act)
                .setTitle(existing == null ? "Compte vaovao" : "Hanova compte")
                .setView(box)
                .setPositiveButton("Tahiry", null)
                .setNegativeButton("Akatona", null);
        if (existing != null) b.setNeutralButton("Fafao", null);
        final AlertDialog d = b.create();

        d.setOnShowListener(x -> {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(y -> {
                String p1 = phone.getText().toString().trim();
                String p2 = pass.getText().toString();
                if (p1.isEmpty() || p2.isEmpty()) {
                    Toast.makeText(act, "Fenoy ny laharana sy ny mot de passe", Toast.LENGTH_SHORT).show();
                    return;
                }
                AccountStore.Account dup = store.find(p1);
                if (dup != null && existing != null && !dup.id.equals(existing.id)) {
                    Toast.makeText(act, "Efa misy compte manana io laharana io", Toast.LENGTH_SHORT).show();
                    return;
                }
                AccountStore.Account target = existing != null ? existing
                        : (dup != null ? dup : new AccountStore.Account());
                target.phone = p1;
                target.pass = p2;
                store.upsert(target);
                d.dismiss();
                if (onSaved != null) onSaved.pick(target);
            });
            Button neutral = d.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (neutral != null && existing != null) {
                neutral.setOnClickListener(y -> confirm(act, "Fafana ve?",
                        existing.phone + "\n\nIjanona ao amin'ny tatitra ny retrait efa vita taminy.", () -> {
                            store.delete(existing.id);
                            d.dismiss();
                            if (onSaved != null) onSaved.pick(null);
                        }));
            }
        });
        if (d.getWindow() != null) {
            d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        d.show();
    }

    static void confirm(Activity act, String title, String msg, final Runnable yes) {
        if (act.isFinishing()) return;
        new AlertDialog.Builder(act)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("Eny", (d, w) -> yes.run())
                .setNegativeButton("Tsia", null)
                .show();
    }

    // ------------------------------------------------------------------ Tatitra

    private static String fmt(String pattern, Calendar c) {
        return new SimpleDateFormat(pattern, Locale.US).format(c.getTime());
    }

    /** mode: 0 = andro, 1 = herinandro (Alatsinainy -> Alahady), 2 = volana, 3 = taona */
    private static String periodKey(long ts, int mode) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts);
        switch (mode) {
            case 0:
                return fmt("yyyy-MM-dd", c);
            case 1: {
                int dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; // Alatsinainy = 0
                c.add(Calendar.DAY_OF_YEAR, -dow);
                return fmt("yyyy-MM-dd", c);
            }
            case 2:
                return fmt("yyyy-MM", c);
            default:
                return fmt("yyyy", c);
        }
    }

    private static String periodLabel(String key, int mode) {
        try {
            switch (mode) {
                case 0:
                    if (key.equals(AccountStore.today())) return "Androany";
                    return key.substring(8, 10) + "/" + key.substring(5, 7) + "/" + key.substring(0, 4);
                case 1: {
                    Calendar c = Calendar.getInstance();
                    c.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(key));
                    String start = fmt("dd/MM", c);
                    c.add(Calendar.DAY_OF_YEAR, 6);
                    return start + " \u2192 " + fmt("dd/MM/yyyy", c);
                }
                case 2:
                    return key.substring(5, 7) + "/" + key.substring(0, 4);
                default:
                    return key;
            }
        } catch (Exception e) {
            return key;
        }
    }

    static void showReport(final Activity act, final AccountStore store) {
        final LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(act, 16), dp(act, 8), dp(act, 16), dp(act, 4));

        final TextView summary = new TextView(act);
        summary.setTextColor(ORANGE);
        summary.setTextSize(15);
        summary.setTypeface(null, Typeface.BOLD);
        summary.setPadding(0, 0, 0, dp(act, 8));
        box.addView(summary);

        LinearLayout chips = new LinearLayout(act);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        final String[] names = {"Andro", "Herinandro", "Volana", "Taona"};
        final TextView[] chipViews = new TextView[4];
        final LinearLayout content = new LinearLayout(act);
        content.setOrientation(LinearLayout.VERTICAL);
        final int[] mode = {0};
        final Runnable[] render = new Runnable[1];

        render[0] = new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < 4; i++) {
                    GradientDrawable bg = new GradientDrawable();
                    bg.setCornerRadius(dp(act, 16));
                    bg.setColor(i == mode[0] ? ACCENT : 0x33FFFFFF);
                    chipViews[i].setBackground(bg);
                }
                List<AccountStore.Withdrawal> all = store.withdrawals();
                long grand = 0;
                TreeMap<String, long[]> map = new TreeMap<>(Collections.<String>reverseOrder());
                for (AccountStore.Withdrawal w : all) {
                    grand += w.amount;
                    String k = periodKey(w.ts, mode[0]);
                    long[] v = map.get(k);
                    if (v == null) {
                        v = new long[2];
                        map.put(k, v);
                    }
                    v[0] += w.amount;
                    v[1]++;
                }
                summary.setText("Totale rehetra: " + AccountStore.formatAr(grand)
                        + " (" + all.size() + " retrait)");
                content.removeAllViews();
                if (map.isEmpty()) {
                    TextView t = new TextView(act);
                    t.setText("Tsy mbola misy retrait voatahiry.");
                    t.setTextColor(GRAY);
                    t.setPadding(0, dp(act, 16), 0, dp(act, 16));
                    content.addView(t);
                    return;
                }
                for (Map.Entry<String, long[]> e : map.entrySet()) {
                    LinearLayout r = new LinearLayout(act);
                    r.setOrientation(LinearLayout.HORIZONTAL);
                    r.setGravity(Gravity.CENTER_VERTICAL);
                    r.setPadding(0, dp(act, 9), 0, dp(act, 9));
                    TextView l = new TextView(act);
                    l.setText(periodLabel(e.getKey(), mode[0]));
                    l.setTextColor(Color.WHITE);
                    l.setTextSize(15);
                    r.addView(l, new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    LinearLayout right = new LinearLayout(act);
                    right.setOrientation(LinearLayout.VERTICAL);
                    right.setGravity(Gravity.END);
                    TextView amt = new TextView(act);
                    amt.setText(AccountStore.formatAr(e.getValue()[0]));
                    amt.setTextColor(ORANGE);
                    amt.setTextSize(15);
                    amt.setTypeface(null, Typeface.BOLD);
                    amt.setGravity(Gravity.END);
                    TextView cnt = new TextView(act);
                    cnt.setText(e.getValue()[1] + " retrait");
                    cnt.setTextColor(GRAY);
                    cnt.setTextSize(11);
                    cnt.setGravity(Gravity.END);
                    right.addView(amt);
                    right.addView(cnt);
                    r.addView(right);
                    content.addView(r);
                    View sep = new View(act);
                    sep.setBackgroundColor(0x22FFFFFF);
                    content.addView(sep, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 1)));
                }
            }
        };

        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView c = new TextView(act);
            c.setText(names[i]);
            c.setTextColor(Color.WHITE);
            c.setTextSize(13);
            c.setGravity(Gravity.CENTER);
            c.setPadding(dp(act, 10), dp(act, 6), dp(act, 10), dp(act, 6));
            c.setOnClickListener(x -> {
                mode[0] = idx;
                render[0].run();
            });
            chipViews[i] = c;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(act, 2), 0, dp(act, 2), 0);
            chips.addView(c, lp);
        }
        box.addView(chips);

        ScrollView sv = new ScrollView(act);
        sv.addView(content);
        LinearLayout.LayoutParams svp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 300));
        svp.setMargins(0, dp(act, 10), 0, 0);
        box.addView(sv, svp);

        render[0].run();
        new AlertDialog.Builder(act)
                .setTitle("\uD83D\uDCCA Tatitra retrait")
                .setView(box)
                .setPositiveButton("Akatona", null)
                .show();
    }
}
