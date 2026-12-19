package io.freemytv.phone;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Free My TV's Home Settings, from the phone: every row the TV's settings screen has that the backup file may carry,
 * plus top buttons, currency and the remote buttons.
 *
 * <p>Values are read from the TV's own backup file (settings-get) and written back through settings-put, so the TV
 * checks every change with the same BackupRules it uses for its own import: a value it doesn't like is dropped, and a
 * row left alone keeps the value the TV already had.
 */
public class SettingsActivity extends Screen {
    private static final int PICK_WALLPAPER = 41;
    private static final int PICK_LOOK = 42;
    private static final int PICK_GALLERY = 43;
    /** The shelf the TV's own settings file starts with (its packages, in the order drawn). */
    private static final String DEFAULT_SHELF = "com.google.android.youtube.tv,com.aynaott.apps,"
            + "com.alphainventor.filemanager,com.android.vending,com.vstv.tv.assistant,com.android.tv.settings,"
            + "com.internet.tvbrowser";

    /** The choices of each word setting and how they read on the phone: the TV's values on the left. */
    private static final Map<String, String[]> CHOICES = new LinkedHashMap<>();
    static {
        CHOICES.put("theme", new String[]{"light", "auto", "dark", "schedule",
                "Light", "Auto (the TV's time)", "Dark", "Light and dark by time"});
        CHOICES.put("temperature", new String[]{"C", "auto", "F", "Celsius (°C)", "Automatic", "Fahrenheit (°F)"});
        CHOICES.put("clock", new String[]{"12", "auto", "24", "12-hour", "Automatic", "24-hour"});
        CHOICES.put("topContent", new String[]{"picks", "continue", "none", "Picks (recommendations)", "Continue Watching", "Nothing"});
        CHOICES.put("recents", new String[]{"off", "drawer", "home", "Off", "In the bottom drawer", "Drawer and Home twice"});
        CHOICES.put("powerOn", new String[]{"tv", "home", "live", "The TV's choice", "Free My TV", "Live TV"});
        CHOICES.put("forecast", new String[]{"days", "hours", "Next 5 days", "Next 6 hours"});
        CHOICES.put("blur", new String[]{"2", "0", "1", "More", "None", "A little"});
    }

    /** The booleans as they read, with their defaults from the TV (Prefs). */
    private static final Object[][] BOOLEANS = {
            {"statusicons", "Status icons (Wi-Fi, Bluetooth, USB)", true},
            {"cornerclock", "A small clock at the top right", true},
            {"sounds", "The soft click when moving around", false},
            {"quotes", "The coins and the USD/BDT rate row", true},
            {"fx", "Show the local rate (USD/BDT)", true},
            {"weather", "The weather card", true},
            {"hideAnimation", "Hide cartoons and anime from the picks", false},
            {"photos", "My Photos (sent from a computer)", true},
            {"appFolders", "App folders in the drawer", true},
            {"shelfRecent", "Recent apps on the shelf", false},
            {"androidapps", "Android apps in the drawer", true},
            {"saverWatch", "Opening the screensaver's title with OK", false},
            {"burnin", "Pixel shift against burn-in", false},
            {"bluetoothaudio", "Bluetooth audio in the sound settings", false},
            {"sleepShown", "The sleep timer in the top bar", true},
            {"netflixtowala", "Netflix button opens WalaTV", true},
    };

    /** The remote buttons, by the keycodes the TV reports (Prefs.KEYS is a subset per remote). */
    private static String remoteName(int code) {
        switch (code) {
            case 2020: case 585: return "Netflix button";
            case 4062: return "Netflix";
            case 190: return "YouTube";
            case 4099: return "Prime Video";
            case 4020: return "TCL Channel";
            case 3004: return "Sony LIV";
            default: return "Button " + code;
        }
    }

