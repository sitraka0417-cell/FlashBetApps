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

import java.util.List;

/** Dialog natifs (tsy ao anaty tranonkala) hitantanana ny compte. */
final class AccountsUi {

    interface OnPick {
        /** a = compte voasafidy/voatahiry ; null = nisy fanovana (fafana) fotsiny. */
        void pick(AccountStore.Account a);
    }

    private static final int ACCENT = 0xFFE30613;
    private static final int GREEN = 0xFF2ECC71;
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
                    return;
                }
                for (AccountStore.Account a : list) {
                    root.addView(buildRow(act, store, a, dialog, onPick, refresh[0]));
                }
            }
        };

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(x -> showEdit(act, store, null, acc -> {
                    refresh[0].run();
                    if (autoPickNew && acc != null) {
                        dialog.dismiss();
                        onPick.pick(acc);
                    }
                })));
        dialog.setOnDismissListener(d -> {
            if (onDismiss != null) onDismiss.run();
        });

        refresh[0].run();
        dialog.show();
    }

    private static View buildRow(final Activity act, final AccountStore store,
                                 final AccountStore.Account a, final AlertDialog dialog,
                                 final OnPick onPick, final Runnable refresh) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(act, 8), dp(act, 10), dp(act, 4), dp(act, 10));
        TypedValue tv = new TypedValue();
        if (act.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
            row.setBackgroundResource(tv.resourceId);
        }
        int today = store.todayCount(a);

        TextView mark = new TextView(act);
        mark.setText(today > 0 ? "\u2713" : "");
        mark.setTextColor(GREEN);
        mark.setTextSize(18);
        mark.setTypeface(null, Typeface.BOLD);
        mark.setGravity(Gravity.CENTER);
        row.addView(mark, new LinearLayout.LayoutParams(dp(act, 24),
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
            lp.setMargins(dp(act, 8), 0, dp(act, 4), 0);
            row.addView(badge, lp);
        }

        TextView edit = new TextView(act);
        edit.setText("\u270E");
        edit.setTextSize(20);
        edit.setTextColor(GRAY);
        edit.setPadding(dp(act, 12), dp(act, 8), dp(act, 12), dp(act, 8));
        edit.setOnClickListener(x -> showEdit(act, store, a, acc -> refresh.run()));
        row.addView(edit);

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
                neutral.setOnClickListener(y -> confirm(act, "Fafana ve?", existing.phone, () -> {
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
}
