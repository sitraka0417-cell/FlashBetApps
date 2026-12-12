package app.flashweb.mobile;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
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
    private static final int CYAN = 0xFF00BCD4;
    private static final int VIOLET = 0xFFAB47BC;
    private static final int YELLOW = 0xFFFFD600;

    /** Loko hanamarihana compte: 0 = par défaut, 1 = violet, 2 = jaune. */
    private static final int[] PALETTE = {0, VIOLET, YELLOW, 0xFF42A5F5, 0xFFEC407A, 0xFF26A69A,
            0xFFFF7043, 0xFF9CCC65, 0xFF8D6E63};
    private static final String[] PALETTE_NAMES = {"Loko par d\u00E9faut", "Violet", "Jaune", "Manga",
            "Rose", "Maitso-manga", "Orange", "Maitso mazava", "Volontany"};

    private static int colorOf(int c) {
        return c > 0 && c < PALETTE.length ? PALETTE[c] : 0;
    }

    private AccountsUi() {
    }

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    interface OnGroup {
        void done(int idx);
    }

    static void showList(final Activity act, final AccountStore store, String title,
                         final boolean autoPickNew, final OnPick onPick, final Runnable onDismiss) {
        final LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(act, 12), dp(act, 4), dp(act, 12), dp(act, 0));

        final int[] grp = {store.getLastGroup()};
        final boolean[] organize = {false};

        // Fikarohana
        final EditText search = new EditText(act);
        search.setHint("\uD83D\uDD0D Karohy laharana...");
        search.setSingleLine(true);
        search.setTextSize(14);
        box.addView(search, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Sokajy lisitra (+ bokotra hanampy sokajy vaovao)
        final LinearLayout chipsRow = new LinearLayout(act);
        chipsRow.setOrientation(LinearLayout.HORIZONTAL);
        final android.widget.HorizontalScrollView chipsScroll = new android.widget.HorizontalScrollView(act);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        chipsScroll.addView(chipsRow);
        final java.util.ArrayList<TextView> chips = new java.util.ArrayList<>();
        final Runnable[] refresh = new Runnable[1];
        TextView addGroup = new TextView(act);
        addGroup.setText("+");
        addGroup.setTextColor(Color.WHITE);
        addGroup.setTextSize(24);
        addGroup.setTypeface(null, Typeface.BOLD);
        addGroup.setGravity(Gravity.CENTER);
        GradientDrawable agb = new GradientDrawable();
        agb.setColor(0x33FFFFFF);
        agb.setCornerRadius(dp(act, 10));
        addGroup.setBackground(agb);
        addGroup.setOnClickListener(x -> showAddGroup(act, store, idx -> {
            grp[0] = idx;
            store.setLastGroup(idx);
            refresh[0].run();
        }));
        LinearLayout chipsBar = new LinearLayout(act);
        chipsBar.setOrientation(LinearLayout.HORIZONTAL);
        chipsBar.addView(chipsScroll, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                dp(act, 44), ViewGroup.LayoutParams.MATCH_PARENT);
        alp.setMargins(dp(act, 4), dp(act, 6), dp(act, 2), dp(act, 4));
        chipsBar.addView(addGroup, alp);
        box.addView(chipsBar);

        // Fandaminana (ampifamadihana / afindra)
        final TextView orgBtn = new TextView(act);
        orgBtn.setTextSize(13);
        orgBtn.setGravity(Gravity.CENTER);
        orgBtn.setTypeface(null, Typeface.BOLD);
        orgBtn.setPadding(dp(act, 8), dp(act, 7), dp(act, 8), dp(act, 7));
        orgBtn.setOnClickListener(x -> {
            organize[0] = !organize[0];
            refresh[0].run();
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.setMargins(dp(act, 2), dp(act, 2), dp(act, 2), dp(act, 4));
        box.addView(orgBtn, olp);

        final LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(act);
        scroll.addView(root);
        scroll.setOnTouchListener((v, ev) -> {
            if (v.getParent() != null) {
                int ac = ev.getActionMasked();
                v.getParent().requestDisallowInterceptTouchEvent(
                        ac != android.view.MotionEvent.ACTION_UP && ac != android.view.MotionEvent.ACTION_CANCEL);
            }
            return false;
        });
        // Haavon'ny lisitra: mifanaraka amin'ny haben'ny efijery (finday kely: mihena mba ho hita ny bokotra ambany)
        box.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Totale retrait androany (compte rehetra, anisan'ny efa voafafa)
        final TextView total = new TextView(act);
        total.setTextColor(ORANGE);
        total.setTextSize(15);
        total.setTypeface(null, Typeface.NORMAL);
        total.setPadding(dp(act, 8), dp(act, 8), dp(act, 8), dp(act, 8));
        box.addView(total);

        // Sous-total retrait androany isaky ny lisitra (sokajy)
        final TextView subTotals = new TextView(act);
        subTotals.setTextColor(0xFF80DEEA);
        subTotals.setTextSize(14);
        subTotals.setPadding(dp(act, 8), 0, dp(act, 8), dp(act, 6));
        box.addView(subTotals);

        // Averina amin'ny laoniny ny loko rehetra ao amin'ny lisitra voafidy (tsy ny lisitra hafa)
        TextView resetColors = new TextView(act);
        resetColors.setText("\u21BA Averina amin'ny laoniny ny loko (lisitra voafidy)");
        resetColors.setTextColor(CYAN);
        resetColors.setTextSize(14);
        resetColors.setTypeface(null, Typeface.BOLD);
        resetColors.setPadding(dp(act, 8), dp(act, 4), dp(act, 8), dp(act, 10));
        resetColors.setOnClickListener(x -> {
            final int g = grp[0];
            confirm(act, "Averina ny loko?",
                    "Hiverina ho par d\u00E9faut ny loko rehetra ao amin'ny lisitra " + store.sample(g)
                            + " (io lisitra io ihany).",
                    () -> {
                        int n = store.resetColors(g);
                        Toast.makeText(act, n > 0 ? n + " compte voavaha" : "Tsy misy loko novana",
                                Toast.LENGTH_SHORT).show();
                        refresh[0].run();
                    });
        });
        box.addView(resetColors);

        // Diagnostic: mampiseho ny saha hita ao amin'ny pejy (ho an'ny fanitsiana ny fitadiavana ny montant)
        TextView diag = new TextView(act);
        diag.setText("\uD83D\uDD0D Diagnostic pejy");
        diag.setTextColor(GRAY);
        diag.setTextSize(13);
        diag.setPadding(dp(act, 8), 0, dp(act, 8), dp(act, 10));
        diag.setOnClickListener(x -> {
            if (act instanceof MainActivity) ((MainActivity) act).showDiagnostic();
        });
        TextView bk = new TextView(act);
        bk.setText("Export / Import");
        bk.setTextColor(CYAN);
        bk.setTextSize(13);
        bk.setTypeface(null, Typeface.BOLD);
        bk.setPadding(dp(act, 24), 0, dp(act, 8), dp(act, 10));
        bk.setOnClickListener(x -> Backup.showMenu(act, store, () -> refresh[0].run()));
        LinearLayout links = new LinearLayout(act);
        links.setOrientation(LinearLayout.HORIZONTAL);
        links.addView(diag);
        links.addView(bk);
        box.addView(links);

        LinearLayout actions = new LinearLayout(act);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        final TextView btnNew = actionButton(act, "+ Compte vaovao", ACCENT);
        final TextView btnReport = actionButton(act, "\uD83D\uDCCA Tatitra", 0x44FFFFFF);
        final TextView btnClose = actionButton(act, "Akatona", 0x44FFFFFF);
        actions.addView(btnNew, actionLp(act, 1.4f));
        actions.addView(btnReport, actionLp(act, 1f));
        actions.addView(btnClose, actionLp(act, 1f));
        box.addView(actions);

        // Raha mbola lava loatra ny votoatra amin'ny efijery kely dia azo ilahatra (scroll) manontolo
        int screenH = act.getResources().getDisplayMetrics().heightPixels;
        int boxH = Math.max(dp(act, 320), screenH - dp(act, 190));
        final android.widget.FrameLayout outer = new android.widget.FrameLayout(act);
        outer.addView(box, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, boxH));
        final AlertDialog dialog = new AlertDialog.Builder(act)
                .setTitle(title)
                .setView(outer)
                .create();

        refresh[0] = new Runnable() {
            @Override
            public void run() {
                // chips (averina raha niova ny isan'ny sokajy)
                int gc = store.groupCount();
                if (grp[0] >= gc) grp[0] = 0;
                if (chips.size() != gc) {
                    chipsRow.removeAllViews();
                    chips.clear();
                    for (int i = 0; i < gc; i++) {
                        final int g = i;
                        TextView c = new TextView(act);
                        c.setTextColor(Color.WHITE);
                        c.setTextSize(12);
                        c.setGravity(Gravity.CENTER);
                        c.setMinWidth(dp(act, 84));
                        c.setPadding(dp(act, 8), dp(act, 6), dp(act, 8), dp(act, 6));
                        c.setOnClickListener(x -> {
                            grp[0] = g;
                            store.setLastGroup(g);
                            search.setText("");
                            refresh[0].run();
                        });
                        c.setOnLongClickListener(x -> {
                            if (g >= 3 && g == store.groupCount() - 1 && store.listGroup(g).isEmpty()) {
                                confirm(act, "Fafana ve ny lisitra " + store.sample(g) + " ?",
                                        "Foana io lisitra io.", () -> {
                                            store.removeLastGroup();
                                            grp[0] = 0;
                                            store.setLastGroup(0);
                                            refresh[0].run();
                                        });
                            }
                            return true;
                        });
                        chips.add(c);
                        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        clp.setMargins(dp(act, 2), dp(act, 6), dp(act, 2), dp(act, 4));
                        chipsRow.addView(c, clp);
                    }
                }
                for (int i = 0; i < gc; i++) {
                    List<AccountStore.Account> gl = store.listGroup(i);
                    int on = 0;
                    for (AccountStore.Account a : gl) if (store.todayCount(a) > 0) on++;
                    chips.get(i).setText(store.sample(i) + "\n" + on + "/" + gl.size());
                    GradientDrawable bg = new GradientDrawable();
                    bg.setCornerRadius(dp(act, 10));
                    bg.setColor(i == grp[0] ? ACCENT : 0x33FFFFFF);
                    chips.get(i).setBackground(bg);
                }
                // bouton fandaminana
                GradientDrawable ob = new GradientDrawable();
                ob.setCornerRadius(dp(act, 10));
                ob.setColor(organize[0] ? ORANGE : 0x33FFFFFF);
                orgBtn.setBackground(ob);
                orgBtn.setTextColor(organize[0] ? Color.BLACK : Color.WHITE);
                orgBtn.setText(organize[0]
                        ? "\u2714 Vita ny fandaminana (\u25B2\u25BC afindra, \u21C4 ampifamadihana)"
                        : "\u21C5 Alamino / ampifamadiho ny laharana");

                // rows
                String q = search.getText().toString().trim();
                String qd = q.replaceAll("\\D", "");
                List<AccountStore.Account> rows = new java.util.ArrayList<>();
                if (!q.isEmpty()) {
                    for (int g = 0; g < store.groupCount(); g++) {
                        for (AccountStore.Account a : store.listGroup(g)) {
                            boolean hit = a.phone.contains(q)
                                    || a.name.toLowerCase().contains(q.toLowerCase())
                                    || (!qd.isEmpty() && a.phone.replaceAll("\\D", "").contains(qd));
                            if (hit) rows.add(a);
                        }
                    }
                } else {
                    rows = store.listGroup(grp[0]);
                }
                root.removeAllViews();
                if (rows.isEmpty()) {
                    TextView t = new TextView(act);
                    t.setText(q.isEmpty()
                            ? "Tsy mbola misy compte ao amin'ity lisitra ity.\nTsindrio ny \"+ Compte vaovao\"."
                            : "Tsy hita ny \"" + q + "\".");
                    t.setTextColor(GRAY);
                    t.setTextSize(14);
                    t.setPadding(dp(act, 12), dp(act, 16), dp(act, 12), dp(act, 16));
                    root.addView(t);
                }
                for (AccountStore.Account a : rows) {
                    root.addView(buildRow(act, store, a, dialog, onPick, refresh[0], organize[0]));
                }
                total.setText(labelAmount("Totale retrait androany: ", AccountStore.formatAr(store.todayTotal(null)), 1.3f));
                subTotals.setText(labelAmount("Lisitra " + store.sample(grp[0]) + ": ",
                        AccountStore.formatAr(store.groupTodayTotal(grp[0])), 1.3f));
            }
        };

        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {
            }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) {
                refresh[0].run();
            }

            @Override
            public void afterTextChanged(android.text.Editable e) {
            }
        });

        btnNew.setOnClickListener(x -> showEdit(act, store, null, grp[0], acc -> {
            refresh[0].run();
            if (autoPickNew && acc != null) {
                dialog.dismiss();
                onPick.pick(acc);
            }
        }));
        btnReport.setOnClickListener(x -> showReport(act, store, () -> refresh[0].run()));
        btnClose.setOnClickListener(x -> dialog.dismiss());
        dialog.setOnDismissListener(d -> {
            if (onDismiss != null) onDismiss.run();
        });

        refresh[0].run();
        dialog.show();
    }

    private static void showAddGroup(final Activity act, final AccountStore store, final OnGroup cb) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(act, 20), dp(act, 8), dp(act, 20), 0);
        TextView info = new TextView(act);
        info.setText("Soraty ny endrika tianao: laharana + marika. Ohatra 1# (hiseho ho 1#, 2#, 3#...) na 1* na 1@.");
        info.setTextColor(GRAY);
        info.setTextSize(13);
        box.addView(info);
        final EditText in = new EditText(act);
        in.setHint("1#");
        in.setSingleLine(true);
        box.addView(in, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final AlertDialog d = new AlertDialog.Builder(act)
                .setTitle("Lisitra vaovao")
                .setView(box)
                .setPositiveButton("Ampio", null)
                .setNegativeButton("Akatona", null)
                .create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(y -> {
            int r = store.addGroup(in.getText().toString());
            if (r == -2) {
                Toast.makeText(act, "Efa misy io endrika io", Toast.LENGTH_SHORT).show();
                return;
            }
            if (r < 0) {
                Toast.makeText(act, "Endrika tsy mety (ohatra: 1# 1* 1@ ; hatramin'ny 4 marika, tsy misy chiffre)",
                        Toast.LENGTH_LONG).show();
                return;
            }
            d.dismiss();
            Toast.makeText(act, "Lisitra vaovao: " + store.sample(r), Toast.LENGTH_SHORT).show();
            cb.done(r);
        }));
        if (d.getWindow() != null) {
            d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        d.show();
    }

    private static TextView actionButton(Context c, String text, int color) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(13);
        t.setTypeface(null, Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 6), dp(c, 11), dp(c, 6), dp(c, 11));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(c, 10));
        t.setBackground(bg);
        return t;
    }

    private static LinearLayout.LayoutParams actionLp(Context c, float w) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
        lp.setMargins(dp(c, 3), dp(c, 2), dp(c, 3), dp(c, 10));
        return lp;
    }

    private static void shareApp(Activity act) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, "FlashBet");
            i.putExtra(Intent.EXTRA_TEXT, "Alaivo ny app FlashBet (APK): " + BuildConfig.SHARE_URL);
            act.startActivity(Intent.createChooser(i, "Zarao ny app"));
        } catch (Exception e) {
            Toast.makeText(act, BuildConfig.SHARE_URL, Toast.LENGTH_LONG).show();
        }
    }

    /** Menio: ampifamadihana laharana / afindra any amin'ny lisitra hafa. */
    private static void showNumberMenu(final Activity act, final AccountStore store,
                                       final AccountStore.Account a, final Runnable refresh) {
        final String cur = store.labelOf(a);
        final java.util.ArrayList<String> items = new java.util.ArrayList<>();
        final java.util.ArrayList<Integer> targets = new java.util.ArrayList<>();
        items.add("\u21C4 Ampifamadiho amin'ny laharana hafa...");
        targets.add(-1);
        for (int g = 0; g < store.groupCount(); g++) {
            if (g == a.grp) continue;
            items.add("\u279C Afindrao any amin'ny lisitra " + store.sample(g));
            targets.add(g);
        }
        new AlertDialog.Builder(act)
                .setTitle(a.phone + "  (" + cur + ")")
                .setItems(items.toArray(new String[0]), (d, which) -> {
                    int t = targets.get(which);
                    if (t < 0) {
                        showSwapInput(act, store, a, refresh);
                    } else {
                        store.moveToGroup(a, t);
                        Toast.makeText(act, a.phone + " \u2192 " + store.labelOf(a), Toast.LENGTH_SHORT).show();
                        refresh.run();
                    }
                })
                .setNegativeButton("Akatona", null)
                .show();
    }

    private static void showSwapInput(final Activity act, final AccountStore store,
                                      final AccountStore.Account a, final Runnable refresh) {
        final EditText in = new EditText(act);
        in.setHint("Ohatra: 2   na   3'   na   1\"");
        in.setSingleLine(true);
        LinearLayout box = new LinearLayout(act);
        box.setPadding(dp(act, 20), dp(act, 8), dp(act, 20), 0);
        box.addView(in, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final AlertDialog d = new AlertDialog.Builder(act)
                .setTitle("Ampifamadiho ny " + store.labelOf(a) + " amin'ny...")
                .setView(box)
                .setPositiveButton("Ampifamadiho", null)
                .setNegativeButton("Akatona", null)
                .create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(y -> {
            AccountStore.Account other = store.findByLabel(in.getText().toString());
            if (other == null) {
                Toast.makeText(act, "Tsy misy io laharana io", Toast.LENGTH_SHORT).show();
                return;
            }
            if (other.id.equals(a.id)) {
                Toast.makeText(act, "Mitovy ny compte roa", Toast.LENGTH_SHORT).show();
                return;
            }
            String la = store.labelOf(a), lb = store.labelOf(other);
            store.swapWith(a, other);
            d.dismiss();
            Toast.makeText(act, "Nifanakalo: " + la + " \u21C4 " + lb, Toast.LENGTH_SHORT).show();
            refresh.run();
        }));
        if (d.getWindow() != null) {
            d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        d.show();
    }

    private static View buildRow(final Activity act, final AccountStore store,
                                 final AccountStore.Account a, final AlertDialog dialog,
                                 final OnPick onPick, final Runnable refresh, final boolean organize) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(act, 4), dp(act, 9), dp(act, 4), dp(act, 9));
        final boolean active = a.id.equals(store.getActiveId()) && store.isActiveVerified();
        TypedValue tv = new TypedValue();
        if (act.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
            row.setBackgroundResource(tv.resourceId);
        }
        if (active) {
            GradientDrawable ab = new GradientDrawable();
            ab.setColor(0x2200BCD4);
            ab.setCornerRadius(dp(act, 8));
            row.setBackground(ab);
        } else if (a.color != 0) {
            GradientDrawable cb = new GradientDrawable();
            cb.setColor((colorOf(a.color) & 0x00FFFFFF) | 0x33000000);
            cb.setCornerRadius(dp(act, 8));
            row.setBackground(cb);
        }
        // Tsindrio ela: hisafidy loko hanamarihana
        row.setOnLongClickListener(x -> {
            showColorMenu(act, store, a, refresh);
            return true;
        });
        int today = store.todayCount(a);
        long wdToday = store.todayTotal(a.id);

        if (a.color != 0) {
            View bar = new View(act);
            bar.setBackgroundColor(colorOf(a.color));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    dp(act, 5), ViewGroup.LayoutParams.MATCH_PARENT);
            blp.setMargins(0, 0, dp(act, 6), 0);
            row.addView(bar, blp);
        }

        // Laharana (tsindrio = ampifamadihana / afindra)
        TextView num = new TextView(act);
        num.setText(store.labelOf(a));
        num.setTextColor(0xFFFFFFFF);
        num.setTextSize(14);
        num.setTypeface(null, Typeface.BOLD);
        num.setGravity(Gravity.CENTER);
        GradientDrawable nb = new GradientDrawable();
        nb.setColor(0x33FFFFFF);
        nb.setCornerRadius(dp(act, 8));
        num.setBackground(nb);
        num.setOnClickListener(x -> showNumberMenu(act, store, a, refresh));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(dp(act, 38), dp(act, 30));
        nlp.setMargins(0, 0, dp(act, 6), 0);
        row.addView(num, nlp);

        if (!organize) {
            TextView mark = new TextView(act);
            mark.setText(today > 0 ? "\u2713" : "");
            mark.setTextColor(GREEN);
            mark.setTextSize(18);
            mark.setTypeface(null, Typeface.BOLD);
            mark.setGravity(Gravity.CENTER);
            row.addView(mark, new LinearLayout.LayoutParams(dp(act, 20),
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView phone = new TextView(act);
        phone.setText(a.phone);
        phone.setTextSize(17);
        phone.setTextColor(Color.WHITE);
        phone.setTypeface(null, Typeface.BOLD);
        if (a.name != null && !a.name.isEmpty()) {
            TextView nm = new TextView(act);
            nm.setText(a.name);
            nm.setTextSize(14);
            nm.setTextColor(0xFFB3E5FC);
            nm.setTypeface(null, Typeface.BOLD);
            col.addView(nm);
        }
        col.addView(phone);
        if (active) {
            TextView on = new TextView(act);
            on.setText("\u25CF Tafiditra");
            on.setTextSize(12);
            on.setTextColor(CYAN);
            on.setTypeface(null, Typeface.BOLD);
            col.addView(on);
        }
        TextView sub = new TextView(act);
        sub.setText(today > 0 ? "Efa nidirana androany" : "Mbola tsy nidirana androany");
        sub.setTextSize(12);
        sub.setTextColor(today > 0 ? GREEN : GRAY);
        col.addView(sub);
        if (wdToday > 0) {
            TextView wd = new TextView(act);
            wd.setText("Retrait androany: " + AccountStore.formatAr(wdToday) + "  \u270E");
            wd.setTextSize(13);
            wd.setTextColor(ORANGE);
            wd.setTypeface(null, Typeface.BOLD);
            wd.setPadding(0, dp(act, 3), dp(act, 12), dp(act, 3));
            // Tsindrio: azo ovaina na fafana ny retrait raha misy diso
            wd.setOnClickListener(x -> showAccountWithdrawals(act, store, a, refresh));
            col.addView(wd);
        }
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (organize) {
            TextView up = new TextView(act);
            up.setText("\u25B2");
            up.setTextSize(20);
            up.setTextColor(Color.WHITE);
            up.setPadding(dp(act, 12), dp(act, 6), dp(act, 12), dp(act, 6));
            up.setOnClickListener(x -> {
                store.move(a, -1);
                refresh.run();
            });
            row.addView(up);
            TextView dn = new TextView(act);
            dn.setText("\u25BC");
            dn.setTextSize(20);
            dn.setTextColor(Color.WHITE);
            dn.setPadding(dp(act, 12), dp(act, 6), dp(act, 12), dp(act, 6));
            dn.setOnClickListener(x -> {
                store.move(a, 1);
                refresh.run();
            });
            row.addView(dn);
            TextView sw = new TextView(act);
            sw.setText("\u21C4");
            sw.setTextSize(20);
            sw.setTextColor(ORANGE);
            sw.setPadding(dp(act, 12), dp(act, 6), dp(act, 8), dp(act, 6));
            sw.setOnClickListener(x -> showNumberMenu(act, store, a, refresh));
            row.addView(sw);
            return row;
        }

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
        edit.setOnClickListener(x -> showEdit(act, store, a, a.grp, acc -> refresh.run()));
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
                         final AccountStore.Account existing, final int defaultGrp, final OnPick onSaved) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(act, 20), dp(act, 8), dp(act, 20), 0);

        final EditText nameIn = new EditText(act);
        nameIn.setHint("Anarana (tsy tsy maintsy)");
        nameIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        nameIn.setSingleLine(true);
        box.addView(nameIn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final EditText phone = new EditText(act);
        phone.setHint("Laharana (araka ny soratana amin'ny site)");
        phone.setInputType(InputType.TYPE_CLASS_PHONE);
        phone.setSingleLine(true);
        final EditText pass = new EditText(act);
        pass.setHint("Mot de passe");
        pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        pass.setSingleLine(true);
        if (existing != null) {
            nameIn.setText(existing.name);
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
                if (existing == null && dup == null) target.grp = defaultGrp;
                String nm = nameIn.getText().toString().trim();
                if (existing != null || !nm.isEmpty()) target.name = nm;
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

    /** Soratra mahazatra + montant gras sy lehibe kokoa. */
    private static CharSequence labelAmount(String label, String amount, float scale) {
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(label);
        int st = sb.length();
        sb.append(amount);
        sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), st, sb.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new android.text.style.RelativeSizeSpan(scale), st, sb.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private static CharSequence dot(String text, int color) {
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder("\u25CF ");
        sb.setSpan(new android.text.style.ForegroundColorSpan(color), 0, 1,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(text);
        return sb;
    }

    private static void showColorMenu(final Activity act, final AccountStore store,
                                      final AccountStore.Account a, final Runnable refresh) {
        CharSequence[] items = new CharSequence[PALETTE.length];
        for (int i = 0; i < PALETTE.length; i++) {
            items[i] = dot(PALETTE_NAMES[i], i == 0 ? GRAY : PALETTE[i]);
        }
        new AlertDialog.Builder(act)
                .setTitle("Loko: " + store.labelOf(a) + " \u2022 " + a.phone)
                .setItems(items, (d, which) -> {
                    store.setColor(a.id, which);
                    refresh.run();
                })
                .setNegativeButton("Akatona", null)
                .show();
    }

    /** Retrait tsirairay amin'ny vanim-potoana iray: tsindrio iray dia azo ovaina na fafana (raha diso ny voasoratra). */
    private static void showWithdrawalList(final Activity act, final AccountStore store, int mode, String key,
                                           final Runnable onChange) {
        final List<AccountStore.Withdrawal> items = new java.util.ArrayList<>();
        for (AccountStore.Withdrawal w : store.withdrawals()) {
            if (periodKey(w.ts, mode).equals(key)) items.add(w);
        }
        showWithdrawalItems(act, store, items, periodLabel(key, mode), onChange);
    }

    /** Retrait androany an'ny compte iray. */
    private static void showAccountWithdrawals(final Activity act, final AccountStore store,
                                               final AccountStore.Account a, final Runnable onChange) {
        final List<AccountStore.Withdrawal> items = new java.util.ArrayList<>();
        String today = AccountStore.today();
        for (AccountStore.Withdrawal w : store.withdrawals()) {
            if (a.id.equals(w.accId) && today.equals(w.day)) items.add(w);
        }
        showWithdrawalItems(act, store, items, store.labelOf(a) + " \u2022 " + a.phone, onChange);
    }

    private static void showWithdrawalItems(final Activity act, final AccountStore store,
                                            final List<AccountStore.Withdrawal> items, String title,
                                            final Runnable onChange) {
        if (items.isEmpty()) return;
        Collections.reverse(items);
        final SimpleDateFormat tf = new SimpleDateFormat("dd/MM HH:mm", Locale.US);
        final CharSequence[] labels = new CharSequence[items.size()];
        for (int i = 0; i < labels.length; i++) {
            AccountStore.Withdrawal w = items.get(i);
            AccountStore.Account ac = store.findById(w.accId);
            String who = ac != null ? store.labelOf(ac) + ". " + ac.phone
                    : (w.phone == null || w.phone.isEmpty() ? "?" : w.phone);
            labels[i] = tf.format(new java.util.Date(w.ts)) + " \u2022 " + who + "\n"
                    + AccountStore.formatAr(w.amount) + (w.code.isEmpty() ? "  (tsy misy code)" : "  #" + w.code);
        }
        new AlertDialog.Builder(act)
                .setTitle(title + " \u2022 tsindrio iray")
                .setItems(labels, (d, which) -> {
                    final AccountStore.Withdrawal w = items.get(which);
                    final String what = labels[which].toString();
                    new AlertDialog.Builder(act)
                            .setTitle("Retrait " + AccountStore.formatAr(w.amount))
                            .setItems(new CharSequence[]{"\u270E Ovay ny montant", "\uD83D\uDDD1 Fafana"}, (d2, w2) -> {
                                if (w2 == 0) {
                                    editWithdrawalAmount(act, store, w, onChange);
                                } else {
                                    confirm(act, "Fafana ve ity retrait ity?", what, () -> {
                                        store.deleteWithdrawal(w);
                                        onChange.run();
                                    });
                                }
                            })
                            .setNegativeButton("Akatona", null)
                            .show();
                })
                .setNegativeButton("Akatona", null)
                .show();
    }

    private static void editWithdrawalAmount(final Activity act, final AccountStore store,
                                             final AccountStore.Withdrawal w, final Runnable onChange) {
        final EditText in = new EditText(act);
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        in.setText(String.valueOf(w.amount));
        in.setSelectAllOnFocus(true);
        LinearLayout wrap = new LinearLayout(act);
        wrap.setPadding(dp(act, 20), dp(act, 8), dp(act, 20), 0);
        wrap.addView(in, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(act)
                .setTitle("Ovay ny montant (Ar)")
                .setView(wrap)
                .setPositiveButton("Tahirizo", (d, which) -> {
                    long v = 0;
                    try {
                        v = Long.parseLong(in.getText().toString().replaceAll("[^0-9]", ""));
                    } catch (NumberFormatException ignored) {
                    }
                    if (v <= 0 || v > 1000000000L) {
                        Toast.makeText(act, "Montant tsy mety", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    store.updateWithdrawalAmount(w, v);
                    onChange.run();
                })
                .setNegativeButton("Akatona", null)
                .show();
    }

    static void showReport(final Activity act, final AccountStore store, final Runnable onClose) {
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
                    final String pkey = e.getKey();
                    final int pmode = mode[0];
                    r.setOnClickListener(x -> showWithdrawalList(act, store, pmode, pkey, () -> render[0].run()));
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
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(dp(act, 300), Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.4f)));
        svp.setMargins(0, dp(act, 10), 0, 0);
        box.addView(sv, svp);

        render[0].run();
        new AlertDialog.Builder(act)
                .setTitle("\uD83D\uDCCA Tatitra retrait")
                .setView(box)
                .setPositiveButton("Akatona", null)
                .setOnDismissListener(d -> {
                    if (onClose != null) onClose.run();
                })
                .show();
    }
}
