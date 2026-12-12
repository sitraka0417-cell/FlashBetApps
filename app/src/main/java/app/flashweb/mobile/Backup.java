package app.flashweb.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.security.SecureRandom;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Fanafarana (export) sy fampidirana (import) ny compte + retrait, voafetra amin'ny teny miafina. */
final class Backup {
    private static final String PREFIX = "FBK1:";
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private Backup() {
    }

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    private static SecretKeySpec key(String pass, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(pass.toCharArray(), salt, 20000, 256);
        byte[] k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
        return new SecretKeySpec(k, "AES");
    }

    static String encrypt(String json, String pass) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        GZIPOutputStream gz = new GZIPOutputStream(bo);
        gz.write(json.getBytes(UTF8));
        gz.close();
        SecureRandom rnd = new SecureRandom();
        byte[] salt = new byte[16];
        byte[] iv = new byte[12];
        rnd.nextBytes(salt);
        rnd.nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key(pass, salt), new GCMParameterSpec(128, iv));
        byte[] ct = c.doFinal(bo.toByteArray());
        byte[] out = new byte[16 + 12 + ct.length];
        System.arraycopy(salt, 0, out, 0, 16);
        System.arraycopy(iv, 0, out, 16, 12);
        System.arraycopy(ct, 0, out, 28, ct.length);
        return PREFIX + Base64.encodeToString(out, Base64.NO_WRAP);
    }

    static String decrypt(String text, String pass) throws Exception {
        int i = text.indexOf(PREFIX);
        if (i < 0) throw new IllegalArgumentException("format");
        String b64 = text.substring(i + PREFIX.length()).replaceAll("[^A-Za-z0-9+/=]", "");
        byte[] in = Base64.decode(b64, Base64.DEFAULT);
        if (in.length < 45) throw new IllegalArgumentException("format");
        byte[] salt = new byte[16];
        byte[] iv = new byte[12];
        System.arraycopy(in, 0, salt, 0, 16);
        System.arraycopy(in, 16, iv, 0, 12);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(pass, salt), new GCMParameterSpec(128, iv));
        byte[] gz = c.doFinal(in, 28, in.length - 28);
        GZIPInputStream gi = new GZIPInputStream(new ByteArrayInputStream(gz));
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = gi.read(buf)) > 0) bo.write(buf, 0, n);
        return new String(bo.toByteArray(), UTF8);
    }

    private static EditText field(Activity act, String hint, boolean multi) {
        EditText e = new EditText(act);
        e.setHint(hint);
        if (multi) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            e.setMinLines(3);
            e.setMaxLines(5);
            e.setGravity(Gravity.TOP);
        } else {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            e.setSingleLine(true);
        }
        return e;
    }

    static void showMenu(final Activity act, final AccountStore store, final Runnable onDone) {
        new AlertDialog.Builder(act)
                .setTitle("Afindra any amin'ny finday hafa")
                .setItems(new CharSequence[]{
                        "Export: alefa ny compte sy tatitra rehetra",
                        "Import: raisina avy amin'ny finday hafa"}, (d, which) -> {
                    if (which == 0) showExport(act, store);
                    else showImport(act, store, onDone);
                })
                .setNegativeButton("Akatona", null)
                .show();
    }

    private static void showExport(final Activity act, final AccountStore store) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(act, 20), dp(act, 8), dp(act, 20), 0);
        TextView info = new TextView(act);
        info.setText("Mamorona teny miafina (farafahakeliny 4 tarehintsoratra). Ilaina io rehefa manao import ao amin'ny finday hafa. Tsy azo averina raha very.");
        info.setTextSize(13);
        box.addView(info);
        final EditText pw = field(act, "Teny miafina", false);
        box.addView(pw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final AlertDialog dlg = new AlertDialog.Builder(act)
                .setTitle("Export")
                .setView(box)
                .setPositiveButton("Mamorona", null)
                .setNegativeButton("Akatona", null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String p = pw.getText().toString();
            if (p.length() < 4) {
                Toast.makeText(act, "Fohy loatra ny teny miafina", Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                final String code = encrypt(store.exportJson(), p);
                dlg.dismiss();
                showExportResult(act, code);
            } catch (Throwable e) {
                Toast.makeText(act, "Tsy nahomby: " + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private static void showExportResult(final Activity act, final String code) {
        final AlertDialog dlg = new AlertDialog.Builder(act)
                .setTitle("Vita ny export")
                .setMessage("Lava " + code.length() + " tarehintsoratra. Alefaso any amin'ny finday hafa (WhatsApp, Telegram...) na adikao, ary tehirizo any amin'ny toerana azo antoka.\n\nIlaina koa ny teny miafina nosafidianao.")
                .setPositiveButton("Zarao", null)
                .setNeutralButton("Adikao", null)
                .setNegativeButton("Akatona", null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_SUBJECT, "FlashBet backup");
                i.putExtra(Intent.EXTRA_TEXT, code);
                act.startActivity(Intent.createChooser(i, "Alefaso"));
            } catch (Throwable e) {
                Toast.makeText(act, "Tsy afaka nizara. Ampiasao ny Adikao.", Toast.LENGTH_LONG).show();
            }
        });
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            try {
                ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("FlashBet backup", code));
                Toast.makeText(act, "Voakopia", Toast.LENGTH_SHORT).show();
            } catch (Throwable e) {
                Toast.makeText(act, "Tsy nahomby ny kopia", Toast.LENGTH_SHORT).show();
            }
        });
    }

    static void showImport(final Activity act, final AccountStore store, final Runnable onDone) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(act, 20), dp(act, 8), dp(act, 20), 0);
        TextView info = new TextView(act);
        info.setText("Apetaho eto ny code avy amin'ny finday hafa, dia ampidiro ny teny miafina. Fusionner = mampifandray ny roa (tsy mamafa na manitsaka ny efa ao).");
        info.setTextSize(13);
        box.addView(info);
        final EditText code = field(act, "Code (FBK1:...)", true);
        box.addView(code, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView paste = new TextView(act);
        paste.setText("Apetaho avy amin'ny presse-papier");
        paste.setTextColor(0xFF00BCD4);
        paste.setTextSize(14);
        paste.setPadding(0, dp(act, 6), 0, dp(act, 6));
        paste.setOnClickListener(x -> {
            try {
                ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(act);
                    code.setText(t == null ? "" : t.toString());
                }
            } catch (Throwable ignored) {
            }
        });
        box.addView(paste);
        final EditText pw = field(act, "Teny miafina", false);
        box.addView(pw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final AlertDialog dlg = new AlertDialog.Builder(act)
                .setTitle("Import")
                .setView(box)
                .setPositiveButton("Fusionner", null)
                .setNeutralButton("Soloina daholo", null)
                .setNegativeButton("Akatona", null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v ->
                doImport(act, store, dlg, code.getText().toString(), pw.getText().toString(), false, onDone));
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                new AlertDialog.Builder(act)
                        .setTitle("Soloina daholo?")
                        .setMessage("Hofafana ny compte sy retrait rehetra ao amin'ity finday ity ary hosoloina amin'ny ao amin'ny backup.")
                        .setPositiveButton("Eny", (d, w) ->
                                doImport(act, store, dlg, code.getText().toString(), pw.getText().toString(), true, onDone))
                        .setNegativeButton("Tsia", null)
                        .show());
    }

    private static void doImport(Activity act, AccountStore store, AlertDialog dlg, String text,
                                 String pass, boolean replace, Runnable onDone) {
        if (text.trim().isEmpty() || pass.isEmpty()) {
            Toast.makeText(act, "Fenoy ny code sy ny teny miafina", Toast.LENGTH_SHORT).show();
            return;
        }
        String json;
        try {
            json = decrypt(text, pass);
        } catch (javax.crypto.AEADBadTagException e) {
            Toast.makeText(act, "Diso ny teny miafina", Toast.LENGTH_LONG).show();
            return;
        } catch (Throwable e) {
            Toast.makeText(act, "Tsy mety ny code (tapaka na diso?)", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            int[] r = store.importJson(json, replace);
            dlg.dismiss();
            Toast.makeText(act, "Vita: compte vaovao " + r[0] + ", compte nohavaozina " + r[2] + ", retrait vaovao " + r[1], Toast.LENGTH_LONG).show();
            if (onDone != null) onDone.run();
        } catch (Throwable e) {
            Toast.makeText(act, "Tsy nahomby ny import: " + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }
}
