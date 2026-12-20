package app.jellyfinride;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Finds a Jellyfin server from an address as a rider would type it. */
final class JellyfinServer {
    private static final int TIMEOUT_MS = 8_000;
    private static final int MAX_RESPONSE_BYTES = 64 * 1024;

    final String baseUrl;
    final String name;

    private JellyfinServer(String baseUrl, String name) {
        this.baseUrl = baseUrl;
        this.name = name;
    }

    String webUrl() {
        return baseUrl + "/web/";
    }

    /**
     * Accepts "jellyfin.example.com", "192.168.1.10:8096", or a full address copied from a
     * browser, and asks each candidate for Jellyfin's public server info. Blocks; call off the
     * main thread.
     *
     * @throws IOException with a rider-facing message when no candidate answers as Jellyfin
     */
    static JellyfinServer find(String typed) throws IOException {
        List<String> candidates = candidates(typed);
        if (candidates.isEmpty()) throw new IOException("Enter your server's address.");
        IOException lastFailure = null;
        for (String candidate : candidates) {
            try {
                return new JellyfinServer(candidate, publicServerName(candidate));
            } catch (IOException e) {
                lastFailure = e;
            }
        }
        throw lastFailure;
    }

    private static List<String> candidates(String typed) {
        String address = typed.trim().replaceAll("/+$", "");
        String lower = address.toLowerCase(Locale.ROOT);
        int webPath = lower.indexOf("/web");
        if (webPath >= 0) address = address.substring(0, webPath);
        List<String> candidates = new ArrayList<>();
        if (address.isEmpty()) return candidates;
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            candidates.add(address);
        } else {
            candidates.add("https://" + address);
            candidates.add("http://" + address);
        }
        return candidates;
    }

    private static String publicServerName(String baseUrl) throws IOException {
        HttpURLConnection connection;
        try {
            connection = (HttpURLConnection) new URL(baseUrl + "/System/Info/Public").openConnection();
        } catch (IOException | IllegalArgumentException e) {
            throw new IOException("That doesn't look like a web address.");
        }
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("The server answered, but not as Jellyfin (HTTP " + status + ").");
            }
            JSONObject info = new JSONObject(readCapped(connection.getInputStream()));
            if (!info.has("Id")) throw new IOException("The server answered, but not as Jellyfin.");
            return info.optString("ServerName", "Jellyfin");
        } catch (org.json.JSONException e) {
            throw new IOException("The server answered, but not as Jellyfin.");
        } catch (java.net.UnknownHostException e) {
            throw new IOException("Couldn't find that server. Check the address.");
        } catch (java.net.SocketTimeoutException e) {
            throw new IOException("The server didn't answer in time.");
        } catch (javax.net.ssl.SSLException e) {
            throw new IOException("Couldn't make a secure connection to that server.");
        } catch (java.net.ConnectException e) {
            throw new IOException("Couldn't connect to that server.");
        } finally {
            connection.disconnect();
        }
    }

    private static String readCapped(InputStream in) throws IOException {
        try (InputStream stream = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) != -1) {
                if (out.size() + read > MAX_RESPONSE_BYTES) throw new IOException("Response too large.");
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
