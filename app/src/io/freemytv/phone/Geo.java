package io.freemytv.phone;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * City lookup from the same free geocoder the TV itself uses (Open-Meteo): a name typed on the phone becomes the city's
 * coordinates the TV needs for its weather. No key, no account, no new permission — only the internet the app already
 * has. Each result is {label, city, latitude, longitude}, the three values Free My TV's settings file stores.
 */
final class Geo {
    private Geo() {}

    static List<String[]> find(String name) throws IOException {
        String query = name == null ? "" : name.trim();
        if (query.isEmpty()) return new ArrayList<>();
        String url = "https://geocoding-api.open-meteo.com/v1/search?count=10&format=json&language=en&name="
                + URLEncoder.encode(query, "UTF-8");
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", "FreeMyTVPhone");
            if (conn.getResponseCode() != 200) throw new IOException("the city service answered " + conn.getResponseCode());
            StringBuilder page = new StringBuilder();
            InputStream in = conn.getInputStream();
            try {
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) {
                    page.append(new String(buf, 0, n, "UTF-8"));
                    if (page.length() > 256 * 1024) break;
                }
            } finally {
                in.close();
            }
            JSONArray results;
            try {
                results = new JSONObject(page.toString()).optJSONArray("results");
            } catch (JSONException e) {
                throw new IOException("the city service sent an unreadable answer");
            }
            // Small villages (for example Bhabaniganj) are often missing from Open-Meteo's list of big places. The
            // free OpenStreetMap geocoder covers them, so fall back to it before saying "no city found".
            if (results == null || results.length() == 0) return nominatim(query);
            List<String[]> out = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (int i = 0; results != null && i < results.length(); i++) {
                JSONObject r = results.optJSONObject(i);
                if (r == null || !r.has("latitude") || !r.has("longitude")) continue;
                String city = r.optString("name", "");
                if (city.isEmpty()) continue;
                StringBuilder label = new StringBuilder(city);
                for (String part : new String[]{r.optString("admin1", ""), r.optString("country", "")}) {
                    if (!part.isEmpty() && !part.equals(city)) label.append(", ").append(part);
                }
                if (!seen.add(label.toString())) continue;
                double latitude, longitude;
                try {
                    latitude = r.getDouble("latitude");
                    longitude = r.getDouble("longitude");
                } catch (JSONException e) {
                    continue;
                }
                out.add(new String[]{label.toString(), city,
                        coord(latitude), coord(longitude)});
                if (out.size() >= 10) break;
            }
            return out;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** OpenStreetMap's geocoder: the same open data, a much longer list of villages and towns. */
    private static List<String[]> nominatim(String name) throws IOException {
        String url = "https://nominatim.openstreetmap.org/search?format=json&limit=10&addressdetails=1&q="
                + URLEncoder.encode(name, "UTF-8");
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", "FreeMyTVPhone/1.5");
            if (conn.getResponseCode() != 200) throw new IOException("the place service answered " + conn.getResponseCode());
            StringBuilder page = new StringBuilder();
            InputStream in = conn.getInputStream();
            try {
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) {
                    page.append(new String(buf, 0, n, "UTF-8"));
                    if (page.length() > 256 * 1024) break;
                }
            } finally {
                in.close();
            }
            JSONArray found;
            try {
                found = new JSONObject("{\"results\":" + page + "}").optJSONArray("results");
            } catch (JSONException e) {
                throw new IOException("the place service sent an unreadable answer");
            }
            List<String[]> out = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (int i = 0; found != null && i < found.length(); i++) {
                JSONObject r = found.optJSONObject(i);
                if (r == null || r.optString("lat", "").isEmpty() || r.optString("lon", "").isEmpty()) continue;
                String label = r.optString("display_name", r.optString("name", ""));
                int comma = label.indexOf(',');
                String city = comma > 0 ? label.substring(0, comma).trim() : label.trim();
                if (city.isEmpty() || !seen.add(label)) continue;
                try {
                    out.add(new String[]{label, city, coord(Double.parseDouble(r.optString("lat"))),
                            coord(Double.parseDouble(r.optString("lon")))});
                } catch (NumberFormatException ignored) {
                    // a result without numbers isn't a place the TV can use
                }
                if (out.size() >= 10) break;
            }
            return out;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** A coordinate as text, valid for Free My TV's BackupRules (a number with a decimal point). */
    static String coord(double value) {
        return String.format(Locale.US, "%.4f", value);
    }
}
