package io.freemytv.phone;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The analysis and clean-up flow: show the TV, list what Free My TV would turn off, then clean or put the original home
 * back. Clean runs Free My TV's own switch on the TV, so the safety rules (Wi-Fi owners, the setup app, the watchdog,
 * the way back) are the TV app's, not a second copy here.
 */
public class AnalyseActivity extends Screen {
    private JSONObject status;
    private boolean working;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, null, false);
    }

    @Override Place place() {
        return Place.TV;
    }

    @Override void refresh() {
        body.removeAllViews();

        LinearLayout hero = addHero(Ui.HERO[0]);
        hero.addView(Ui.overline(this, "Analyse"));
        TextView title = Ui.display(this, status == null ? "Reading…" : stateWord(status));
        hero.addView(title);
        TextView line = Ui.text(this, status == null ? "Asking the TV what it has."
                : (Talk.deviceLine(status).isEmpty() ? "This TV" : Talk.deviceLine(status)), 13.5f, Ui.DIM);
        hero.addView(line);

        if (status == null) {
            LinearLayout card = progressCard("Taking stock of the TV's apps, one by one…");
            body.addView(card, Ui.cardLp(this));
            analyse();
            return;
        }
        paint();
    }

    private static String stateWord(JSONObject s) {
        String mode = s.optString("mode", "");
        if ("free".equals(mode)) return "Free My TV";
        if ("original".equals(mode)) return "Original home";
        return "No switch yet";
    }

    private void analyse() {
        Talk.onTv(this, tv -> tv.status(), new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject s) {
                if (!Talk.isShown(AnalyseActivity.this)) return;
                status = s;
                new Store(AnalyseActivity.this).setMode(s.optString("mode", ""));
                new Store(AnalyseActivity.this).setDevice(Talk.deviceLine(s));
                body.removeAllViews();
                refresh();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(AnalyseActivity.this)) return;
                body.removeAllViews();
                LinearLayout hero = addHero(Ui.HERO[3]);
                hero.addView(Ui.overline(AnalyseActivity.this, "Analyse"));
                hero.addView(Ui.display(AnalyseActivity.this, "No answer"));
                hero.addView(Ui.text(AnalyseActivity.this, "The TV didn't answer.", 13.5f, Ui.DIM));
                LinearLayout card = Ui.card(AnalyseActivity.this);
                card.addView(Ui.body(AnalyseActivity.this, message));
                Button again = Ui.button(AnalyseActivity.this, "Try again", true);
                again.setOnClickListener(v -> refresh());
                Ui.addWithTop(card, again, 14);
                body.addView(card, Ui.cardLp(AnalyseActivity.this));
                Button find = Ui.ghost(AnalyseActivity.this, "Find the TV again");
                find.setOnClickListener(v -> open(ConnectActivity.class));
                body.addView(find, Ui.cardLp(AnalyseActivity.this));
            }
        });
    }

    private void paint() {
        boolean adb = status.optBoolean("adb", false);
        String mode = status.optString("mode", "");
        boolean free = "free".equals(mode);

        // Where the TV stands: three short facts, each with its own dot, so the state reads at a glance.
        LinearLayout facts = Ui.list(this);
        facts.addView(fact("\u2714", adb ? Ui.ACCENT : Ui.DANGER,
                adb ? "The TV answers" : "The TV's ADB isn't reachable",
                adb ? "Its remote endpoint is there." : status.optString("adbError", "unknown reason")));
        Ui.insetDivider(this, facts);
        facts.addView(fact("\u25c9", free ? Ui.ACCENT : Ui.DIM,
                free ? "Free My TV is on" : "The TV's own home",
                free ? "Home opens the new screen." : "Free My TV is not the Home screen now."));
        Ui.insetDivider(this, facts);
        int disabled = status.optJSONArray("disabled") == null ? 0 : status.optJSONArray("disabled").length();
        facts.addView(fact("\u25a3", disabled > 0 ? Ui.WARN : Ui.DIM, disabled + " app" + (disabled == 1 ? "" : "s") + " off",
                "What the last clean-up switched off."));
        body.addView(facts, Ui.cardLp(this));

        if (status.optBoolean("busy", false) || !status.optString("busy", "").isEmpty()) {
            LinearLayout busy = Ui.card(this);
            busy.addView(Ui.text(this, "The TV is switching right now", 15, Ui.WARN));
            Ui.addBody(busy, Ui.body(this, "It asked for \"" + status.optString("busy") + "\". Give it a moment."));
            body.addView(busy, Ui.cardLp(this));
        }

        JSONArray plan = status.optJSONArray("plan");
        int total = status.optInt("planTotal", plan == null ? 0 : plan.length());
        Ui.add(body, Ui.section(this, total == 0 ? "Nothing to turn off" : "The plan: " + total + " to turn off"));
        LinearLayout list = Ui.list(this);
        JSONObject labels = status.optJSONObject("names");
        if (plan == null || plan.length() == 0) {
            LinearLayout empty = Ui.column(this);
            empty.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
            empty.addView(Ui.text(this, free ? "The TV is as clean as it gets" : "Nothing needs turning off", 15.5f, Ui.TEXT));
            empty.addView(Ui.body(this, "This TV has nothing Free My TV needs to turn off: either it is already clean, or it "
                    + "doesn't have the apps the clean-up knows about. Nothing was changed."));
            list.addView(empty);
        } else {
            for (int i = 0; i < plan.length(); i++) {
                JSONObject one = plan.optJSONObject(i);
                if (one == null) continue;
                String pkg = one.optString("pkg");
                String label = labels == null ? "" : labels.optString(pkg, "");
                boolean on = one.optBoolean("on", true);
                list.addView(fact(on ? "\u25a3" : "\u2714", on ? Ui.WARN : Ui.DIM,
                        label.isEmpty() ? pkg : label, on ? "On now; it would be turned off." : "Already off.",
                        label.isEmpty() ? null : pkg));
                if (i < plan.length() - 1) Ui.insetDivider(this, list);
            }
        }
        body.addView(list, Ui.cardLp(this));

        JSONArray owners = status.optJSONArray("wifiOwners");
        if (owners != null && owners.length() > 0) {
            LinearLayout keep = Ui.card(this);
            keep.addView(Ui.text(this, "Kept on purpose", 15, Ui.TEXT));
            keep.addView(Ui.body(this, "These apps own the TV's Wi-Fi (or are its setup app): turning them off could break "
                    + "Wi-Fi or setup, so Free My TV leaves them alone."));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < owners.length(); i++) sb.append(sb.length() == 0 ? "" : ", ").append(owners.optString(i));
            Ui.addBody(keep, Ui.text(this, sb.toString(), 12.5f, Ui.FAINT));
            body.addView(keep, Ui.cardLp(this));
        }

        android.widget.Button action = Ui.button(this, free ? "Undo: put the TV's home back" : "Clean my TV", true);
        action.setEnabled(adb && !working);
        action.setOnClickListener(v -> switchTo(free ? "original" : "free"));
        body.addView(action, Ui.cardLp(this));

        LinearLayout feet = Ui.row(this);
        Button again = Ui.ghost(this, "Check again");
        again.setEnabled(!working);
        again.setOnClickListener(v -> {
            status = null;
            refresh();
        });
        feet.addView(again, new LinearLayout.LayoutParams(0, -2, 1));
        Button find = Ui.ghost(this, "Find the TV");
        find.setOnClickListener(v -> open(ConnectActivity.class));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = Ui.dp(this, 10);
        feet.addView(find, lp);
        body.addView(feet);
    }

    /** One line in a list: a colored mark, a name and a quiet line under it. */
    private LinearLayout fact(String glyph, int color, String title, String hint) {
        return fact(glyph, color, title, hint, null);
    }

    private LinearLayout fact(String glyph, int color, String title, String hint, String packageName) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 13), Ui.dp(this, 16), Ui.dp(this, 13));
        row.addView(Ui.icon(this, glyph, color));
        LinearLayout words = Ui.column(this);
        TextView name = Ui.text(this, title, 15, Ui.TEXT);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(name);
        if (packageName != null) {
            TextView pkg = Ui.text(this, packageName, 11.5f, Ui.FAINT);
            words.addView(pkg);
        }
        words.addView(Ui.text(this, hint, 12.5f, Ui.DIM));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = Ui.dp(this, 14);
        row.addView(words, lp);
        return row;
    }

    private void switchTo(String mode) {
        working = true;
        Note.stay(this, mode.equals("free") ? "Asking the TV to switch…" : "Asking the TV to put its home back…");
        Talk.onTv(this, tv -> mode.equals("free") ? tv.clean() : tv.restore(), new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject answer) {
                if (!Talk.isShown(AnalyseActivity.this)) return;
                working = false;
                if (answer.optBoolean("already", false)) {
                    Note.bar(AnalyseActivity.this, "The TV is already there: nothing changed.");
                } else {
                    Note.bar(AnalyseActivity.this, "The TV is switching now. Hold on a few seconds…");
                }
                new Store(AnalyseActivity.this).setMode(mode);
                status = null;
                refresh();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(AnalyseActivity.this)) return;
                working = false;
                Note.stay(AnalyseActivity.this, message);
            }
        });
    }
}
