package io.freemytv.phone;

import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Find the TV on the Wi-Fi, or type its address. */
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
        body.addView(Ui.title(this, "Find your TV"));
        Ui.add(body, Ui.body(this, "The phone looks for the TV's network debugging on your Wi-Fi. On the TV, keep "
                + "\"Network debugging\" (or USB debugging over network) on."));

        Store store = new Store(this);
        boolean known = !store.host().isEmpty();
        Button scan = Ui.button(this, known ? "Look again" : "Scan my Wi-Fi", true);
        scan.setOnClickListener(v -> scan());
        Ui.addWithTop(body, scan, 14);

        progress = Ui.body(this, "");
        Ui.addWithTop(body, progress, 10);

        results = Ui.column(this);
        Ui.addWithTop(body, results, 8);

        if (known) show(new Discovery.Found(store.host(), store.port()), "Used last time");

        Ui.space(this, body, 20);
        body.addView(Ui.section(this, "Or type the address"));
        LinearLayout row = Ui.row(this);
        EditText host = new EditText(this);
        host.setHint("192.168.0.233");
        host.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        host.setTextColor(Ui.TEXT);
        host.setHintTextColor(Ui.DIM);
        EditText port = new EditText(this);
        port.setHint("5555");
        port.setInputType(InputType.TYPE_CLASS_NUMBER);
        port.setTextColor(Ui.TEXT);
        port.setHintTextColor(Ui.DIM);
        row.addView(host, new LinearLayout.LayoutParams(0, -2, 3));
        row.addView(port, new LinearLayout.LayoutParams(0, -2, 1));
        Button go = Ui.button(this, "Use", false);
        go.setOnClickListener(v -> {
            String h = host.getText().toString().trim();
            int p = parsePort(port.getText().toString().trim());
            if (h.isEmpty()) {
                Note.show(this, "Type the TV's address first.");
                return;
            }
            show(new Discovery.Found(h, p), "Typed by you");
        });
        row.addView(go);
        body.addView(row);

        if (scanning) progress.setText("Looking…");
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
        progress.setText("Looking for the TV…");
        results.removeAllViews();
        final String last = new Store(this).host();
        final int lastPort = new Store(this).port();
        Talk.off(new Talk.Then<List<Discovery.Found>>() {
            @Override public void ok(List<Discovery.Found> found) {
                scanning = false;
                if (!Talk.isShown(ConnectActivity.this)) return;
                progress.setText(found.isEmpty() ? "Found nothing. Make sure the TV and the phone are on the same Wi-Fi." : "");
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
        TextView line = Ui.text(this, found.host + ":" + found.port, 16, Ui.TEXT);
        line.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        card.addView(line);
        card.addView(Ui.body(this, note == null ? "Tap to connect" : note));
        card.setOnClickListener(v -> tryIt(found));
        Ui.addWithTop(results, card, 8);
    }

    private void tryIt(Discovery.Found found) {
        progress.setText("Connecting to " + found.host + "… If the TV shows \"Allow USB debugging\", press Allow.");
        Talk.off(new Talk.Then<Boolean>() {
            @Override public void ok(Boolean ignored) {
                new Store(ConnectActivity.this).rememberTv(found.host, found.port);
                Note.show(ConnectActivity.this, "Connected.");
                finish();
            }

            @Override public void failed(String message) {
                new Store(ConnectActivity.this).rememberTv(found.host, found.port);
                progress.setText(message);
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
