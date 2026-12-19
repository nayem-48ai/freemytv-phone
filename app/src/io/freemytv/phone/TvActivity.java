package io.freemytv.phone;

import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/**
 * Free My TV on the TV, as one card: whether it is there, which version, and one button that downloads the release APK
 * and installs it over ADB. Every step shows its own line, so a slow download reads as progress rather than a freeze.
 */
public class TvActivity extends Screen {
    private LinearLayout card;
    private Progress bar;
    private TextView line;
    private int installed = -1;
    private Updates.Release latest;
    private boolean working;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, "Free My TV on the TV", true);
    }

    @Override void refresh() {
        body.removeAllViews();
        header("Free My TV", "On the TV");
        lede("The clean-up itself lives on the TV. This phone carries the newest build to it and asks it to install.");

        card = FixUi.card(this);
        body.addView(card, FixUi.full(this, 12));
        line = noteSlot();
        bar = new Progress(this);
        bar.setVisibility(android.view.View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, FixUi.dp(this, 10));
        lp.topMargin = FixUi.dp(this, 12);
        body.addView(bar, lp);

        Button again = FixUi.quiet(this, "Check the TV and GitHub again");
        again.setOnClickListener(v -> {
            installed = -1;
            latest = null;
            refresh();
        });
        FixUi.addWithTop(body, again, 14);

        check();
    }

    private void check() {
        card.removeAllViews();
        card.addView(FixUi.hint(this, "Reading the TV and GitHub's release…"));
        Talk.onTv(this, tv -> Updates.installedCode(tv.connection()), new Talk.Then<Integer>() {
            @Override public void ok(Integer code) {
                installed = code == null ? -1 : code;
                look();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(TvActivity.this)) return;
                installed = -2;
                card.removeAllViews();
                card.addView(FixUi.strong(TvActivity.this, "The TV didn't answer", 18, 0xffe5695b));
                card.addView(FixUi.hint(TvActivity.this, message));
                Button find = FixUi.primary(TvActivity.this, "Find the TV");
                find.setOnClickListener(v -> open(ConnectActivity.class));
                FixUi.addWithTop(card, find, 14);
            }
        });
    }

    private void look() {
        Talk.off(new Talk.Then<Updates.Release>() {
            @Override public void ok(Updates.Release r) {
                latest = r;
                if (Talk.isShown(TvActivity.this)) paint();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(TvActivity.this)) return;
                latest = null;
                paint();
                note("GitHub's release couldn't be read: " + message);
            }
        }, Updates::latest);
    }

    private void paint() {
        card.removeAllViews();
        if (installed == -2) return;
        card.addView(FixUi.label(this, "On the TV"));
        if (installed == 0) {
            card.addView(FixUi.big(this, "Not installed"));
            card.addView(FixUi.hint(this, "Free My TV isn't on the TV yet. Install it once; after that this screen updates it."));
        } else {
            card.addView(FixUi.big(this, "Installed"));
            card.addView(FixUi.hint(this, "Free My TV is on the TV, version code " + installed + "."));
        }

        if (latest == null) {
            if (line != null && line.getText().length() == 0) note("Waiting for GitHub's release…");
            return;
        }
        boolean newer = installed == 0 || latest.code > installed;
        LinearLayout release = FixUi.row(this);
        release.setPadding(0, FixUi.dp(this, 12), 0, 0);
        release.addView(FixUi.strong(this, "GitHub: " + latest.version, 15, 0xffeef5f1),
                new LinearLayout.LayoutParams(0, -2, 1));
        release.addView(FixUi.pill(this, newer ? "NEWER" : "CURRENT", newer ? 0xff06210f : 0xff94a4ae,
                newer ? 0xffe5b054 : FixUi.tint(0xff94a4ae, 0.16f)));
        card.addView(release);

        Button install = FixUi.primary(this, installed == 0 ? "Install Free My TV on the TV"
                : (newer ? "Update the TV to " + latest.version : "Reinstall " + latest.version));
        install.setOnClickListener(v -> install());
        FixUi.addWithTop(card, install, 14);
    }

    private void install() {
        if (latest == null || working) return;
        working = true;
        bar.setVisibility(android.view.View.VISIBLE);
        bar.setPercent(0);
        note("Downloading from GitHub…");
        Talk.off(new Talk.Then<java.io.File>() {
            @Override public void ok(java.io.File apk) {
                if (!Talk.isShown(TvActivity.this)) return;
                note("Downloaded. Sending it to the TV and installing…");
                push(apk);
            }

            @Override public void failed(String message) {
                working = false;
                if (!Talk.isShown(TvActivity.this)) return;
                bar.setVisibility(android.view.View.GONE);
                note("The download stopped: " + message);
            }
        }, () -> Updates.download(this, latest, (done, total) -> {
            int pct = total > 0 ? (int) Math.min(100, done * 100 / total) : -1;
            Talk.ui(() -> {
                if (bar == null) return;
                bar.setPercent(pct);
                if (pct >= 0) note("Downloading… " + pct + "% of " + Updates.bytes(total));
            });
        }));
    }

    private void push(java.io.File apk) {
        Talk.onTv(this, tv -> Updates.installOnTv(tv.connection(), apk), new Talk.Then<String>() {
            @Override public void ok(String answer) {
                working = false;
                if (!Talk.isShown(TvActivity.this)) return;
                bar.setPercent(100);
                Note.bar(TvActivity.this, "Installed on the TV.");
                note("Installed. Reading the TV again…");
                installed = -1;
                latest = null;
                check();
            }

            @Override public void failed(String message) {
                working = false;
                if (!Talk.isShown(TvActivity.this)) return;
                bar.setVisibility(android.view.View.GONE);
                note("The TV didn't take it: " + message);
            }
        });
    }
}
