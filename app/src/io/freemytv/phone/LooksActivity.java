package io.freemytv.phone;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.List;

/**
 * The looks: the wallpapers that come with the app, in a grid. Picking one here and sending it to the TV makes it the
 * picture behind Free My TV's home screen, which is what the TV's own photo inbox is for.
 *
 * <p>Opened from Home (just look, and send the one that is tapped) or from Home Settings (come back with a look the
 * wallpaper card sends), so it has one job either way and no hidden state.
 */
public class LooksActivity extends Screen {
    static final String EXTRA_PICK = "pick";
    static final String EXTRA_FILE = "look";

    private GridLayout grid;
    private int sent;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, getIntent().getBooleanExtra(EXTRA_PICK, false) ? "Pick a look" : "Looks", true);
    }

    @Override void refresh() {
        body.removeAllViews();
        boolean pick = getIntent().getBooleanExtra(EXTRA_PICK, false);

        LinearLayout head = Ui.column(this);
        head.addView(Ui.title(this, pick ? "Pick a look" : "Looks"));
        head.addView(Ui.body(this, pick ? "Tap a look: the TV imports it as the picture behind Free My TV's home screen."
                : "Wallpapers made for a TV, kept in this app so they work offline. Tap one to send it to the TV."));
        body.addView(head);

        if (new Store(this).host().isEmpty()) {
            LinearLayout card = Ui.card(this);
            card.addView(Ui.text(this, "Find your TV first", 16, Ui.WARN));
            Ui.addBody(card, Ui.body(this, "A look goes to the TV's photo inbox, so the app needs the TV before it can send one."));
            android.widget.Button find = Ui.button(this, "Find my TV", true);
            find.setOnClickListener(v -> open(ConnectActivity.class));
            Ui.addWithTop(card, find, 12);
            Ui.addWithTop(body, card, 16);
            return;
        }

        List<Looks.Look> looks = Looks.all(this);
        if (looks.isEmpty()) {
            LinearLayout card = Ui.card(this);
            card.addView(Ui.body(this, "This build has no looks in it. Get a newer build from the release."));
            Ui.addWithTop(body, card, 16);
            return;
        }

        TextView status = Ui.body(this, looks.size() + " looks · 2560 × 1440");
        Ui.addWithTop(body, status, 14);

        grid = new GridLayout(this);
        grid.setColumnCount(2);
        body.addView(grid, new LinearLayout.LayoutParams(-1, -2));

        for (Looks.Look look : looks) addTile(look, status);
    }

    private void addTile(Looks.Look look, TextView status) {
        LinearLayout tile = Ui.column(this);
        tile.setBackground(Ui.box(this, Ui.CARD, 16, Ui.LINE));
        tile.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 10));

        ImageView picture = new ImageView(this);
        picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int h = Math.round(Ui.dp(this, 104));
        LinearLayout.LayoutParams picLp = new LinearLayout.LayoutParams(-1, h);
        picture.setBackground(Ui.box(this, Ui.CARD_2, 12, 0));
        tile.addView(picture, picLp);
        picture.setTag(look.thumb);

        TextView name = Ui.text(this, look.name, 14, Ui.TEXT);
        name.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6), 0);
        name.setSingleLine(true);
        tile.addView(name);

        tile.setOnClickListener(v -> send(look, status));

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = 0;
        lp.height = -2;
        lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        lp.setMargins(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        grid.addView(tile, lp);

        // Decoded off the main thread, one at a time on the app's own lane: the grid paints its names at once and the
        // pictures fill in, which keeps a low-end phone's first frame quick.
        final int wanted = Math.max(120, Ui.dp(this, 160));
        Talk.off(new Talk.Then<Bitmap>() {
            @Override public void ok(Bitmap bmp) {
                if (bmp == null || !look.thumb.equals(picture.getTag())) return;
                picture.setImageBitmap(bmp);
            }

            @Override public void failed(String message) {
                // a look whose thumb can't be read still appears by name
            }
        }, () -> Looks.thumb(LooksActivity.this, look.thumb, wanted));
    }

    /** Sends a look to the TV's photo inbox. In pick mode the screen answers its caller instead. */
    private void send(Looks.Look look, TextView status) {
        if (getIntent().getBooleanExtra(EXTRA_PICK, false)) {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_FILE, look.file));
            finish();
            return;
        }
        if (sent > 0) return;
        sent++;
        status.setText("Sending " + look.name + " to the TV…");
        Talk.onTv(this, tv -> tv.photoPut(Looks.read(this, look.file), look.file.substring(look.file.lastIndexOf('/') + 1)),
                new Talk.Then<org.json.JSONObject>() {
                    @Override public void ok(org.json.JSONObject answer) {
                        sent = 0;
                        if (!Talk.isShown(LooksActivity.this)) return;
                        if (answer.optBoolean("ok", false)) {
                            status.setText(look.name + " is on its way: the TV imports it into its photos.");
                            Note.show(LooksActivity.this, "The TV is importing " + look.name + ".");
                        } else {
                            status.setText(answer.optString("error", "The TV didn't take the picture."));
                        }
                    }

                    @Override public void failed(String message) {
                        sent = 0;
                        if (!Talk.isShown(LooksActivity.this)) return;
                        status.setText(message);
                    }
                });
    }
}
