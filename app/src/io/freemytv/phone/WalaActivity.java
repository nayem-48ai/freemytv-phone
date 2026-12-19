package io.freemytv.phone;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/**
 * WalaTV on the TV in one place: install it, turn on the paid (ad-free) Key, hide its promo channel, and map the
 * Netflix button. Every action sends an op to Free My TV on the TV, which makes the change with root there; the phone
 * holds no WalaTV binary and runs no commands for the person.
 */
public class WalaActivity extends Screen {
    private static final int PICK = 31;
    private LinearLayout card;
    private TextView note;
    private JSONObject status;
    private boolean busy;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, null, false);
    }

    @Override Place place() {
        return Place.WALATV;
    }

    @Override void refresh() {
        if (busy) return;
        body.removeAllViews();
        String state = status == null ? "Checking…"
                : !status.optBoolean("installed", false) ? "Not installed"
                : status.optBoolean("paid", false) ? "Key active" : "Free key";
        header("WalaTV", state,
                status == null ? null : (!status.optBoolean("installed", false) ? "NOT ON TV"
                        : status.optBoolean("paid", false) ? "PREMIUM" : "FREE"),
                status != null && status.optBoolean("paid", false) ? 0xff06210f : 0xff94a4ae,
                status != null && status.optBoolean("paid", false) ? 0xff40cf8a : FixUi.tint(0xff94a4ae, 0.15f));
        lede("The live TV app on this TV. Free My TV's Netflix button can open it.");
        note = noteSlot();

        card = FixUi.card(this);
        body.addView(card, FixUi.full(this, 12));
        if (status == null) {
            card.addView(FixUi.hint(this, "Reading WalaTV on the TV…"));
            check();
        } else {
            paint();
        }
    }

    private void check() {
        Talk.onTv(this, tv -> {
            // WalaTV's activation lives in its private folder: ask for root first, which some TVs allow.
            tv.root();
            return tv.walatvStatus();
        }, new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject s) {
                if (!Talk.isShown(WalaActivity.this)) return;
                status = s;
                refresh();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(WalaActivity.this)) return;
                status = null;
                body.removeAllViews();
                header("WalaTV", "No answer");
                lede("The TV didn't answer just now.");
                LinearLayout c = FixUi.card(WalaActivity.this);
                c.addView(FixUi.hint(WalaActivity.this, message));
                body.addView(c, FixUi.full(WalaActivity.this, 12));
                Button again = FixUi.primary(WalaActivity.this, "Try again");
                again.setOnClickListener(v -> refresh());
                body.addView(again, FixUi.full(WalaActivity.this, 12));
            }
        });
    }

    private void paint() {
        card.removeAllViews();
        JSONObject s = status;
        if (s == null) return;
        boolean adb = s.optBoolean("adb", true);
        if (!adb) {
            card.addView(FixUi.strong(this, "The TV couldn't be reached", 18, 0xffe5695b));
            card.addView(FixUi.hint(this, s.optString("adbError", "unknown reason")));
            actions();
            return;
        }
        boolean installed = s.optBoolean("installed", false);
        boolean paid = s.optBoolean("paid", false);
        card.addView(FixUi.label(this, installed ? "On the TV" : "Not on the TV"));
        card.addView(FixUi.strong(this, installed ? "WalaTV is installed" : "WalaTV isn't installed", 17, 0xffeef5f1));
        String version = s.optString("versionName", "");
        card.addView(FixUi.hint(this, installed
                ? (version.isEmpty() ? "Installed." : "Installed, version " + version)
                : "Get it from walatv.top and install it on the TV from here."));

        if (installed) {
            FixUi.space(card, 12);
            card.addView(FixUi.row(this, paid ? "\u2714" : "\u25cb", paid ? 0xff40cf8a : 0xffe5b054,
                    paid ? "Paid Key is active" : "Free Key",
                    s.optBoolean("readable", false) ? "Plan: " + s.optString("plan", "free")
                            : "Root on the TV is needed to read the Key.", null));
            FixUi.divider(this, card);
            card.addView(FixUi.row(this, s.optBoolean("promoHidden", false) ? "\u2714" : "\u25cb",
                    s.optBoolean("promoHidden", false) ? 0xff40cf8a : 0xffe5b054,
                    s.optBoolean("promoHidden", false) ? "Promo channel hidden" : "Promo channel still showing",
                    "Hide it, and turn off auto-play and auto-fastest, with one tap below.", null));
        }
        actions();
    }

    private void actions() {
        boolean installed = status != null && status.optBoolean("installed", false);
        section(installed ? "Set it up" : "Get it on the TV");

        if (!installed) {
            LinearLayout get = FixUi.card(this);
            get.addView(FixUi.body(this, "The app comes from walatv.top. Download it here, then this phone installs it "
                    + "on the TV over its network debugging — nothing is built or stored in this app."));
            Button download = FixUi.primary(this, "Download and install on the TV");
            download.setOnClickListener(v -> open(DownloadActivity.class,
                    DownloadActivity.WHAT, DownloadActivity.WALATV));
            FixUi.addWithTop(get, download, 14);
            body.addView(get, FixUi.full(this, 12));
        } else {
            LinearLayout setup = FixUi.card(this);
            Button premium = FixUi.primary(this, "Activate premium (ad-free)");
            premium.setOnClickListener(v -> activate(Files.assetOrNull(this, Const.WALATV_ASSET)));
            setup.addView(premium);
            Button promo = FixUi.quiet(this, "Hide the promo channel");
            promo.setOnClickListener(v -> prefs());
            FixUi.addWithTop(setup, promo, 8);
            body.addView(setup, FixUi.full(this, 12));

            section("If you have your own Key");
            LinearLayout more = FixUi.sheet(this);
            more.addView(FixUi.row(this, "\u25b6", 0xffe5b054, "Choose an activation file…",
                    "Use your own WalaTV activation XML", () -> pick()));
            FixUi.divider(this, more);
            more.addView(FixUi.row(this, "\u21ba", 0xff5aa9ff, "Map the Netflix button again",
                    "Keep the Key that's already on the TV", () -> activate(null)));
            body.addView(more, FixUi.full(this, 12));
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

    private void pick() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, PICK);
        } catch (RuntimeException e) {
            Note.bar(this, "This phone has no file picker.");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        Talk.off(new Talk.Then<byte[]>() {
            @Override public void ok(byte[] bytes) {
                activate(bytes);
            }

            @Override public void failed(String message) {
                Note.bar(WalaActivity.this, message);
            }
        }, () -> Files.read(WalaActivity.this, uri, 256 * 1024));
    }

    /** Pushes the activation file (when one was given) and lets Free My TV do the rest on the TV. */
    private void activate(byte[] activation) {
        busy = true;
        note("Sending the activation to the TV…");
        Talk.onTv(this, tv -> {
            tv.root();
            return tv.walatvActivate(activation);
        }, new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject answer) {
                busy = false;
                if (!Talk.isShown(WalaActivity.this)) return;
                boolean ok = answer.optBoolean("ok", true);
                Note.bar(WalaActivity.this, ok ? "Activation sent. Reading WalaTV again…"
                        : answer.optString("error", "The TV didn't take it."));
                status = null;
                refresh();
            }

            @Override public void failed(String message) {
                busy = false;
                if (!Talk.isShown(WalaActivity.this)) return;
                note(message);
                Note.stay(WalaActivity.this, message);
            }
        });
    }

    /** Hides the promo channel on the TV (the same edit the computer tool does). */
    private void prefs() {
        busy = true;
        note("Hiding the promo channel on the TV…");
        Talk.onTv(this, tv -> {
            tv.root();
            return tv.walatvPrefs();
        }, new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject answer) {
                busy = false;
                if (!Talk.isShown(WalaActivity.this)) return;
                boolean ok = answer.optBoolean("ok", true);
                Note.bar(WalaActivity.this, ok ? (answer.optBoolean("changed", false)
                        ? "Promo channel hidden. Reading WalaTV again…" : "It was already hidden.")
                        : answer.optString("error", "The TV didn't take it."));
                status = null;
                refresh();
            }

            @Override public void failed(String message) {
                busy = false;
                if (!Talk.isShown(WalaActivity.this)) return;
                note(message);
                Note.stay(WalaActivity.this, message);
            }
        });
    }
}
