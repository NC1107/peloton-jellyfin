package app.jellyfinride;

import android.graphics.Rect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Peloton's prompts, menus and dialogs over the ride screen: where they are drawn, and how much
 * Peloton dims the screen behind them.
 */
final class PelotonPopups {
    static final PelotonPopups NONE = new PelotonPopups(Collections.emptyList(), 0);

    /** Screen bounds of each piece of popup content the player must leave uncovered. */
    final List<Rect> areas;
    /** Alpha (0-255) of the black scrim Peloton draws behind these popups. */
    final int scrimAlpha;

    PelotonPopups(List<Rect> areas, int scrimAlpha) {
        this.areas = Collections.unmodifiableList(new ArrayList<>(areas));
        this.scrimAlpha = scrimAlpha;
    }

    /** Hides the player completely, for when something covers the ride screen but cannot be read. */
    static PelotonPopups coveringEverything() {
        return new PelotonPopups(
                Collections.singletonList(new Rect(0, 0, Integer.MAX_VALUE / 2, Integer.MAX_VALUE / 2)), 0);
    }

    boolean isEmpty() {
        return areas.isEmpty();
    }

    PelotonPopups plus(PelotonPopups other) {
        List<Rect> combined = new ArrayList<>(areas);
        combined.addAll(other.areas);
        return new PelotonPopups(combined, Math.max(scrimAlpha, other.scrimAlpha));
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof PelotonPopups)) return false;
        PelotonPopups other = (PelotonPopups) o;
        return scrimAlpha == other.scrimAlpha && areas.equals(other.areas);
    }

    @Override
    public int hashCode() {
        return 31 * areas.hashCode() + scrimAlpha;
    }
}
