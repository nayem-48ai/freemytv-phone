package io.freemytv.phone;

import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

/**
 * One screen for getting an app onto this phone from its release: Free My TV Phone's own updates, WalaTV from its
 * site, or anything else this app publishes. It looks the newest version up, downloads it with a filling bar, and hands
 * it to Android's installer — nothing is compiled here, and no address is typed into the app: it comes from the
 * release (or the page that names the file).
 */
public class DownloadActivity extends Screen {
    /** What the screen is for: set as an Intent extra before it starts. */
    static final String WHAT = "what";
    static final String PHONE = "phone";
    static final String WALATV = "walatv";

    private String what;
    private LinearLayout card;
    private TextView line, detail;
    private Button go;
    private Progress bar;
    private boolean working;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        what = getIntent().getStringExtra(WHAT);
        if (what == null) what = PHONE;
        String title = PHONE.equals(what) ? "Update this phone" : "WalaTV";
        setUp(this, title, true);
        body.removeAllViews();
        body.addView(Ui.title(this, title));
        String blurb = PHONE.equals(what)
                ? "Free My TV Phone's newest build, from this app's GitHub release. It is made by GitHub Actions; nothing is built here."
                : "WalaTV from walatv.top: its app for watching on this phone, or for a copy to send to the TV.";
        Ui.add(body, Ui.body(this, blurb));

        card = Ui.card(this);
        LinearLayout head = Ui.row(this);
        line = Ui.text(this, "Looking up the newest one…", 17, Ui.TEXT);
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
        go = Ui.button(this, PHONE.equals(what) ? "Download and update" : "Download WalaTV", true);
        go.setOnClickListener(v -> start());
        Ui.addWithTop(card, go, 14);
        body.addView(card, Ui.cardLp(this));

        Ui.space(this, body, 12);
        body.addView(Ui.body(this, "Android asks before it installs anything. The download happens on this phone; the "
                + "file is the release's own, not a copy made here."));

