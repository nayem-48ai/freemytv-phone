package io.freemytv.phone;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** The home screen: the TV found before, what it is showing now, and the four things to do with it. */
public class MainActivity extends Screen {
    private TextView tvLine, tvNote, tvMode;
    private final List<LinearLayout> actions = new ArrayList<>();
    private boolean checking;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, null, false);
    }

    @Override void refresh() {
        Store store = new Store(this);
        boolean known = !store.host().isEmpty();
        body.removeAllViews();
        actions.clear();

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

        LinearLayout tvCard = Ui.card(this);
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

        if (known) {
            android.widget.Button change = Ui.button(this, "Find a different TV", false);
            change.setOnClickListener(v -> open(ConnectActivity.class));
            Ui.addWithTop(tvCard, change, 14);
        } else {
            android.widget.Button find = Ui.button(this, "Find my TV", true);
            find.setOnClickListener(v -> open(ConnectActivity.class));
            Ui.addWithTop(tvCard, find, 14);
        }
        body.addView(tvCard, Ui.cardLp(this));

        LinearLayout list = Ui.card(this);
        action(list, "Analyse this TV", "See what Free My TV would turn off, then clean or restore", known, AnalyseActivity.class);
        action(list, "Free My TV on the TV", "Install or update it from its GitHub release", known, TvActivity.class);
        action(list, "Home Settings on the TV", "Top buttons, currency, wallpaper, remote buttons", known, SettingsActivity.class);
        action(list, "WalaTV", "Whether its Key is active, and the ad-free setup", known, WalaActivity.class);
        body.addView(list, Ui.cardLp(this));

        LinearLayout about = Ui.card(this);
        LinearLayout aboutLine = Ui.row(this);
        aboutLine.addView(Ui.text(this, "Free My TV Phone " + versionName(), 15, Ui.TEXT),
                new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.Button update = Ui.button(this, "Update", false);
        update.setOnClickListener(v -> open(DownloadActivity.class, DownloadActivity.WHAT, DownloadActivity.PHONE));
        aboutLine.addView(update);
        about.addView(aboutLine);
        Ui.addBody(about, Ui.body(this, "Every build is made by GitHub Actions and downloaded from the release; "
                + "this phone only installs it."));
        body.addView(about, Ui.cardLp(this));

        if (known) {
            tvLine.setText(store.device().isEmpty() ? store.host() + ":" + store.port() : store.device());
            paintStatus(store.mode(), store);
            if (!checking) check();
        } else {
            tvLine.setText("No TV yet");
            tvNote.setText("Turn on network debugging in the TV's settings, then find it here.");
            tvMode.setText("—");
        }
    }

    /** This build's name, from the package manager (never typed in here). */
    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    /** One full-width row in the card: a title, a quiet line and a chevron. Dimmed and inert until a TV is known. */
    private void action(LinearLayout card, String title, String hint, boolean ready, Class<?> screen) {
        if (card.getChildCount() > 0) Ui.divider(this, card);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        LinearLayout text = Ui.column(this);
        text.addView(Ui.text(this, title, 16, Ui.TEXT));
        text.addView(Ui.body(this, hint));
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(Ui.text(this, "›", 22, Ui.DIM));
        row.setAlpha(ready ? 1f : 0.4f);
        // The whole row is the tap: a Button would bring its own frame into the card.
        row.setOnClickListener(ready ? v -> open(screen) : null);
        row.setClickable(ready);
        card.addView(row);
        actions.add(row);
    }

    /** Paints the TV card's lines; also used again after a check, so nothing is rebuilt under the person's finger. */
    private void paintStatus(String mode, Store store) {
        if (tvLine == null || tvNote == null || tvMode == null) return;
        tvLine.setText(store.device().isEmpty() ? store.host() + ":" + store.port() : store.device());
        tvNote.setText(store.host() + ":" + store.port() + (modeText(mode).isEmpty() ? "" : " · " + modeText(mode)));
        tvMode.setText(pillFor(mode));
        tvMode.setTextColor(colorFor(mode));
        tvMode.setBackground(Ui.box(this, bgFor(mode), 99, 0));
    }

    /** Asks the TV what it is doing now; quiet when it can't be reached (the home screen still works offline). */
    private void check() {
        checking = true;
        if (tvNote != null) tvNote.setText("Checking the TV…");
        Talk.onTv(this, tv -> tv.status(), new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject status) {
                checking = false;
                Store store = new Store(MainActivity.this);
                String line = Talk.deviceLine(status);
                if (!line.isEmpty()) store.setDevice(line);
                String mode = status.optString("mode", "");
                store.setMode(mode);
                store.setLastCheck(System.currentTimeMillis());
                if (Talk.isShown(MainActivity.this)) paintStatus(mode, store);
            }

            @Override public void failed(String message) {
                checking = false;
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
