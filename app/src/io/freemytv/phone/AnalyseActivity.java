package io.freemytv.phone;

import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The analysis and the switch: what the TV is, what Free My TV would turn off, and the one button that cleans or undoes.
 * Clean runs Free My TV's own switch on the TV, so the safety rules stay the TV app's, not a second copy here.
 */
public class AnalyseActivity extends Screen {
    private JSONObject status;
    private boolean working;
    private TextView state;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, null, false);
    }

    @Override Place place() {
        return Place.TV;
    }

    @Override void refresh() {
        if (working) return;
        body.removeAllViews();
        header("Your TV", status == null ? "Checking…"
                : ("free".equals(status.optString("mode")) ? "Free My TV" : "Original Home"),
                status == null ? null : ("free".equals(status.optString("mode")) ? "ON" : "OFF"),
                0xff40cf8a, FixUi.tint(0xff40cf8a, 0.15f));
        lede(status == null ? "Asking the TV what it has." : deviceLine());
        state = noteSlot();

        if (status == null) {
            LinearLayout card = FixUi.card(this);
            card.addView(FixUi.body(this, "Taking stock of the TV's apps, one by one…"));
            body.addView(card, FixUi.full(this, 12));
            analyse();
            return;
        }
        paint();
    }

    private String deviceLine() {
        String line = Talk.deviceLine(status);
        Store store = new Store(this);
        return line.isEmpty() ? store.host() + ":" + store.port() : line;
    }

    private void analyse() {
        Talk.onTv(this, tv -> tv.status(), new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject s) {
                if (!Talk.isShown(AnalyseActivity.this)) return;
                status = s;
                Store store = new Store(AnalyseActivity.this);
                store.setMode(s.optString("mode", ""));
                String device = Talk.deviceLine(s);
                if (!device.isEmpty()) store.setDevice(device);
                refresh();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(AnalyseActivity.this)) return;
                body.removeAllViews();
                header("Your TV", "No answer");
                lede("The TV didn't answer just now.");
                LinearLayout card = FixUi.card(AnalyseActivity.this);
                card.addView(FixUi.body(AnalyseActivity.this, message));
                Button again = FixUi.primary(AnalyseActivity.this, "Try again");
                again.setOnClickListener(v -> {
                    status = null;
                    refresh();
                });
                FixUi.addWithTop(card, again, 14);
                body.addView(card, FixUi.full(AnalyseActivity.this, 12));
                Button find = FixUi.quiet(AnalyseActivity.this, "Find the TV again");
                find.setOnClickListener(v -> open(ConnectActivity.class));
                body.addView(find, FixUi.full(AnalyseActivity.this, 12));
            }
        });
    }

    private void paint() {
        boolean adb = status.optBoolean("adb", true);
        String mode = status.optString("mode", "");
        boolean free = "free".equals(mode);

        section("What we found");
        LinearLayout facts = FixUi.sheet(this);
        facts.addView(FixUi.row(this, adb ? "\u2714" : "!", adb ? 0xff40cf8a : 0xffe5695b,
                adb ? "The TV answers" : "The TV's endpoint isn't answering",
                adb ? "Free My TV's remote endpoint is running." : status.optString("adbError", "Run Free My TV on the TV once."),
                null));
        FixUi.divider(this, facts);
        facts.addView(FixUi.row(this, free ? "\u25c9" : "\u25cb", free ? 0xff40cf8a : 0xff94a4ae,
                free ? "Free My TV is on" : "The TV's own Home",
                free ? "Home opens the new screen." : "Free My TV is not the Home screen right now.", null));
        FixUi.divider(this, facts);
        JSONArray disabled = status.optJSONArray("disabled");
        int off = disabled == null ? 0 : disabled.length();
        facts.addView(FixUi.row(this, "\u25a3", off > 0 ? 0xffe5b054 : 0xff94a4ae,
                off + (off == 1 ? " app is off" : " apps are off"),
                "What the last clean-up switched off.", null));
        body.addView(facts, FixUi.full(this, 12));

        JSONArray plan = status.optJSONArray("plan");
        int total = status.optInt("planTotal", plan == null ? 0 : plan.length());
        section(total == 0 ? "The plan" : "The plan: " + total + (total == 1 ? " app" : " apps"));

        LinearLayout list = FixUi.sheet(this);
        JSONObject labels = status.optJSONObject("names");
        if (plan == null || plan.length() == 0) {
            LinearLayout empty = FixUi.col(this);
            int p = FixUi.dp(this, 18);
            empty.setPadding(p, p, p, p);
            empty.addView(FixUi.strong(this, "Nothing to turn off", 17, 0xffeef5f1));
            empty.addView(FixUi.hint(this, "This TV has nothing Free My TV needs to switch off: either it is already "
                    + "clean, or it doesn't have the apps the clean-up knows about. Nothing was changed."));
            list.addView(empty);
        } else {
            for (int i = 0; i < plan.length(); i++) {
                JSONObject one = plan.optJSONObject(i);
                if (one == null) continue;
                String pkg = one.optString("pkg");
                String label = labels == null ? "" : labels.optString(pkg, "");
                boolean on = one.optBoolean("on", true);
                list.addView(FixUi.row(this, on ? "\u25a3" : "\u2714", on ? 0xffe5b054 : 0xff94a4ae,
                        label.isEmpty() ? pkg : label,
                        on ? (pkg.isEmpty() ? "On now; it would be turned off." : "On now; it would be turned off.")
                                : "Already off.",
                        null));
                if (i < plan.length() - 1) FixUi.divider(this, list);
            }
        }
        body.addView(list, FixUi.full(this, 12));

        JSONArray owners = status.optJSONArray("wifiOwners");
        if (owners != null && owners.length() > 0) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < owners.length(); i++) sb.append(sb.length() == 0 ? "" : ", ").append(owners.optString(i));
            LinearLayout keep = FixUi.card(this);
            keep.addView(FixUi.strong(this, "Kept on purpose", 16, 0xffeef5f1));
            keep.addView(FixUi.hint(this, "These own the TV's Wi-Fi or set it up, so Free My TV leaves them alone.\n" + sb));
            body.addView(keep, FixUi.full(this, 12));
        }

        Button action = FixUi.primary(this, free ? "Undo: put the TV's Home back" : "Clean my TV");
        action.setEnabled(adb);
        action.setOnClickListener(v -> switchTo(free ? "original" : "free"));
        body.addView(action, FixUi.full(this, 10));

        if (free) {
            TextView t = FixUi.hint(this, "Undo restores the apps the last clean-up turned off and gives the TV back its "
                    + "own Home. Nothing else on the TV changes.");
            t.setPadding(0, 0, 0, FixUi.dp(this, 8));
            body.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }

        LinearLayout feet = FixUi.row(this);
        Button again = FixUi.quiet(this, "Check again");
        again.setOnClickListener(v -> {
            status = null;
            refresh();
        });
        feet.addView(again, new LinearLayout.LayoutParams(0, -2, 1));
        Button find = FixUi.quiet(this, "Find the TV");
        find.setOnClickListener(v -> open(ConnectActivity.class));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = FixUi.dp(this, 10);
        feet.addView(find, lp);
        FixUi.addWithTop(body, feet, 12);
    }

    private void switchTo(String mode) {
        working = true;
        note(mode.equals("free") ? "Asking the TV to switch…" : "Asking the TV to put its Home back…");
        Talk.onTv(this, tv -> mode.equals("free") ? tv.clean() : tv.restore(), new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject answer) {
                working = false;
                if (!Talk.isShown(AnalyseActivity.this)) return;
                boolean free = "free".equals(mode);
                if (answer.optBoolean("already", false)) {
                    Note.bar(AnalyseActivity.this, "The TV was already there: nothing changed.");
                } else {
                    Note.bar(AnalyseActivity.this, free ? "The TV is switching to Free My TV. A few seconds…"
                            : "The TV is putting its Home back. A few seconds…");
                }
                new Store(AnalyseActivity.this).setMode(mode);
                status = null;
                refresh();
            }

            @Override public void failed(String message) {
                working = false;
                if (!Talk.isShown(AnalyseActivity.this)) return;
                note(message);
                Note.stay(AnalyseActivity.this, message);
            }
        });
    }
}
