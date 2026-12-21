package app.jellyfinride;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class JellyfinServerTest {
    private static void assertCandidates(String typed, String... expected) {
        assertEquals(Arrays.asList(expected), JellyfinServer.candidates(typed));
    }

    @Test
    public void bareHostTriesHttpsThenHttp() {
        assertCandidates("jellyfin.example.com", "https://jellyfin.example.com", "http://jellyfin.example.com");
    }

    @Test
    public void addressWithPortKeepsPort() {
        assertCandidates("192.168.1.10:8096", "https://192.168.1.10:8096", "http://192.168.1.10:8096");
    }

    @Test
    public void explicitSchemeIsKeptAsTyped() {
        assertCandidates("http://192.168.1.10:8096", "http://192.168.1.10:8096");
        assertCandidates("HTTPS://Jellyfin.Example.com", "HTTPS://Jellyfin.Example.com");
    }

    @Test
    public void surroundingSpaceAndTrailingSlashesAreDropped() {
        assertCandidates("  https://jellyfin.example.com//  ", "https://jellyfin.example.com");
    }

    @Test
    public void addressCopiedFromTheWebClientIsCutBackToTheServer() {
        assertCandidates("https://jellyfin.example.com/web/#/home.html", "https://jellyfin.example.com");
        assertCandidates("https://jellyfin.example.com/web/index.html?x=1", "https://jellyfin.example.com");
        assertCandidates("https://jellyfin.example.com/web", "https://jellyfin.example.com");
    }

    @Test
    public void serverUnderASubpathKeepsTheSubpath() {
        assertCandidates("https://example.com/jellyfin/web/", "https://example.com/jellyfin");
        assertCandidates("example.com/jellyfin", "https://example.com/jellyfin", "http://example.com/jellyfin");
    }

    @Test
    public void hostsStartingWithWebAreNotMistakenForTheWebClientPath() {
        assertCandidates("http://webserver.local:8096", "http://webserver.local:8096");
        assertCandidates("https://example.com/website", "https://example.com/website");
    }

    @Test
    public void blankInputHasNoCandidates() {
        List<String> none = Collections.emptyList();
        assertEquals(none, JellyfinServer.candidates("   "));
        assertEquals(none, JellyfinServer.candidates("https://"));
    }
}
