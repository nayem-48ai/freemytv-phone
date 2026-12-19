package io.freemytv.phone;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/**
 * Free My TV on the TV: whether it is installed, which version the release has, and one button that downloads the APK
 * from GitHub's release and installs it over ADB. The download is one bar that fills as bytes come (Progress), so the
 * person sees it move on a slow TV connection as well as a fast one.
 */
public class TvActivity extends Screen {
    private LinearLayout card;
    private int installed;
    private Updates.Release latest;
    private boolean checking;
    private Progress bar;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, "Free My TV on the TV", true);
    }

    @Override void refresh() {
        body.removeAllViews();

        LinearLayout hero = addHero(Ui.HERO[2]);
        hero.addView(Ui.overline(this, "Free My TV"));
        hero.addView(Ui.display(this, "On the TV"));
        hero.addView(Ui.text(this, "The clean-up itself. This phone only carries it to the TV and asks it to switch.",
                13.5f, Ui.DIM));

        card = Ui.card(this);
        body.addView(card, Ui.cardLp(this));

        Button check = Ui.ghost(this, "Check for a newer build");
        check.setOnClickListener(v -> {
            latest = null;
            installed = -1;
            refresh();
        });
        body.addView(check, Ui.cardLp(this));

        if (installed == 0 && latest == null && !checking) {
            check();
        } else {
            paint();
        }
    }

    private void check() {
        checking = true;
        card.removeAllViews();
        card.addView(Ui.body(this, "Reading the TV and GitHub's release…"));
        Talk.onTv(this, tv -> {
            int code = Updates.installedCode(tv.connection());
            return code;
        }, new Talk.Then<Integer>() {
            @Override public void ok(Integer code) {
                installed = code;
                look();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(TvActivity.this)) return;
                installed = -2;
                card.removeAllViews();
                card.addView(Ui.text(TvActivity.this, "The TV didn't answer", 16, Ui.DANGER));
                Ui.addBody(card, Ui.body(TvActivity.this, message));
                checking = false;
            }
        });
    }

    private void look() {
        Talk.off(new Talk.Then<Updates.Release>() {
            @Override public void ok(Updates.Release r) {
                latest = r;
                if (Talk.isShown(TvActivity.this)) finishCheck();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(TvActivity.this)) return;
                latest = null;
                checking = false;
                if (card == null) return;
                card.removeAllViews();
                card.addView(Ui.text(TvActivity.this, "GitHub couldn't be asked", 16, Ui.WARN));
                Ui.addBody(card, Ui.body(TvActivity.this, message));
            }
        }, Updates::latest);
    }

    private void finishCheck() {
        checking = false;
        if (installed == -1) return;
        if (!Talk.isShown(this)) return;
        paint();
    }

    private void paint() {
        if (card == null) return;
        card.removeAllViews();
        if (installed == -2) return;
        String have = installed == 0 ? "not installed" : "version code " + installed;
        card.addView(Ui.overline(this, "On the TV"));
        card.addView(Ui.display(this, installed == 0 ? "Not installed" : "Installed"));
        card.addView(Ui.body(this, installed == 0 ? "Free My TV isn't on the TV yet."
                : "Free My TV is on the TV, " + have + "."));

        if (latest == null) {
            if (checking) card.addView(Ui.body(this, "Checking GitHub's release…"));
            else card.addView(Ui.body(this, "GitHub's release couldn't be read. Check the connection and try again."));
        } else {
            boolean newer = installed == 0 || latest.code > installed;
            LinearLayout release = Ui.row(this);
            release.setPadding(0, Ui.dp(this, 12), 0, 0);
            release.addView(Ui.text(this, "GitHub's release: " + latest.version + " (" + latest.code + ")", 13.5f, Ui.DIM),
                    new LinearLayout.LayoutParams(0, -2, 1));
            release.addView(Ui.pill(this, newer ? "NEW" : "CURRENT", newer ? Ui.WARN : Ui.ACCENT,
                    Ui.tint(newer ? Ui.WARN : Ui.ACCENT, 0.14f)));
            card.addView(release);
            Button install = Ui.button(this, installed == 0 ? "Install Free My TV" : (newer ? "Update" : "Reinstall"), true);
            install.setOnClickListener(v -> install());
            Ui.addWithTop(card, install, 12);
        }

        // The bar and its line live here already, so an install updates them instead of rebuilding the screen.
        bar = new Progress(this);
        Ui.addWithTop(card, bar, 14);
        bar.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(this, 10)));
        bar.setVisibility(android.view.View.GONE);
    }

    private String line = "";

    private void install() {
        if (latest == null) return;
        bar.setVisibility(android.view.View.VISIBLE);
        bar.setPercent(0);
        Note.stay(this, "Downloading Free My TV from GitHub…");
        Talk.off(new Talk.Then<java.io.File>() {
            @Override public void ok(java.io.File apk) {
                if (!Talk.isShown(TvActivity.this)) return;
                Note.stay(TvActivity.this, "Downloaded. Installing on the TV…");
                push(apk);
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(TvActivity.this)) return;
                bar.setVisibility(android.view.View.GONE);
                Note.bar(TvActivity.this, "The download stopped: " + message);
            }
        }, () -> Updates.download(TvActivity.this, latest, (done, total) -> {
            int pct = total > 0 ? (int) Math.min(100, done * 100 / total) : -1;
            Talk.ui(() -> {
                if (bar != null) bar.setPercent(pct);
                if (bar != null && pct >= 0) Note.stay(TvActivity.this, "Downloading… " + pct + "% of "
                        + Updates.bytes(total));
            });
        }));
    }

    private void push(java.io.File apk) {
        Talk.onTv(this, tv -> Updates.installOnTv(tv.connection(), apk), new Talk.Then<String>() {
            @Override public void ok(String answer) {
                if (!Talk.isShown(TvActivity.this)) return;
                if (bar != null) bar.setPercent(100);
                Note.bar(TvActivity.this, "Installed on the TV.");
                installed = 0;
                check();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(TvActivity.this)) return;
                if (bar != null) bar.setVisibility(android.view.View.GONE);
                Note.stay(TvActivity.this, "The TV didn't take it: " + message);
            }
        });
    }
}
