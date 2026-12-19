package io.freemytv.phone;

import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Home, in the shape of Clean Your TV's first screen: the TV's name and state at the top, then one card that says what
 * the clean-up would do, one green button that does it, and rows for the other places. Everything on this page has one
 * obvious next step; the detail lives behind the row a person taps.
 */
public class MainActivity extends Screen {
    private LinearLayout planCard;
    private TextView line;
    private boolean checking;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, null, false);
    }

    @Override Place place() {
        return Place.HOME;
    }

    @Override void refresh() {
        body.removeAllViews();
        Store store = new Store(this);
        boolean known = !store.host().isEmpty();

        LinearLayout head = FixUi.row(this);
        head.setPadding(0, FixUi.dp(this, 16), 0, FixUi.dp(this, 6));
        LinearLayout words = FixUi.col(this);
        words.addView(FixUi.label(this, known ? "This phone's TV" : "Free My TV"));
        String name = !known ? "No TV yet" : (store.device().isEmpty() ? store.host() : store.device());
        TextView title = FixUi.big(this, name);
        title.setSingleLine(false);
        words.addView(title);
        head.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        if (known) {
            String mode = store.mode();
            TextView pill = FixUi.pill(this, pillFor(mode), modeColor(mode),
                    FixUi.tint(modeColor(mode), 0.15f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = FixUi.dp(this, 8);
            head.addView(pill, lp);
        }
        body.addView(head, new LinearLayout.LayoutParams(-1, -2));

        line = FixUi.hint(this, known
                ? (store.host() + ":" + store.port() + (modeText(store.mode()).isEmpty() ? "" : " · " + modeText(store.mode())))
                : "Free My TV runs on the TV; this phone finds it, checks it and switches it from here.");
        body.addView(line, new LinearLayout.LayoutParams(-1, -2));
        FixUi.space(body, 16);

        if (!known) {
            startCard();
            placesCard(false);
            return;
        }

        planCard = FixUi.card(this);
        body.addView(planCard, FixUi.full(this, 12));
        planCard.addView(FixUi.label(this, "The clean-up"));
        planCard.addView(FixUi.big(this, "Checking…"));
        planCard.addView(FixUi.hint(this, "Asking the TV what it has…"));
        planCard.setMinimumHeight(FixUi.dp(this, 0));

        placesCard(true);

        TextView foot = FixUi.hint(this, "Free My TV Phone " + versionName() + " · installed by you, built by GitHub Actions.");
        foot.setPadding(0, FixUi.dp(this, 22), 0, FixUi.dp(this, 4));
        body.addView(foot, new LinearLayout.LayoutParams(-1, -2));

        if (!checking) check();
    }

    /** First run: one big button, because there is exactly one thing to do. */
    private void startCard() {
        LinearLayout card = FixUi.card(this);
        card.addView(FixUi.label(this, "Start here"));
        card.addView(FixUi.strong(this, "Find your TV", FixUi.H2, 0xffeef5f1));
        FixUi.addWithTop(card, FixUi.body(this, "Put the TV and this phone on the same Wi-Fi, turn on network "
                + "debugging in the TV's settings, then let this phone look for it."), 8);
        Button find = FixUi.primary(this, "Find my TV");
        find.setOnClickListener(v -> open(ConnectActivity.class));
        FixUi.addWithTop(card, find, 16);
        body.addView(card, FixUi.full(this, 12));
    }

    private void placesCard(boolean ready) {
        section("Do more");
        LinearLayout sheet = FixUi.sheet(this);
        sheet.addView(FixUi.row(this, "\u25b6", 0xffe5b054, "WalaTV key",
                ready ? "Is its paid key active on this TV?" : "Find the TV first",
                ready ? () -> open(WalaActivity.class) : null));
        FixUi.divider(this, sheet);
        sheet.addView(FixUi.row(this, "\u2699", 0xffb48cf2, "Home Settings",
                ready ? "Top buttons, currency, wallpaper, remote buttons" : "Find the TV first",
                ready ? () -> open(SettingsActivity.class) : null));
        FixUi.divider(this, sheet);
        sheet.addView(FixUi.row(this, "\u25a4", 0xffef7ba8, "Looks",
                "Wallpapers made for this TV, kept on the phone", () -> open(LooksActivity.class)));
        body.addView(sheet, FixUi.full(this, 12));

        section("This phone");
        LinearLayout phone = FixUi.sheet(this);
        phone.addView(FixUi.row(this, "\u2193", 0xff5aa9ff, "Updates",
                "Get the newest build from its GitHub release", () -> open(DownloadActivity.class,
                        DownloadActivity.WHAT, DownloadActivity.PHONE)));
        if (ready) {
            FixUi.divider(this, phone);
            phone.addView(FixUi.row(this, "\u25a3", 0xff40cf8a, "Find a different TV",
                    "Scan the Wi-Fi again, or type its address", () -> open(ConnectActivity.class)));
        }
        body.addView(phone, FixUi.full(this, 12));
    }

    /** Reads the TV: its state and what it would turn off. */
    private void check() {
        checking = true;
        Talk.onTv(this, tv -> tv.status(), new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject answer) {
                checking = false;
                if (!Talk.isShown(MainActivity.this)) return;
                Store store = new Store(MainActivity.this);
                String device = Talk.deviceLine(answer);
                if (!device.isEmpty()) store.setDevice(device);
                store.setMode(answer.optString("mode", ""));
                store.setLastCheck(System.currentTimeMillis());
                paintPlan(answer);
            }

            @Override public void failed(String message) {
                checking = false;
                if (!Talk.isShown(MainActivity.this)) return;
                paintUnreachable(message);
            }
        });
    }

    private void paintPlan(JSONObject answer) {
        if (planCard == null) return;
        planCard.removeAllViews();
        int total = answer.optInt("planTotal", 0);
        boolean free = "free".equals(answer.optString("mode", ""));
        boolean adb = answer.optBoolean("adb", true);

        planCard.addView(FixUi.label(this, "The clean-up"));
        if (!adb) {
            planCard.addView(FixUi.big(this, "No access"));
            planCard.addView(FixUi.hint(this, "The TV is reachable, but Free My TV's remote endpoint can't run: "
                    + answer.optString("adbError", "run it on the TV once.")));
            paintUnreachableAction();
            return;
        }
        if (total == 0) {
            planCard.addView(FixUi.big(this, "Nothing to turn off"));
            planCard.addView(FixUi.hint(this, free
                    ? "Free My TV is on and this TV has nothing left to switch off. That is the finished state."
                    : "This TV has nothing Free My TV needs to turn off. Switch it on to give the TV its new Home screen."));
        } else {
            planCard.addView(FixUi.big(this, total + (total == 1 ? " app to turn off" : " apps to turn off")));
            planCard.addView(FixUi.hint(this, "Free My TV would switch these off to free the TV's Home button."));
            LinearLayout names = FixUi.col(this);
            JSONArray plan = answer.optJSONArray("plan");
            JSONObject labels = answer.optJSONObject("names");
            if (plan != null) {
                for (int i = 0; i < Math.min(plan.length(), 4); i++) {
                    JSONObject one = plan.optJSONObject(i);
                    if (one == null) continue;
                    String pkg = one.optString("pkg");
                    String label = labels == null ? "" : labels.optString(pkg, "");
                    TextView t = FixUi.text(this, "· " + (label.isEmpty() ? pkg : label), 14, 0xffc9d5da);
                    t.setPadding(0, FixUi.dp(this, 2), 0, 0);
                    names.addView(t);
                }
                if (plan.length() > 4) names.addView(FixUi.hint(this, "+ " + (plan.length() - 4) + " more"));
            }
            FixUi.addWithTop(planCard, names, 8);
        }

        Button go = FixUi.primary(this, free ? "Undo: put the TV's Home back" : "Clean my TV");
        go.setOnClickListener(v -> open(AnalyseActivity.class));
        FixUi.addWithTop(planCard, go, 16);

        Button details = FixUi.quiet(this, "See the details");
        details.setOnClickListener(v -> open(AnalyseActivity.class));
        FixUi.addWithTop(planCard, details, 8);

        TextView foot = FixUi.hint(this, "Clean runs Free My TV's own switch on the TV. Its rules (Wi-Fi, setup app, "
                + "watchdog, the way back) apply exactly as they do on the TV's own screen.");
        FixUi.addWithTop(planCard, foot, 14);
    }

    private void paintUnreachable(String message) {
        if (planCard == null) return;
        planCard.removeAllViews();
        planCard.addView(FixUi.label(this, "The clean-up"));
        planCard.addView(FixUi.big(this, "Can't reach it"));
        planCard.addView(FixUi.hint(this, message));
        paintUnreachableAction();
    }

    private void paintUnreachableAction() {
        Button find = FixUi.primary(this, "Find the TV again");
        find.setOnClickListener(v -> open(ConnectActivity.class));
        FixUi.addWithTop(planCard, find, 16);
    }

    private static String modeText(String mode) {
        if ("free".equals(mode)) return "Free My TV is on";
        if ("original".equals(mode)) return "Original Home";
        return "";
    }

    private static String pillFor(String mode) {
        if ("free".equals(mode)) return "FREE MY TV";
        if ("original".equals(mode)) return "ORIGINAL";
        return "NOT CHECKED";
    }

    private static int modeColor(String mode) {
        if ("free".equals(mode)) return 0xff40cf8a;
        return 0xff94a4ae;
    }
}
