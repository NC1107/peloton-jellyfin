package app.jellyfinride;

import android.content.Context;
import android.content.SharedPreferences;

/** The rider's choices, kept across rides and restarts. */
final class Settings {
    private static final String FILE = "settings";
    private static final String SERVER_URL = "server_url";
    private static final String THEATER = "theater";

    private final SharedPreferences prefs;

    Settings(Context context) {
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** The Jellyfin server's base address, such as https://jellyfin.example.com; null until set up. */
    String serverUrl() {
        return prefs.getString(SERVER_URL, null);
    }

    void setServerUrl(String url) {
        prefs.edit().putString(SERVER_URL, url).apply();
    }

    boolean theater() {
        return prefs.getBoolean(THEATER, false);
    }

    void setTheater(boolean theater) {
        prefs.edit().putBoolean(THEATER, theater).apply();
    }
}
