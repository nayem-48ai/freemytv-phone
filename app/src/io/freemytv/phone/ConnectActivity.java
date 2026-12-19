package io.freemytv.phone;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Find the TV on the Wi-Fi, or type its address. The scan is cheap first: the remembered TV, then the whole subnet in
 * one wave (see Discovery), so a low-end phone spends a couple of seconds, not a minute.
 */
public class ConnectActivity extends Screen {
    private LinearLayout results;
    private TextView progress;
    private boolean scanning;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, "Find your TV", true);
    }

    @Override void refresh() {
        body.removeAllViews();

        LinearLayout hero = addHero(Ui.HERO[2]);
        hero.addView(Ui.overline(this, "Find your TV"));
        hero.addView(Ui.display(this, "On your Wi-Fi"));
        hero.addView(Ui.text(this, "On the TV, open Settings › Device › About and turn on Network debugging. "
                + "Then choose Allow when it asks about this phone.", 13.5f, Ui.DIM));

        Store store = new Store(this);
        boolean known = !store.host().isEmpty();

        LinearLayout scanCard = Ui.card(this);
        scanCard.addView(Ui.text(this, known ? "The TV we used last time" : "Look for the TV", 15.5f, Ui.TEXT));
        scanCard.addView(Ui.body(this, known ? store.host() + ":" + store.port()
                : "The phone asks every address on this Wi-Fi which one is the TV."));
        Button scan = Ui.button(this, scanning ? "Looking…" : (known ? "Look again" : "Scan my Wi-Fi"), true);
        scan.setEnabled(!scanning);
        scan.setOnClickListener(v -> this.scan());
        Ui.addWithTop(scanCard, scan, 12);
        progress = Ui.body(this, scanning ? "Looking…" : "");
        Ui.addBody(scanCard, progress);
        body.addView(scanCard, Ui.cardLp(this));

        results = Ui.column(this);
        Ui.addWithTop(body, results, 2);
        if (known) show(new Discovery.Found(store.host(), store.port()), "Used last time");

        Ui.add(body, Ui.section(this, "Or type the address"));
        LinearLayout typeCard = Ui.card(this);
        LinearLayout row = Ui.row(this);
        android.widget.EditText host = new android.widget.EditText(this);
        host.setHint("192.168.0.233");
        host.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        host.setTextColor(Ui.TEXT);
        host.setHintTextColor(Ui.FAINT);
        android.widget.EditText port = new android.widget.EditText(this);
        port.setHint("5555");
        port.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        port.setTextColor(Ui.TEXT);
        port.setHintTextColor(Ui.FAINT);
        row.addView(host, new LinearLayout.LayoutParams(0, -2, 3));
        row.addView(port, new LinearLayout.LayoutParams(0, -2, 1));
        typeCard.addView(row);
        Button go = Ui.button(this, "Use this address", false);
        go.setOnClickListener(v -> {
            String h = host.getText().toString().trim();
            int p = parsePort(port.getText().toString().trim());
            if (h.isEmpty()) {
                Note.bar(this, "Type the TV's address first.");
                return;
            }
            show(new Discovery.Found(h, p), "Typed by you");
        });
        Ui.addWithTop(typeCard, go, 10);
        body.addView(typeCard, Ui.cardLp(this));
    }

    private int parsePort(String text) {
        try {
            int p = Integer.parseInt(text);
            return p > 0 && p < 65536 ? p : Const.DEFAULT_PORT;
        } catch (NumberFormatException e) {
            return Const.DEFAULT_PORT;
        }
    }

    private void scan() {
        if (scanning) return;
        scanning = true;
        progress.setText("Looking at the Wi-Fi and your TVs…");
        results.removeAllViews();
        final String last = new Store(this).host();
        final int lastPort = new Store(this).port();
        Talk.off(new Talk.Then<List<Discovery.Found>>() {
            @Override public void ok(List<Discovery.Found> found) {
                scanning = false;
                if (!Talk.isShown(ConnectActivity.this)) return;
                progress.setText(found.isEmpty() ? "Found nothing. Make sure the TV and the phone are on the same Wi-Fi."
                        : "Found " + found.size() + (found.size() == 1 ? " TV." : " TVs."));
                for (Discovery.Found f : found) show(f, null);
            }

            @Override public void failed(String message) {
                scanning = false;
                progress.setText(message);
            }
        }, () -> Discovery.find(this, last, lastPort, s -> Talk.ui(() -> progress.setText(s))));
    }

    /** A found (or typed, or remembered) TV as a card that tries the connection when tapped. */
    private void show(Discovery.Found found, String note) {
        LinearLayout card = Ui.card(this);
        LinearLayout head = Ui.row(this);
        head.addView(Ui.icon(this, "\u25a3", Ui.ACCENT_2));
        LinearLayout words = Ui.column(this);
        TextView line = Ui.text(this, found.host + ":" + found.port, 16, Ui.TEXT);
        line.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        words.addView(line);
        words.addView(Ui.body(this, note == null ? "Tap to connect" : note));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = Ui.dp(this, 14);
        head.addView(words, lp);
        head.addView(Ui.text(this, "›", 22, Ui.FAINT));
        card.addView(head);
        card.setOnClickListener(v -> tryIt(found));
        Ui.addWithTop(results, card, 8);
    }

    private void tryIt(Discovery.Found found) {
        progress.setText("Connecting. If the TV asks \"Allow USB debugging?\", tick Always allow and press OK.");
        Talk.off(new Talk.Then<Boolean>() {
            @Override public void ok(Boolean ignored) {
                if (!Talk.isShown(ConnectActivity.this)) return;
                new Store(ConnectActivity.this).rememberTv(found.host, found.port);
                Note.bar(ConnectActivity.this, "Connected. The TV is trusted now.");
                finish();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(ConnectActivity.this)) return;
                new Store(ConnectActivity.this).rememberTv(found.host, found.port);
                progress.setText(message);
                Note.stay(ConnectActivity.this, "If the TV showed a question, press Allow, then tap the TV again.");
            }
        }, () -> {
            // A first connect asks the TV for permission, so it is done here once; every later screen reuses it.
            Adb.Connection c = Adb.Connection.open(ConnectActivity.this, found.host, found.port,
                    () -> Talk.ui(() -> progress.setText("The TV is asking for permission. Press Allow there.")));
            try {
                String who = c.shell("getprop ro.product.model").trim();
                String release = c.shell("getprop ro.build.version.release").trim();
                String line = who.isEmpty() ? found.host : who;
                if (!release.isEmpty()) line += " · Android " + release;
                new Store(ConnectActivity.this).setDevice(line);
                return true;
            } finally {
                c.close();
            }
        });
    }
}