    private LinearLayout list;
    private JSONObject tvSettings = new JSONObject();
    private JSONObject remoteKeys = new JSONObject();
    private JSONArray keys;
    private JSONArray languages;
    private String tvLanguage = "auto";
    private boolean loading;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setUp(this, null, false);
    }

    @Override Place place() {
        return Place.SETTINGS;
    }

    @Override void refresh() {
        body.removeAllViews();
        // One clean headline (never a wrapped word), one short line under it. Longer explanations live in their cards.
        header("Home Settings", "Free My TV", keys == null ? "READING" : "ON THE TV",
                keys == null ? 0xff94a4ae : 0xff06210f,
                FixUi.tint(keys == null ? 0xff94a4ae : 0xff40cf8a, 0.16f));
        lede("Changes go to the TV straight away and pass the TV's own checks.");
        list = Ui.column(this);
        body.addView(list, new LinearLayout.LayoutParams(-1, -2));
        if (keys == null) load();
        else paint();
    }

    private void load() {
        list.removeAllViews();
        list.addView(progressCard("Reading the TV's settings…"));
        statusLine("The TV exports them, exactly as Home Settings > Export in its own screen would.");
        Talk.onTv(this, tv -> {
            JSONObject s = tv.settingsGet();
            if (!s.optBoolean("ok", false)) throw new java.io.IOException(s.optString("error", "the settings file couldn't be read"));
            // The editors' own lists: which buttons this TV's remote has, and the languages it speaks.
            JSONObject status = tv.status();
            s.put("keys", status.optJSONArray("keys"));
            s.put("languages", status.optJSONArray("languages"));
            return s;
        }, new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject answer) {
                if (!Talk.isShown(SettingsActivity.this)) return;
                apply(answer);
                paint();
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(SettingsActivity.this)) return;
                list.removeAllViews();
                LinearLayout card = Ui.card(SettingsActivity.this);
                card.addView(Ui.text(SettingsActivity.this, "The TV's settings couldn't be read", 16, Ui.DANGER));
                Ui.add(card, Ui.body(SettingsActivity.this, message));
                Button again = Ui.button(SettingsActivity.this, "Try again", true);
                again.setOnClickListener(v -> load());
                Ui.addWithTop(card, again, 14);
                list.addView(card, Ui.cardLp(SettingsActivity.this));
            }
        });
    }

    /** Takes a settings-get answer: the file's settings, the remote keys it held, and the TV's own lists. */
    private void apply(JSONObject answer) {
        JSONObject file = answer.optJSONObject("settings");
        tvSettings = file == null ? null : file.optJSONObject("settings");
        if (tvSettings == null) tvSettings = new JSONObject();
        remoteKeys = file == null ? null : file.optJSONObject("remoteKeys");
        if (remoteKeys == null) remoteKeys = new JSONObject();
        keys = answer.optJSONArray("keys");
        if (keys == null) keys = new JSONArray();
        languages = answer.optJSONArray("languages");
        if (languages == null) languages = new JSONArray();
        tvLanguage = tvSettings.optString("language", "auto");
    }

    private boolean bool(String key, boolean fallback) {
        return tvSettings.has(key) ? tvSettings.optBoolean(key) : fallback;
    }

    private String word(String key, String fallback) {
        return tvSettings.optString(key, fallback);
    }

    private int number(String key, int fallback) {
        return tvSettings.has(key) ? tvSettings.optInt(key, fallback) : fallback;
    }

    private void paint() {
        list.removeAllViews();
        loading = true;
        try {
            topButtons();
            words();
            switches();
            numbers();
            language();
            remote();
            listMetrics();
            shelf();
            currency();
            location();
            wallpaper();
            save();
        } finally {
            loading = false;
        }
    }

    // MARK: - The rows

    /** Every editable row is one line, however narrow the phone: no wrapped package or button name. */
    private TextView oneLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    /** Top buttons: the order the TV draws them in, checked to show, with arrows to move (the first is leftmost). */
    private void topButtons() {
        LinearLayout card = sectionCard("Top buttons", "The round buttons at the top right of Free My TV, in order.");
        final List<String> order = new ArrayList<>();
        String saved = tvSettings.optString("topButtons", "");
        if (saved.isEmpty()) {
            order.addAll(Arrays.asList("live", "inputs", "settings"));
        } else {
            for (String k : saved.split(",")) if (!k.isEmpty()) order.add(k);
        }
        String[] names = {"live", "inputs", "settings", "recents", "store", "bluetooth", "network", "source", "media"};
        String[] labels = {"Live TV", "HDMI inputs", "Settings", "Recent apps", "App Store", "Bluetooth", "Network",
                "Source", "Media Center"};
        final LinearLayout container = Ui.column(this);
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            container.removeAllViews();
            for (int i = 0; i < order.size(); i++) {
                final int at = i;
                LinearLayout row = Ui.settingRow(this);
                TextView t = oneLine(Ui.text(this, (at + 1) + ". " + labelOf(names, labels, order.get(at)), 15, Ui.TEXT));
                row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
                if (at > 0) row.addView(smallButton("↑", () -> {
                    Collections.swap(order, at, at - 1);
                    draw[0].run();
                }));
                if (at < order.size() - 1) row.addView(smallButton("↓", () -> {
                    Collections.swap(order, at, at + 1);
                    draw[0].run();
                }));
                row.addView(smallButton("×", () -> {
                    order.remove(at);
                    draw[0].run();
                }));
                container.addView(row);
            }
            for (int i = 0; i < names.length; i++) {
                final String key = names[i];
                if (order.contains(key)) continue;
                LinearLayout add = Ui.settingRow(this);
                add.addView(oneLine(Ui.text(this, "+ " + labels[i], 15, Ui.ACCENT_2)));
                add.setOnClickListener(v -> {
                    order.add(key);
                    draw[0].run();
                });
                container.addView(add);
            }
            StringBuilder sb = new StringBuilder();
            for (String k : order) sb.append(sb.length() == 0 ? "" : ",").append(k);
            put("topButtons", sb.toString());
        };
        draw[0].run();
        Ui.addWithTop(card, container, 4);
        list.addView(card, Ui.cardLp(this));
    }

    private static String labelOf(String[] keys, String[] labels, String key) {
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(key)) return labels[i];
        return key;
    }

    /** The word settings: a row that cycles through its choices (no dialog, no list: one tap). */
    private void words() {
        LinearLayout card = sectionCard("Home screen", null);
        for (Map.Entry<String, String[]> e : CHOICES.entrySet()) {
            String key = e.getKey();
            String[] all = e.getValue();
            int half = all.length / 2;
            String[] values = Arrays.copyOfRange(all, 0, half);
            String[] labels = Arrays.copyOfRange(all, half, all.length);
            String fallback = values[0];
            String now = word(key, fallback);
            int at = Arrays.asList(values).indexOf(now);
            if (at < 0) at = 0;
            final int[] index = {at};
            final String[] v = values;
            final String[] l = labels;
            TextView name = Ui.text(this, nameOf(key), 15, Ui.TEXT);
            name.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));
            card.addView(name);
            Button b = Ui.button(this, l[index[0]], false);
            b.setOnClickListener(view -> {
                index[0] = (index[0] + 1) % v.length;
                b.setText(l[index[0]]);
                edit(key, v[index[0]]);
            });
            card.addView(b);
        }
        list.addView(card, Ui.cardLp(this));
    }

    private static String nameOf(String key) {
        switch (key) {
            case "theme": return "Theme";
            case "temperature": return "Temperature";
            case "clock": return "Clock";
            case "topContent": return "Top of the home screen";
            case "recents": return "Recent Apps";
            case "powerOn": return "After the TV starts from off";
            case "forecast": return "Weather forecast";
            case "blur": return "Background blur";
            default: return key;
        }
    }

    /** The on/off rows. */
    private void switches() {
        LinearLayout card = sectionCard("Look and sound", null);
        for (Object[] b : BOOLEANS) {
            String key = (String) b[0];
            String label = (String) b[1];
            boolean fallback = (Boolean) b[2];
            CheckBox box = new CheckBox(this);
            box.setText(label);
            box.setTextSize(15);
            box.setTextColor(Ui.TEXT);
            box.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            box.setChecked(bool(key, fallback));
            box.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            box.setOnCheckedChangeListener((v, checked) -> edit(key, checked));
            card.addView(box);
        }
        list.addView(card, Ui.cardLp(this));
    }

    /** The numbers: cards per tab, the sleep-timer place, the theme schedule's two times. */
    private void numbers() {
        LinearLayout card = sectionCard("Numbers", null);
        stepper(card, "Cards under the title", number("cards", 3), 3, 6, v -> put("cards", v));
        stepper(card, "Theme change: dark from (hour)", Math.round(number("darkFrom", 19 * 60) / 60f), 0, 23,
                v -> put("darkFrom", v * 60));
        stepper(card, "Theme change: light from (hour)", Math.round(number("darkUntil", 390) / 60f), 0, 23,
                v -> put("darkUntil", v * 60));
        stepper(card, "Sleep timer's place", number("sleepPlace", 0), 0, 5, v -> put("sleepPlace", v));
        list.addView(card, Ui.cardLp(this));
    }

    private void language() {
        LinearLayout card = sectionCard("Language", "The TV's catalogues. \"Auto\" follows the TV's own language.");
        final List<String> values = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        values.add("auto");
        labels.add("Auto");
        for (int i = 0; i < languages.length(); i++) {
            String code = languages.optString(i);
            values.add(code);
            labels.add(code);
        }
        int at = values.indexOf(tvLanguage);
        if (at < 0) at = 0;
        final int[] index = {at};
        Button b = Ui.button(this, labels.get(index[0]), false);
        b.setOnClickListener(v -> {
            index[0] = (index[0] + 1) % values.size();
            b.setText(labels.get(index[0]));
            edit("language", values.get(index[0]));
        });
        card.addView(b);
        list.addView(card, Ui.cardLp(this));
    }

    /** What each of this TV's remote buttons opens. */
    private void remote() {
        LinearLayout card = sectionCard("Remote buttons", "What each app button on this TV's remote opens.");
        if (keys.length() == 0) {
            card.addView(Ui.body(this, "This TV's remote has none of the buttons Free My TV can redirect."));
        }
        for (int i = 0; i < keys.length(); i++) {
            int code = keys.optInt(i);
            String name = String.valueOf(code);
            String now = remoteKeys.optString(name, "");
            EditText field = field(now.isEmpty() ? "the TV's default" : now);
            field.setOnFocusChangeListener((v, has) -> {
                if (!has) putRemote(name, field.getText().toString().trim());
            });
            LinearLayout row = Ui.settingRow(this);
            row.addView(Ui.text(this, remoteName(code), 14, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(field, new LinearLayout.LayoutParams(Ui.dp(this, 170), -2));
            card.addView(row);
        }
        list.addView(card, Ui.cardLp(this));
    }

    /** Shelf and drawer lists, still as text: the TV checks the list's shape. */
    private void listMetrics() {
        LinearLayout card = sectionCard("Lists", "Comma-separated package names, as the TV stores them.");
        String[][] rows = {{"shelf", "Shelf apps"}, {"servicesOff", "Services turned off"}, {"servicesOn", "Services kept on"},
                {"inputsHidden", "Hidden inputs"}};
        for (String[] r : rows) {
            String key = r[0];
            EditText field = field(tvSettings.optString(key, ""));
            field.setOnFocusChangeListener((v, has) -> {
                if (!has) put(key, field.getText().toString().trim());
            });
            card.addView(Ui.text(this, r[1], 14, Ui.TEXT));
            Ui.addWithTop(card, field, 4);
        }
        list.addView(card, Ui.cardLp(this));
    }

    /** The coins' currencies and the local rate switch (the USD/BDT label the quotes row shows). */
    private void currency() {
        LinearLayout card = sectionCard("Currency", "The quotes row's local rate: 1$ = … BDT, from the TV's own exchange feed.");
        for (int i = 0; i < 3; i++) {
            String key = "coinunit" + i;
            String now = tvSettings.optString(key, "");
            String[] names = {"Bitcoin's currency", "Ethereum's currency", "Solana's currency"};
            LinearLayout row = Ui.settingRow(this);
            row.addView(Ui.text(this, names[i], 14, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
            Button b = Ui.button(this, now.isEmpty() ? "TV's currency" : now, false);
            final String[] values = {"", "USD", "BDT", "EUR", "GBP", "INR"};
            final int[] at = {Arrays.asList(values).indexOf(now)};
            if (at[0] < 0) at[0] = 0;
            b.setOnClickListener(v -> {
                at[0] = (at[0] + 1) % values.length;
                b.setText(values[at[0]].isEmpty() ? "TV's currency" : values[at[0]]);
                edit(key, values[at[0]]);
            });
            row.addView(b);
            card.addView(row);
        }
        list.addView(card, Ui.cardLp(this));
    }

    /** The shelf: packages from left to right, one per line, with ↑ ↓ to order, × to remove and a field to add. */
    private void shelf() {
        LinearLayout card = sectionCard("Shelf", "Apps on the TV's bottom shelf, from left to right. One row per app.");
        final List<String> order = new ArrayList<>();
        String saved = tvSettings.optString("shelf", DEFAULT_SHELF);
        for (String p : saved.split(",")) if (!p.trim().isEmpty()) order.add(p.trim());

        final LinearLayout rows = Ui.column(this);
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            rows.removeAllViews();
            for (int i = 0; i < order.size(); i++) {
                final int at = i;
                LinearLayout row = Ui.settingRow(this);
                row.addView(oneLine(Ui.text(this, (at + 1) + ". " + order.get(at), 13.5f, Ui.TEXT)),
                        new LinearLayout.LayoutParams(0, -2, 1));
                if (at > 0) row.addView(smallButton("↑", () -> {
                    Collections.swap(order, at, at - 1);
                    draw[0].run();
                }));
                if (at < order.size() - 1) row.addView(smallButton("↓", () -> {
                    Collections.swap(order, at, at + 1);
                    draw[0].run();
                }));
                row.addView(smallButton("×", () -> {
                    order.remove(at);
                    draw[0].run();
                }));
                rows.addView(row);
            }
            StringBuilder joined = new StringBuilder();
            for (String p : order) joined.append(joined.length() == 0 ? "" : ",").append(p);
            put("shelf", joined.toString());
        };
        draw[0].run();
        card.addView(rows);

        final EditText add = field("");
        add.setHint("Package name, e.g. com.walatv.app");
        Ui.addWithTop(card, add, 10);
        Button addButton = Ui.button(this, "Add to shelf", false);
        addButton.setOnClickListener(v -> {
            String p = add.getText().toString().trim().replaceAll("[^A-Za-z0-9._]", "");
            if (p.isEmpty()) {
                Note.show(this, "Type a package name first.");
                return;
            }
            if (!order.contains(p)) {
                order.add(p);
                draw[0].run();
                add.setText("");
                Note.show(this, p + " added. Press 'Send the changes to the TV'.");
            } else {
                Note.show(this, "That app is already on the shelf.");
            }
        });
        Ui.addWithTop(card, addButton, 8);
        list.addView(card, Ui.cardLp(this));
    }

    /** A picture for the TV's photos inbox: the wallpaper behind Free My TV's home screen, and the screensaver. */
    private void wallpaper() {
        LinearLayout card = sectionCard("Wallpaper", "Pick a picture from your photos (or any image file); the TV "
                + "imports it into its photos, which the home screen and the screensaver use.");
        Button photos = Ui.button(this, "Choose from your photos…", true);
        photos.setOnClickListener(v -> {
            // The picture picker (the gallery), not the document/file manager: Android's own images gallery.
            Intent i = new Intent(Intent.ACTION_PICK, android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            i.setType("image/*");
            try {
                startActivityForResult(i, PICK_GALLERY);
            } catch (RuntimeException e) {
                Note.show(this, "This phone has no picture picker. Use 'Choose any image file' below.");
            }
        });
        card.addView(photos);
        Button file = Ui.button(this, "Choose any image file…", false);
        file.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            try {
                startActivityForResult(i, PICK_WALLPAPER);
            } catch (RuntimeException e) {
                Note.show(this, "This phone has no file picker.");
            }
        });
        Ui.addWithTop(card, file, 8);
        Button gallery = Ui.button(this, "Choose a look from the app…", false);
        gallery.setOnClickListener(v -> {
            Intent i = new Intent(this, LooksActivity.class);
            i.putExtra(LooksActivity.EXTRA_PICK, true);
            startActivityForResult(i, PICK_LOOK);
        });
        Ui.addWithTop(card, gallery, 8);
        Ui.addBody(card, Ui.body(this, "Any size works: the picture is centre-cropped to 16:9 and resized to "
                + "2560 × 1440 on this phone before it goes to the TV. The bundled looks are already that size."));
        list.addView(card, Ui.cardLp(this));
    }

    /** The TV's weather place: search by city name, or type the three values the TV stores in its settings file. */
    private void location() {
        final String city = word("city", "");
        final String lat = word("latitude", "");
        final String lon = word("longitude", "");
        LinearLayout card = sectionCard("Location & weather", "The place the TV's weather card reads. "
                + "Search a city by name and its coordinates are filled in for you.");
        card.addView(Ui.body(this, "On the TV now: " + (city.isEmpty() ? "no city set" : city
                + (lat.isEmpty() || lon.isEmpty() ? "" : " · " + lat + ", " + lon))));

        final EditText cityField = field(city);
        cityField.setHint("City");
        final EditText latField = field(lat);
        latField.setHint("Latitude, e.g. 22.5726");
        final EditText lonField = field(lon);
        lonField.setHint("Longitude, e.g. 88.3639");
        final EditText search = field("");
        search.setHint("City name, e.g. Kolkata");
        Ui.addWithTop(card, search, 12);
        Button find = Ui.button(this, "Search for the city", false);
        final LinearLayout results = Ui.column(this);
        find.setOnClickListener(v -> {
            final String name = search.getText().toString().trim();
            if (name.isEmpty()) {
                Note.show(this, "Type a city name first.");
                return;
            }
            results.removeAllViews();
            results.addView(Ui.body(this, "Searching…"));
            Talk.off(new Talk.Then<java.util.List<String[]>>() {
                @Override public void ok(java.util.List<String[]> found) {
                    if (!Talk.isShown(SettingsActivity.this)) return;
                    results.removeAllViews();
                    if (found.isEmpty()) {
                        results.addView(Ui.body(SettingsActivity.this, "No city with that name. Try a nearby one."));
                        return;
                    }
                    for (final String[] one : found) {
                        TextView row = Ui.text(SettingsActivity.this, one[0], 14, Ui.TEXT);
                        row.setPadding(Ui.dp(SettingsActivity.this, 2), Ui.dp(SettingsActivity.this, 8),
                                Ui.dp(SettingsActivity.this, 2), Ui.dp(SettingsActivity.this, 8));
                        row.setOnClickListener(v2 -> {
                            cityField.setText(one[1]);
                            latField.setText(one[2]);
                            lonField.setText(one[3]);
                            put("city", one[1]);
                            put("latitude", one[2]);
                            put("longitude", one[3]);
                            Note.show(SettingsActivity.this, one[0] + " chosen. Press 'Send the changes to the TV'.");
                        });
                        results.addView(row);
                    }
                }

                @Override public void failed(String message) {
                    if (!Talk.isShown(SettingsActivity.this)) return;
                    results.removeAllViews();
                    results.addView(Ui.body(SettingsActivity.this, message));
                }
            }, () -> Geo.find(name));
        });
        card.addView(find);
        card.addView(results);

        cityField.setOnFocusChangeListener((v, has) -> {
            if (!has) put("city", cityField.getText().toString().trim());
        });
        latField.setOnFocusChangeListener((v, has) -> {
            if (!has) put("latitude", lonNumber(latField.getText().toString().trim(), "latitude"));
        });
        lonField.setOnFocusChangeListener((v, has) -> {
            if (!has) put("longitude", lonNumber(lonField.getText().toString().trim(), "longitude"));
        });
        Ui.addWithTop(card, Ui.text(this, "City", 13, Ui.DIM), 10);
        card.addView(cityField);
        LinearLayout pair = Ui.row(this);
        latField.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        lonField.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        pair.addView(latField);
        pair.addView(lonField);
        card.addView(pair);
        Ui.addBody(card, Ui.body(this, "The city is kept with its coordinates or not at all; the TV checks both before "
                + "it stores them, exactly as it does for its own settings screen."));
        list.addView(card, Ui.cardLp(this));
    }

    /** A typed coordinate as the TV stores it, or "" when it isn't a number the TV would accept. */
    private String lonNumber(String text, String what) {
        try {
            double v = Double.parseDouble(text);
            if (what.equals("latitude") && Math.abs(v) > 90) return "";
            if (what.equals("longitude") && Math.abs(v) > 180) return "";
            return Geo.coord(v);
        } catch (NumberFormatException e) {
            return "";
        }
    }

    /** Sends the changes so far to the TV; the TV keeps only what its rules like. */
    private void save() {
        Button save = Ui.button(this, "Send the changes to the TV", true);
        save.setOnClickListener(v -> Talk.onTv(this, tv -> {
            JSONObject file = new JSONObject().put("freemytv", 1).put("settings", tvSettings);
            if (remoteKeys.length() > 0) file.put("remoteKeys", remoteKeys);
            return tv.settingsPut(file.toString(1).getBytes("UTF-8"));
        }, new Talk.Then<JSONObject>() {
                    @Override public void ok(JSONObject answer) {
                        if (!Talk.isShown(SettingsActivity.this)) return;
                        int changed = answer.optInt("changed", 0);
                        Note.show(SettingsActivity.this, changed < 0
                                ? "The TV didn't take the file."
                                : "Sent: " + changed + " value" + (changed == 1 ? "" : "s") + " updated on the TV.");
                        load();
                    }

                    @Override public void failed(String message) {
                        if (!Talk.isShown(SettingsActivity.this)) return;
                        Note.show(SettingsActivity.this, message);
                    }
                }));
        Ui.addWithTop(list, save, 6);
        Button export = Ui.button(this, "Share the TV's settings file", false);
        export.setOnClickListener(v -> {
            try {
                JSONObject file = new JSONObject().put("freemytv", 1).put("settings", tvSettings);
                if (remoteKeys.length() > 0) file.put("remoteKeys", remoteKeys);
                // The file itself, as text: the TV's own format, and small enough for any app to take it.
                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("text/plain");
                share.putExtra(Intent.EXTRA_SUBJECT, "Free My TV settings");
                share.putExtra(Intent.EXTRA_TEXT, file.toString(1));
                startActivity(Intent.createChooser(share, "Free My TV settings"));
            } catch (Exception e) {
                Note.show(this, "Couldn't share the file: " + e.getMessage());
            }
        });
        Ui.addWithTop(list, export, 8);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == PICK_LOOK) {
            String file = data.getStringExtra(LooksActivity.EXTRA_FILE);
            if (file != null && !file.isEmpty()) sendLook(file);
            return;
        }
        if ((req != PICK_WALLPAPER && req != PICK_GALLERY) || data.getData() == null) return;
        Uri uri = data.getData();
        Talk.off(new Talk.Then<byte[]>() {
            @Override public void ok(byte[] bytes) {
                sendWallpaper(bytes, "phone-wallpaper.jpg");
            }

            @Override public void failed(String message) {
                Note.show(SettingsActivity.this, message);
            }
        }, () -> Crop.wallpaper(SettingsActivity.this, uri));
    }

    /** A picture from the app's own gallery (a look): it is already on the phone, so it goes as it is. */
    private void sendLook(String asset) {
        Note.show(this, "Sending the look to the TV…");
        Talk.onTv(this, tv -> tv.photoPut(Looks.read(this, asset), asset.substring(asset.lastIndexOf('/') + 1)),
                new Talk.Then<JSONObject>() {
                    @Override public void ok(JSONObject answer) {
                        if (!Talk.isShown(SettingsActivity.this)) return;
                        if (answer.optBoolean("ok", false)) Note.show(SettingsActivity.this, "The TV is importing the picture.");
                        else Note.show(SettingsActivity.this, answer.optString("error", "The TV didn't take the picture."));
                    }

                    @Override public void failed(String message) {
                        if (!Talk.isShown(SettingsActivity.this)) return;
                        Note.show(SettingsActivity.this, message);
                    }
                });
    }

    private void sendWallpaper(byte[] image, String name) {
        Note.show(this, "Sending the picture to the TV…");
        Talk.onTv(this, tv -> tv.photoPut(image, name), new Talk.Then<JSONObject>() {
            @Override public void ok(JSONObject answer) {
                if (!Talk.isShown(SettingsActivity.this)) return;
                if (answer.optBoolean("ok", false)) Note.show(SettingsActivity.this, "The TV is importing the picture.");
                else Note.show(SettingsActivity.this, answer.optString("error", "The TV didn't take the picture."));
            }

            @Override public void failed(String message) {
                if (!Talk.isShown(SettingsActivity.this)) return;
                Note.show(SettingsActivity.this, message);
            }
        });
    }

    // MARK: - Small pieces

    /** A change the person made (never one the screen made while painting). */
    private void edit(String key, Object value) {
        put(key, value);
    }

    private void put(String key, Object value) {
        if (loading) return;
        try {
            tvSettings.put(key, value);
        } catch (JSONException ignored) {
        }
    }

    private void putRemote(String code, String app) {
        if (loading) return;
        try {
            remoteKeys.put(code, app);
        } catch (JSONException ignored) {
        }
    }

    private LinearLayout sectionCard(String title, String hint) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, title, 16, Ui.TEXT));
        if (hint != null) card.addView(Ui.body(this, hint));
        return card;
    }

    private Button smallButton(String text, Runnable onTap) {
        Button b = Ui.button(this, text, false);
        b.setTextSize(13);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4));
        b.setOnClickListener(v -> onTap.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = Ui.dp(this, 6);
        b.setLayoutParams(lp);
        return b;
    }

    private interface Change {
        void to(int value);
    }

    private void stepper(LinearLayout card, String label, int value, int min, int max, Change change) {
        LinearLayout row = Ui.settingRow(this);
        row.addView(Ui.text(this, label, 14, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        final int[] now = {Math.max(min, Math.min(max, value))};
        TextView shown = Ui.text(this, String.valueOf(now[0]), 15, Ui.TEXT);
        shown.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        row.addView(smallButton("−", () -> {
            now[0] = Math.max(min, now[0] - 1);
            shown.setText(String.valueOf(now[0]));
            change.to(now[0]);
        }));
        row.addView(shown);
        row.addView(smallButton("+", () -> {
            now[0] = Math.min(max, now[0] + 1);
            shown.setText(String.valueOf(now[0]));
            change.to(now[0]);
        }));
        card.addView(row);
    }

    private EditText field(String text) {
        EditText e = new EditText(this);
        e.setText(text);
        e.setTextSize(13);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.DIM);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setSingleLine(true);
        return e;
    }
}
