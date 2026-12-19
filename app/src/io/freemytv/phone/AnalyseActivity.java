package io.freemytv.phone;

import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The analysis and clean-up flow, the same one cleanyourtv has: show the TV, list what Free My TV would turn off,
 * then Clean My TV or put the original home back. Clean runs Free My TV's own switch on the TV, so the safety rules
 * (Wi-Fi owners, the setup app, the watchdog, the way back) are the TV app's, not a second copy here.
 */
public class AnalyseActivity extends Screen {
    private LinearLayout body2;
    private JSONObject status;
    private boolean working;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, "Analyse", true);
    }

    @Override void refresh() {
        body.removeAllViews();
        body.addView(Ui.title(this, "Analyse this TV"));
        body2 = Ui.column(this);
        body.addView(body2);
        if (status == null) analyse();
        else paint();
    }

    private void analyse() {
        body2.removeAllViews();
        body2.addView(progressCard("Reading what the TV has…"));
        statusLine("Looking at the packages on the TV, one by one.");
        Talk.onTv(this, tv -> tv.status(), new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject s) {
                if (!Talk.isShown(AnalyseActivity.this)) return;
                status = s;
                new Store(AnalyseActivity.this).setMode(s.optString("mode", ""));
                new Store(AnalyseActivity.this).setDevice(Talk.deviceLine(s));
                paint();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(AnalyseActivity.this)) return;
                body2.removeAllViews();
                LinearLayout card = Ui.card(AnalyseActivity.this);
                card.addView(Ui.text(AnalyseActivity.this, "The TV didn't answer", 17, Ui.DANGER));
                Ui.add(card, Ui.body(AnalyseActivity.this, message));
                Button again = Ui.button(AnalyseActivity.this, "Try again", true);
                again.setOnClickListener(v -> analyse());
                Ui.addWithTop(card, again, 14);
                body2.addView(card, Ui.cardLp(AnalyseActivity.this));
            }
        });
    }

    private void paint() {
        body2.removeAllViews();
        if (status == null) return;
        boolean adb = status.optBoolean("adb", false);
        String mode = status.optString("mode", "");

        LinearLayout head = Ui.card(this);
        TextView device = Ui.text(this, Talk.deviceLine(status).isEmpty() ? "This TV" : Talk.deviceLine(status), 18, Ui.TEXT);
        device.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        head.addView(device);
        String now = "free".equals(mode) ? "Free My TV is on now."
                : "original".equals(mode) ? "The TV's own home is on now." : "No switch has been made yet.";
        head.addView(Ui.body(this, now));
        if (!adb) {
            TextView e = Ui.text(this, "The TV's ADB isn't reachable: " + status.optString("adbError", "unknown reason"), 13, Ui.WARN);
            Ui.addBody(head, e);
        }
        if (status.optBoolean("busy", false) || !status.optString("busy", "").isEmpty()) {
            Ui.addBody(head, Ui.text(this, "The TV is working on a switch right now: " + status.optString("busy"), 13, Ui.WARN));
        }
        body2.addView(head, Ui.cardLp(this));

        JSONArray plan = status.optJSONArray("plan");
        int total = status.optInt("planTotal", plan == null ? 0 : plan.length());
        Ui.add(body2, Ui.section(this, total == 0 ? "Nothing to turn off" : "Would turn off " + total + " thing" + (total == 1 ? "" : "s")));
        LinearLayout list = Ui.card(this);
        if (plan == null || plan.length() == 0) {
            list.addView(Ui.body(this, "This TV has nothing Free My TV needs to turn off: either it is already clean, or it "
                    + "doesn't have the apps the clean-up knows about."));
        } else {
            for (int i = 0; i < plan.length(); i++) {
                JSONObject one = plan.optJSONObject(i);
                if (one == null) continue;
                LinearLayout row = Ui.settingRow(this);
                TextView name = Ui.text(this, one.optString("pkg"), 14, Ui.TEXT);
                row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                boolean on = one.optBoolean("on", true);
                row.addView(Ui.pill(this, on ? "ON" : "OFF", on ? Ui.ACCENT : Ui.DIM, Ui.CARD_2));
                list.addView(row);
                if (i < plan.length() - 1) Ui.divider(this, list);
            }
        }
        body2.addView(list, Ui.cardLp(this));

        JSONArray owners = status.optJSONArray("wifiOwners");
        if (owners != null && owners.length() > 0) {
            LinearLayout keep = Ui.card(this);
            keep.addView(Ui.text(this, "Kept on purpose", 15, Ui.TEXT));
            keep.addView(Ui.body(this, "These apps are the TV's Wi-Fi owners (or the setup app): turning them off could break "
                    + "Wi-Fi or setup, so Free My TV leaves them."));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < owners.length(); i++) sb.append(sb.length() == 0 ? "" : "\n").append("· ").append(owners.optString(i));
            Ui.addBody(keep, Ui.text(this, sb.toString(), 13, Ui.DIM));
            body2.addView(keep, Ui.cardLp(this));
        }

        boolean free = "free".equals(mode);
        Button action = Ui.button(this, free ? "Put the original home back" : "Clean my TV (turn those off)", true);
        action.setEnabled(adb && !working);
        action.setOnClickListener(v -> switchTo(free ? "original" : "free"));
        Ui.addWithTop(body2, action, 8);
        if (adb) {
            Button again = Ui.button(this, "Check again", false);
            again.setOnClickListener(v -> {
                status = null;
                analyse();
            });
            Ui.addWithTop(body2, again, 8);
        }
    }

    private void switchTo(String mode) {
        working = true;
        Note.show(this, mode.equals("free") ? "Asking the TV to switch…" : "Asking the TV to put its home back…");
        Talk.onTv(this, tv -> mode.equals("free") ? tv.clean() : tv.restore(), new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject answer) {
                if (!Talk.isShown(AnalyseActivity.this)) return;
                working = false;
                if (answer.optBoolean("already", false)) {
                    Note.show(AnalyseActivity.this, "The TV is already there.");
                } else {
                    Note.show(AnalyseActivity.this, "The TV is switching now. This screen will show it when it's done.");
                }
                new Store(AnalyseActivity.this).setMode(mode);
                status = null;
                analyse();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(AnalyseActivity.this)) return;
                working = false;
                Note.show(AnalyseActivity.this, message);
            }
        });
    }
}
