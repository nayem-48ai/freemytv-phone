package io.freemytv.phone;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

/**
 * Free My TV on the TV itself: what version is installed, the newest one on GitHub, and install or update it through
 * this phone's ADB connection — so a TV that isn't rooted gets the app and its updates without a cable or a computer.
 */
public class TvActivity extends Screen {
    private LinearLayout card;
    private TextView line, detail;
    private Button install;
    private Progress bar;
    private int installed;
    private Updates.Release latest;
    private boolean checking;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, "Free My TV on the TV", true);
    }

    @Override void refresh() {
        body.removeAllViews();
        body.addView(Ui.title(this, "Free My TV on the TV"));
        Ui.add(body, Ui.body(this, "The TV runs Free My TV, which does the cleaning. This app installs and updates it; "
                + "nothing is built on the phone."));

        card = Ui.card(this);
        LinearLayout head = Ui.row(this);
        line = Ui.text(this, "Checking…", 17, Ui.TEXT);
        line.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        head.addView(line, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(head);
        detail = Ui.body(this, "");
        Ui.addBody(card, detail);
        bar = new Progress(this);
        bar.setVisibility(android.view.View.GONE);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 8));
        barLp.topMargin = Ui.dp(this, 14);
        card.addView(bar, barLp);
        install = Ui.button(this, "Install Free My TV", true);
        install.setOnClickListener(v -> install());
        Ui.addWithTop(card, install, 14);
        Ui.addWithTop(body, card, 14);

        if (!checking) check();
    }

    private void check() {
        checking = true;
        line.setText("Checking the TV and GitHub…");
        detail.setText("");
        install.setEnabled(false);
        Talk.onTv(this, tv -> (Object) Updates.installedCode(tv.connection()), new Talk.Then<Object>() {
            @Override public void ok(Object value) {
                if (!Talk.isShown(TvActivity.this)) return;
                installed = ((Number) value).intValue();
                finishCheck();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(TvActivity.this)) return;
                installed = -1;
                line.setText("The TV couldn't be reached");
                detail.setText(message);
                checking = false;
                install.setOnClickListener(v -> install());
                install.setEnabled(true);
                install.setText("Try again");
            }
        });
        Talk.off(new Talk.Then<Updates.Release>() {
            @Override public void ok(Updates.Release r) {
                latest = r;
                if (Talk.isShown(TvActivity.this)) finishCheck();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(TvActivity.this)) return;
                latest = null;
                detail.setText(detail.getText() + (detail.getText().length() > 0 ? "\n" : "") + "GitHub: " + message);
                checking = false;
                install.setText(installed == 0 ? "Install Free My TV" : "Update");
                install.setOnClickListener(v -> install());
                install.setEnabled(false);
            }
        }, Updates::latest);
    }

    private void finishCheck() {
        checking = false;
        if (installed == -1) return;
        String have = installed == 0 ? "not installed" : "version code " + installed;
        if (latest == null) {
            line.setText(installed == 0 ? "Not installed on the TV" : "Installed on the TV");
            install.setText(installed == 0 ? "Install Free My TV" : "Update");
            install.setEnabled(true);
            return;
        }
        String newest = "Free My TV " + latest.version + " (" + latest.code + ")";
        boolean behind = installed < latest.code;
        line.setText(installed == 0 ? "Not installed on the TV" : behind ? "An update is ready" : "Up to date");
        detail.setText("On the TV: " + have + ". Newest on GitHub: " + newest + ".");
        install.setText(installed == 0 ? "Install " + newest : behind ? "Update to " + latest.version : "Reinstall " + latest.version);
        install.setEnabled(true);
        install.setOnClickListener(v -> install());
    }

    private void install() {
        if (latest == null) {
            check();
            return;
        }
        install.setEnabled(false);
        bar.setVisibility(android.view.View.VISIBLE);
        bar.setPercent(0);
        line.setText("Downloading " + latest.version + "…");
        detail.setText("From GitHub's release, over Wi-Fi. Nothing is built on this phone.");
        Talk.off(new Talk.Then<File>() {
            @Override public void ok(File apk) {
                if (!Talk.isShown(TvActivity.this)) return;
                send(apk);
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(TvActivity.this)) return;
                line.setText("The download failed");
                detail.setText(message);
                bar.setVisibility(android.view.View.GONE);
                install.setEnabled(true);
            }
        }, () -> Updates.download(this, latest, (done, total) -> {
            int percent = total > 0 ? (int) (100 * done / Math.max(1, total)) : -1;
            String both = total > 0 ? Updates.bytes(done) + " of " + Updates.bytes(total) : Updates.bytes(done) + "…";
            Talk.ui(() -> {
                if (!Talk.isShown(TvActivity.this)) return;
                bar.setPercent(percent);
                detail.setText("From GitHub's release, over Wi-Fi · " + both);
            });
        }));
    }

    private void send(File apk) {
        line.setText("Installing on the TV…");
        detail.setText("Sending " + Updates.bytes(apk.length()) + " to the TV; the TV may ask about installing from this phone.");
        bar.setPercent(100);   // the download's done; the bar holds at its end while the TV takes it
        Talk.onTv(this, tv -> Updates.installOnTv(tv.connection(), apk), new Talk.Then<String>() {
            @Override public void ok(String ignored) {
                if (!Talk.isShown(TvActivity.this)) return;
                line.setText("Installed");
                bar.setVisibility(android.view.View.GONE);
                Note.show(TvActivity.this, "Free My TV is installed on the TV.");
                check();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(TvActivity.this)) return;
                line.setText("The TV didn't install it");
                detail.setText(message + "\n\nIf it says a signature doesn't match, uninstall the old Free My TV on the TV once.");
                bar.setVisibility(android.view.View.GONE);
                install.setEnabled(true);
            }
        });
    }
}