        look();
    }

    @Override void refresh() {
        // Nothing to rebuild on resume: the screen was set up in onCreate, and a download keeps going.
    }

    /** What the newest build is, without downloading it. */
    private void look() {
        if (working) return;
        working = true;
        go.setEnabled(false);
        if (PHONE.equals(what)) {
            Talk.off(new Talk.Then<Updates.Release>() {
                @Override public void ok(Updates.Release r) {
                    if (!Talk.isShown(DownloadActivity.this)) return;
                    working = false;
                    int mine = Updates.thisApp(DownloadActivity.this);
                    boolean newer = r.code > mine;
                    line.setText(newer ? "A newer build is out" : "This phone has the newest build");
                    detail.setText("On this phone: " + mine + ". On GitHub: " + r.version + " (" + r.code + ")"
                            + (r.bytes > 0 ? ", " + Updates.bytes(r.bytes) : "") + ".");
                    go.setText(newer ? "Update to " + r.version : "Download " + r.version + " again");
                    go.setEnabled(true);
                }

                @Override public void failed(String message) {
                    if (!Talk.isShown(DownloadActivity.this)) return;
                    working = false;
                    line.setText("GitHub couldn't be asked");
                    detail.setText(message);
                    go.setText("Try again");
                    go.setEnabled(true);
                    go.setOnClickListener(v -> look());
                }
            }, Updates::phoneLatest);
        } else {
            Talk.off(new Talk.Then<Updates.Asset>() {
                @Override public void ok(Updates.Asset a) {
                    if (!Talk.isShown(DownloadActivity.this)) return;
                    working = false;
                    line.setText("WalaTV is on walatv.top");
                    detail.setText("The newest file on the site" + (a.bytes > 0 ? ", " + Updates.bytes(a.bytes) : "")
                            + ". Install it here, or keep the file to send to the TV.");
                    go.setText("Download WalaTV");
                    go.setEnabled(true);
                }

                @Override public void failed(String message) {
                    if (!Talk.isShown(DownloadActivity.this)) return;
                    working = false;
                    line.setText("walatv.top couldn't be read");
                    detail.setText(message + "\nOpen walatv.top in a browser once, then try again.");
                    go.setText("Try again");
                    go.setEnabled(true);
                    go.setOnClickListener(v -> look());
                }
            }, Updates::walatv);
        }
    }

    /** Downloads it (bar filling as it comes), then installs it where the person asked: on the TV for WalaTV. */
    private void start() {
        // A download that already succeeded stays on the phone: use it instead of asking for it again and again.
        if (WALATV.equals(what)) {
            File saved = Updates.phoneFile(this, Const.WALATV_FILE);
            if (saved.isFile() && saved.length() > 256 * 1024) {
                line.setText("WalaTV is on this phone");
                detail.setText(Updates.bytes(saved.length()) + " from the last download. Installing it on the TV now.");
                bar.setVisibility(android.view.View.VISIBLE);
                install(saved);
                return;
            }
        }
        working = true;
        go.setEnabled(false);
        bar.setVisibility(android.view.View.VISIBLE);
        bar.setPercent(0);
        line.setText(PHONE.equals(what) ? "Downloading the update…" : "Downloading WalaTV…");
        detail.setText("From its own release over Wi-Fi.");
        if (PHONE.equals(what)) {
            Talk.off(new Talk.Then<File>() {
                @Override public void ok(File apk) {
                    if (!Talk.isShown(DownloadActivity.this)) return;
                    install(apk);
                }

                @Override public void failed(String message) {
                    if (!Talk.isShown(DownloadActivity.this)) return;
                    failed(message);
                }
            }, () -> {
                Updates.Release r = Updates.phoneLatest();
                File out = Updates.phoneFile(this, Const.PHONE_FILE);
                return Updates.fetch(this, r.url, r.bytes, out, this::show);
            });
        } else {
            Talk.off(new Talk.Then<File>() {
                @Override public void ok(File apk) {
                    if (!Talk.isShown(DownloadActivity.this)) return;
                    install(apk);
                }

                @Override public void failed(String message) {
                    if (!Talk.isShown(DownloadActivity.this)) return;
                    failed(message);
                }
            }, () -> {
                Updates.Asset a = Updates.walatv();
                File out = Updates.phoneFile(this, Const.WALATV_FILE);
                return Updates.fetch(this, a.url, a.bytes, out, this::show);
            });
        }
    }

    /** From the lane's thread: the bar and the words move together, small updates and nothing else. */
    private void show(long done, long total) {
        int percent = total > 0 ? (int) (100 * done / Math.max(1, total)) : -1;
        String text = total > 0
                ? Updates.bytes(done) + " of " + Updates.bytes(total)
                : done > 0 ? Updates.bytes(done) + "…" : "Starting…";
        Talk.ui(() -> {
            if (!Talk.isShown(this)) return;
            bar.setPercent(percent);
            detail.setText(text);
        });
    }

    private void install(File apk) {
        if (WALATV.equals(what)) {
            Store store = new Store(this);
            if (store.host().isEmpty()) {
                line.setText("Downloaded to this phone");
                detail.setText("Find the TV first to install it there, or install it on this phone below.");
                bar.setPercent(100);
                go.setText("Find my TV");
                go.setEnabled(true);
                go.setOnClickListener(v -> open(ConnectActivity.class));
                return;
            }
            installOnTv(apk);
            return;
        }
        installOnPhone(apk);
    }

    /** WalaTV: sends the downloaded APK to the TV and installs it over ADB, with each step written on screen. */
    private void installOnTv(File apk) {
        line.setText("Installing WalaTV on the TV…");
        detail.setText("Sending " + Updates.bytes(apk.length()) + " over the TV's network debugging.");
        bar.setPercent(100);
        Talk.onTv(this, tv -> Updates.installOnTv(tv.connection(), apk), new Talk.Then<String>() {
            @Override public void ok(String answer) {
                if (!Talk.isShown(DownloadActivity.this)) return;
                line.setText("WalaTV is on the TV");
                detail.setText("Installed. Open WalaTV on the TV, or come back to set its Key and hide the promo channel.");
                go.setText("Back to WalaTV settings");
                go.setEnabled(true);
                go.setOnClickListener(v -> open(WalaActivity.class));
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(DownloadActivity.this)) return;
                line.setText("The TV didn't take it");
                detail.setText(message + " The APK is still on this phone.");
                go.setText("Install on this phone instead");
                go.setEnabled(true);
                go.setOnClickListener(v -> installOnPhone(apk));
            }
        });
    }

    /** The old way, kept for this app's own updates and as a fallback for WalaTV. */
    private void installOnPhone(File apk) {
        line.setText("Ready: Android asks next");
        detail.setText("Press Install in Android's own window. " + Updates.bytes(apk.length()) + " saved on this phone.");
        bar.setPercent(100);
        Talk.off(new Talk.Then<Boolean>() {
            @Override public void ok(Boolean ignored) {
                if (Talk.isShown(DownloadActivity.this)) detail.setText("Android is installing it. If it asks, allow "
                        + "Free My TV Phone to install apps this once.");
            }

            @Override public void failed(String message) {
                if (Talk.isShown(DownloadActivity.this)) failed(message);
            }
        }, () -> {
            Updates.installOnPhone(this, apk, (done, total) -> Talk.ui(() -> bar.setPercent(total > 0 ? (int) (100 * done / total) : 100)));
            return true;
        });
    }

    private void failed(String message) {
        working = false;
        line.setText("The download didn't finish");
        detail.setText(message);
        bar.setVisibility(android.view.View.GONE);
        go.setText("Try again");
        go.setEnabled(true);
        go.setOnClickListener(v -> start());
    }
}
