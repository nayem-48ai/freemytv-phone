package io.freemytv.phone;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/** The home screen: the TV found before, what it is showing now, and the three things to do with it. */
public class MainActivity extends Screen {
    private LinearLayout tvCard;
    private TextView tvLine, tvNote, tvMode;
    private Button analyse, update;
    private String busy;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, null, false);
    }

    @Override void refresh() {
        Store store = new Store(this);
        body.removeAllViews();

        LinearLayout head = Ui.row(this);
        LinearLayout names = Ui.column(this);
        names.addView(Ui.title(this, "Free My TV Phone"));
        names.addView(Ui.body(this, "Clean up your TV from this phone"));
        head.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        TextView gear = Ui.text(this, "⚙", 22, Ui.DIM);
        gear.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8));
        gear.setOnClickListener(v -> open(ConnectActivity.class));
        head.addView(gear);
        body.addView(head);

        Ui.space(this, body, 16);

        tvCard = Ui.card(this);
        LinearLayout line = Ui.row(this);
        tvMode = Ui.pill(this, "—", Ui.DIM, Ui.CARD_2);
        tvLine = Ui.text(this, "", 17, Ui.TEXT);
        tvLine.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = Ui.dp(this, 10);
        line.addView(tvMode);
        line.addView(tvLine, lp);
        tvCard.addView(line);
        tvNote = Ui.body(this, "");
        Ui.addBody(tvCard, tvNote);

        Button find = Ui.button(this, "Find my TV", true);
        find.setOnClickListener(v -> open(ConnectActivity.class));
        Ui.addWithTop(tvCard, find, 14);
        body.addView(tvCard, Ui.cardLp(this));

        analyse = Ui.button(this, "Analyse this TV", false);
        analyse.setOnClickListener(v -> open(AnalyseActivity.class));
        body.addView(analyse, Ui.cardLp(this));
        update = Ui.button(this, "Free My TV on the TV", false);
        update.setOnClickListener(v -> open(TvActivity.class));
        body.addView(update, Ui.cardLp(this));
        Button home = Ui.button(this, "Home Settings on the TV", false);
        home.setOnClickListener(v -> open(SettingsActivity.class));
        body.addView(home, Ui.cardLp(this));
        Button wala = Ui.button(this, "WalaTV", false);
        wala.setOnClickListener(v -> open(WalaActivity.class));
        body.addView(wala, Ui.cardLp(this));

        boolean known = !store.host().isEmpty();
        find.setVisibility(known ? android.view.View.GONE : android.view.View.VISIBLE);
        analyse.setEnabled(known);
        update.setEnabled(known);
        home.setEnabled(known);
        home.setAlpha(known ? 1f : 0.5f);
        wala.setEnabled(known);
        analyse.setAlpha(known ? 1f : 0.5f);
        update.setAlpha(known ? 1f : 0.5f);
        wala.setAlpha(known ? 1f : 0.5f);

        String device = store.device();
        if (known) {
            tvLine.setText(device.isEmpty() ? store.host() + ":" + store.port() : device);
            tvNote.setText(store.host() + ":" + store.port() + (modeText(store.mode()).isEmpty() ? "" : " · " + modeText(store.mode())));
            tvMode.setText(pillFor(store.mode()));
            tvMode.setTextColor(colorFor(store.mode()));
            tvMode.setBackground(Ui.box(this, bgFor(store.mode()), 99, 0));
            if (busy == null) check(false);
        } else {
            tvLine.setText("No TV yet");
            tvNote.setText("Turn on network debugging in the TV's settings, then find it here.");
            tvMode.setText("—");
        }
    }

    /** Asks the TV what it is doing now; quiet when it can't be reached (the home screen still works offline). */
    private void check(boolean loud) {
        busy = "checking";
        if (tvNote != null) tvNote.setText("Checking the TV…");
        Talk.onTv(this, tv -> tv.status(), new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject status) {
                busy = null;
                Store store = new Store(MainActivity.this);
                String line = Talk.deviceLine(status);
                if (!line.isEmpty()) store.setDevice(line);
                store.setMode(status.optString("mode", ""));
                store.setLastCheck(System.currentTimeMillis());
                if (Talk.isAlive(MainActivity.this)) refresh();
            }

            @Override public void failed(String message) {
                busy = null;
                if (loud) Note.show(MainActivity.this, message);
                if (tvNote != null) tvNote.setText("Can't reach the TV now. Tap Analyse to try again.");
            }
        });
    }

    private static String modeText(String mode) {
        if ("free".equals(mode)) return "Free My TV is on";
        if ("original".equals(mode)) return "Original home";
        return "";
    }

    private static String pillFor(String mode) {
        if ("free".equals(mode)) return "FREE MY TV";
        if ("original".equals(mode)) return "ORIGINAL";
        return "—";
    }

    private static int colorFor(String mode) {
        return "free".equals(mode) ? Ui.ON_ACCENT : Ui.DIM;
    }

    private static int bgFor(String mode) {
        return "free".equals(mode) ? Ui.ACCENT : Ui.CARD_2;
    }
}
