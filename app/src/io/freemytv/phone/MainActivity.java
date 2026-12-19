package io.freemytv.phone;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The home screen, in the shape of the Clean Your TV app: the TV's name in a hero with its state, then what Free My TV
 * would turn off, then the things to do. One card does the next thing (analyse, clean or undo); the rest are rows.
 */
public class MainActivity extends Screen {
    private TextView heroTitle, heroLine, heroPill, note;
    private LinearLayout planCard, mainAction;
    private boolean checking;
    private JSONObject status;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, null, false);
    }

    @Override Place place() {
        return Place.HOME;
    }

    @Override void refresh() {
        Store store = new Store(this);
        boolean known = !store.host().isEmpty();
        body.removeAllViews();
        status = null;

        LinearLayout hero = addHero(Ui.HERO[0]);
        LinearLayout top = Ui.row(this);
        LinearLayout words = Ui.column(this);
        words.addView(Ui.overline(this, known ? "This phone's TV" : "Free My TV"));
        heroTitle = Ui.display(this, known ? "Your TV" : "No TV yet");
        words.addView(heroTitle);
        top.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        heroPill = Ui.pill(this, "—", Ui.DIM, Ui.tint(Ui.DIM, 0.14f));
        top.addView(heroPill);
        hero.addView(top);
        heroLine = Ui.text(this, "", 13.5f, Ui.DIM);
        hero.addView(heroLine);
        LinearLayout heroRow = Ui.row(this);
        android.widget.Button find = Ui.button(this, known ? "Find a different TV" : "Find my TV", !known);
        find.setOnClickListener(v -> open(ConnectActivity.class));
        heroRow.addView(find, new LinearLayout.LayoutParams(0, -2, 1));
        if (known) {
            android.widget.Button scan = Ui.ghost(this, "Check");
            scan.setOnClickListener(v -> {
                status = null;
                refresh();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = Ui.dp(this, 10);
            heroRow.addView(scan, lp);
        }
        Ui.addWithTop(hero, heroRow, 14);

        Ui.add(body, Ui.section(this, "The clean-up"));

        // What the analysis found: the number is the hero of this card, so it is read first.
        planCard = Ui.card(this);
        planCard.addView(Ui.overline(this, "Would turn off"));
        TextView count = Ui.display(this, "—");

        planCard.addView(count);
        note = Ui.body(this, known ? "Reading the TV…" : "Find your TV first: the analysis needs its network debugging.");
        planCard.addView(note);
        mainAction = Ui.row(this);
        planCard.addView(mainAction);
        body.addView(planCard, Ui.cardLp(this));

        Ui.add(body, Ui.section(this, "Do more"));

        LinearLayout list = Ui.list(this);
        list.addView(Ui.actionRow(this, "\u25a3", Ui.ACCENT_2, "Free My TV on the TV",
                "Install or update it from its GitHub release", known ? () -> open(TvActivity.class) : null));
        Ui.insetDivider(this, list);
        list.addView(Ui.actionRow(this, "\u2699", Ui.PURPLE, "Home Settings",
                "Top buttons, currency, wallpaper, remote buttons", known ? () -> open(SettingsActivity.class) : null));
        Ui.insetDivider(this, list);
        list.addView(Ui.actionRow(this, "\u25b6", Ui.WARN, "WalaTV",
                "Whether its Key is active, and the ad-free setup", known ? () -> open(WalaActivity.class) : null));
        Ui.insetDivider(this, list);
        list.addView(Ui.actionRow(this, "\u25a4", Ui.PINK, "Looks",
                "Wallpapers made for the TV, kept in the app", () -> open(LooksActivity.class)));
        Ui.insetDivider(this, list);
        list.addView(Ui.actionRow(this, "\u24d8", Ui.DIM, "About this app",
                "Free My TV Phone " + versionName() + " · built by GitHub Actions", () -> Note.bar(this,
                        "Every build is made by GitHub Actions and downloaded from the release; this phone only installs it.")));
        body.addView(list, Ui.cardLp(this));

        LinearLayout update = Ui.card(this);
        update.addView(Ui.text(this, "Keep this app and the TV up to date", 15.5f, Ui.TEXT));
        Ui.addBody(update, Ui.body(this, "A new build is published on GitHub and this phone installs it over the old one."));
        android.widget.Button get = Ui.button(this, "Updates", false);
        get.setOnClickListener(v -> open(DownloadActivity.class, DownloadActivity.WHAT, DownloadActivity.PHONE));
        Ui.addWithTop(update, get, 12);
        body.addView(update, Ui.cardLp(this));

        if (known) {
            paintStatus(store.mode(), store);
            if (!checking) check();
        } else {
            heroLine.setText("Turn on network debugging in the TV's settings, then find it here.");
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

    private void paintStatus(String mode, Store store) {
        if (heroTitle == null || heroLine == null || heroPill == null) return;
        String name = store.device().isEmpty() ? store.host() + ":" + store.port() : store.device();
        heroTitle.setText(name);
        heroLine.setText(store.host() + ":" + store.port() + (modeText(mode).isEmpty() ? "" : " · " + modeText(mode)));
        heroPill.setText(pillFor(mode));
        heroPill.setTextColor(colorFor(mode));
        heroPill.setBackground(Ui.box(this, Ui.tint(colorFor(mode), 0.16f), 99, 0));
    }

    /** Asks the TV what it is doing now; quiet when it can't be reached (the home screen still works offline). */
    private void check() {
        checking = true;
        if (note != null) note.setText("Reading the TV…");
        Talk.onTv(this, tv -> tv.status(), new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject answer) {
                checking = false;
                if (!Talk.isShown(MainActivity.this)) return;
                status = answer;
                Store store = new Store(MainActivity.this);
                String line = Talk.deviceLine(answer);
                if (!line.isEmpty()) store.setDevice(line);
                String mode = answer.optString("mode", "");
                store.setMode(mode);
                store.setLastCheck(System.currentTimeMillis());
                paintStatus(mode, store);
                paintPlan(answer);
            }

            @Override public void failed(String message) {
                checking = false;
                if (!Talk.isShown(MainActivity.this)) return;
                if (note != null) note.setText("Can't reach the TV now: " + message);
            }
        });
    }

    /** The plan count and the one button that does the next thing. */
    private void paintPlan(JSONObject answer) {
        if (planCard == null) return;
        planCard.removeAllViews();
        planCard.addView(Ui.overline(this, "Would turn off"));
        int total = answer.optInt("planTotal", 0);
        boolean free = "free".equals(answer.optString("mode", ""));
        TextView count = Ui.display(this, total == 0 ? "Nothing" : String.valueOf(total));
        count.setTextColor(total == 0 ? Ui.ACCENT : Ui.WARN);
        planCard.addView(count);
        String line;
        if (total == 0) {
            line = free ? "Free My TV is on and this TV has nothing left to turn off. That is the finished state."
                    : "This TV has nothing Free My TV needs to turn off: it is already clean.";
        } else {
            line = "Free My TV would turn off " + total + " app" + (total == 1 ? "" : "s")
                    + (free ? " (it is already on)." : " to free the TV's Home button.");
        }
        planCard.addView(Ui.body(this, line));

        JSONArray plan = answer.optJSONArray("plan");
        if (plan != null && plan.length() > 0) {
            LinearLayout names = Ui.column(this);
            Ui.addWithTop(planCard, names, 10);
            JSONObject labels = answer.optJSONObject("names");
            for (int i = 0; i < Math.min(plan.length(), 5); i++) {
                JSONObject one = plan.optJSONObject(i);
                if (one == null) continue;
                String pkg = one.optString("pkg");
                String label = labels == null ? "" : labels.optString(pkg, "");
                LinearLayout row = Ui.row(this);
                row.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 3));
                TextView dot = Ui.text(this, "·", 16, Ui.FAINT);
                dot.setPadding(0, 0, Ui.dp(this, 8), 0);
                row.addView(dot);
                TextView name = Ui.text(this, label.isEmpty() ? pkg : label, 13.5f, Ui.TEXT);
                row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                names.addView(row);
            }
            if (plan.length() > 5) names.addView(Ui.text(this, "+ " + (plan.length() - 5) + " more",
                    12.5f, Ui.FAINT));
        }

        LinearLayout buttons = Ui.row(this);
        android.widget.Button go = Ui.button(this, free ? "Undo: put the TV's home back" : "Clean my TV", true);
        go.setOnClickListener(v -> open(AnalyseActivity.class));
        buttons.addView(go, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.Button details = Ui.ghost(this, "Details");
        details.setOnClickListener(v -> open(AnalyseActivity.class));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = Ui.dp(this, 10);
        buttons.addView(details, lp);
        Ui.addWithTop(planCard, buttons, 14);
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
        return "free".equals(mode) ? Ui.ACCENT : Ui.DIM;
    }
}
