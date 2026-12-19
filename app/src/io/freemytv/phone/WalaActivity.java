package io.freemytv.phone;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/**
 * WalaTV on the TV: is it installed, is its Key Active (paid), and the ad-free setup as one action. Reading the
 * activation needs root on the TV, so the status says so plainly instead of guessing when it can't see it.
 */
public class WalaActivity extends Screen {
    private static final int PICK = 31;
    private LinearLayout card;
    private JSONObject status;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, "WalaTV", true);
    }

    @Override void refresh() {
        body.removeAllViews();
        body.addView(Ui.title(this, "WalaTV"));
        Ui.add(body, Ui.body(this, "WalaTV is the live TV app on this TV, and Free My TV's Netflix button can open it."));
        card = Ui.card(this);
        body.addView(card, Ui.cardLp(this));
        if (status == null) check();
        else paint();
    }

    private void check() {
        card.removeAllViews();
        card.addView(Ui.body(this, "Reading WalaTV on the TV…"));
        Talk.onTv(this, tv -> {
            // WalaTV's activation lives in its private folder: ask for root first, which some Tvs allow.
            tv.root();
            return tv.walatvStatus();
        }, new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject s) {
                if (!Talk.isShown(WalaActivity.this)) return;
                status = s;
                paint();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(WalaActivity.this)) return;
                status = null;
                card.removeAllViews();
                card.addView(Ui.text(WalaActivity.this, "WalaTV couldn't be checked", 16, Ui.DANGER));
                Ui.add(card, Ui.body(WalaActivity.this, message));
                addButtons();
            }
        });
    }

    private void paint() {
        card.removeAllViews();
        JSONObject s = status;
        if (s == null) return;
        boolean adb = s.optBoolean("adb", true);
        if (!adb) {
            card.addView(Ui.text(this, "The TV couldn't be reached", 16, Ui.DANGER));
            Ui.add(card, Ui.body(this, s.optString("adbError", "unknown reason")));
            addButtons();
            return;
        }
        boolean installed = s.optBoolean("installed", false);
        boolean readable = s.optBoolean("readable", false);
        boolean paid = s.optBoolean("paid", false);

        LinearLayout head = Ui.row(this);
        head.addView(Ui.text(this, "WalaTV", 18, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(Ui.pill(this, !installed ? "NOT INSTALLED" : paid ? "KEY ACTIVE" : "FREE",
                !installed ? Ui.TEXT : paid ? Ui.ON_ACCENT : Ui.ON_ACCENT,
                !installed ? Ui.CARD_2 : paid ? Ui.ACCENT : Ui.WARN));
        card.addView(head);

        String version = s.optString("versionName", "");
        card.addView(Ui.body(this, installed ? ("Installed" + (version.isEmpty() ? "" : " · v" + version)) : "Not found on the TV."));

        if (installed) {
            if (readable) {
                String plan = s.optString("plan", "free");
                String key = s.optString("licenseKey", "");
                card.addView(Ui.body(this, "Plan: " + plan + (key.isEmpty() ? "" : " · key " + key)));
                if (paid) Ui.addBody(card, Ui.text(this, "This TV's WalaTV reports an active paid Key.", 13, Ui.ACCENT));
                else Ui.addBody(card, Ui.text(this, "The Key isn't active. Send an activation file below.", 13, Ui.WARN));
            } else {
                Ui.addBody(card, Ui.text(this, "The Key can't be read without root on the TV." +
                        (s.optString("hint").isEmpty() ? "" : " " + s.optString("hint")), 13, Ui.WARN));
            }
        }
        addButtons();
    }

    private void addButtons() {
        Button rescan = Ui.button(this, "Check again", true);
        rescan.setOnClickListener(v -> {
            status = null;
            check();
        });
        Ui.addWithTop(card, rescan, 14);

        boolean installed = status != null && status.optBoolean("installed", false);
        if (!installed) {
            // It isn't on the TV: the file comes from walatv.top's own page, downloaded here and sent over, so this
            // app carries no copy of WalaTV and nothing here needs updating when WalaTV does.
            Button get = Ui.button(this, "Get WalaTV on this phone", false);
            get.setOnClickListener(v -> open(DownloadActivity.class, DownloadActivity.WHAT, DownloadActivity.WALATV));
            Ui.addWithTop(card, get, 8);
            Ui.addBody(card, Ui.body(this, "Then send it to the TV from the Remote Buttons screen, or install it "
                    + "straight on the TV."));
            return;
        }

        Button activate = Ui.button(this, "Choose an activation file…", false);
        activate.setOnClickListener(v -> pick());
        Ui.addWithTop(card, activate, 8);
        Button setup = Ui.button(this, "Ad-free setup with the file I sent last time", false);
        setup.setOnClickListener(v -> activate(null));
        Ui.addWithTop(card, setup, 8);
    }

    private void pick() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, PICK);
        } catch (RuntimeException e) {
            Note.show(this, "This phone has no file picker.");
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
                Note.show(WalaActivity.this, message);
            }
        }, () -> Files.read(WalaActivity.this, uri, 256 * 1024));
    }

    /** Pushes the activation file (when one was picked) and points the remote's Netflix button at WalaTV. */
    private void activate(byte[] activation) {
        Talk.onTv(this, tv -> {
            JSONObject r;
            if (activation != null) {
                tv.root();
                r = tv.walatvActivate(activation);
            } else {
                r = tv.walatvStatus();
            }
            return r;
        }, new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject answer) {
                if (!Talk.isShown(WalaActivity.this)) return;
                if (activation != null) Note.show(WalaActivity.this, "Sent. Reading WalaTV again…");
                status = null;
                check();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(WalaActivity.this)) return;
                Note.show(WalaActivity.this, "The TV didn't take it: " + message + ". Root is needed for WalaTV's activation.");
            }
        });
    }
}
