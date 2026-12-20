package app.jellyfinride;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Point;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.List;

/** What Peloton's app is showing right now, read from the accessibility tree. */
final class PelotonScreen {
    private static final String PELOTON_PACKAGE = "com.peloton.activity";
    private static final String HANDOFF_TILE_LABEL = "YouTube";
    private static final String ENTERTAINMENT_HEADING = "Entertainment";
    // Peloton's vertical gap between rows of Entertainment tiles.
    private static final int TILE_ROW_GAP_PX = 18;
    // The Jellyfin tile spans this many of the grid's right-hand columns, above the grid.
    private static final int JELLYFIN_TILE_COLUMNS = 2;
    private static final String RIDE_VIDEO_AREA_ID = PELOTON_PACKAGE + ":id/webview_rounded_parent";
    private static final String CONFIRM_NAVIGATION_BUTTON = "CONTINUE";
    private static final String CONTENT_ID = "android:id/content";
    // The ride screen's own layout; anything else under the window's content is a popup layer,
    // such as the Settings menu.
    private static final String RIDE_LAYOUT_ID = PELOTON_PACKAGE + ":id/inclass_drawer";
    private static final String MODAL_SCRIM_ID = PELOTON_PACKAGE + ":id/modal_background";
    // Measured against screenshots of the same frame with and without each popup.
    private static final int MODAL_SCRIM_ALPHA = 102;      // Bluetooth, Heart Rate: 60% brightness
    private static final int FULL_SCREEN_SCRIM_ALPHA = 230; // Guidance sheet: 10% brightness
    // A view at least this much of the screen is a scrim or container, not popup content.
    private static final float COVERING_WIDTH_FRACTION = 0.9f;
    private static final float COVERING_HEIGHT_FRACTION = 0.8f;
    // Matches the space Peloton leaves between its controls and the video area.
    private static final int PLAYER_MARGIN_PX = 24;
    // Peloton's stats bar is not in the accessibility tree, so its space is reserved by measurement.
    private static final int STATS_BAR_HEIGHT_PX = 118;

    /**
     * Bounds of the YouTube tile on the Entertainment page, when that page is on top. Opening it
     * is how the Jellyfin tile reaches Peloton's ride screen.
     */
    final Rect handoffTile;
    /** Where the Jellyfin tile goes: the empty space beside the heading, above the tile grid. */
    final Rect jellyfinTileSlot;
    /**
     * Where the player goes, while a ride screen exists at all: the ride screen's video area,
     * stretched up and down into the empty space between Peloton's controls and stats.
     */
    final Rect playerArea;
    /** Peloton popups over the ride screen. */
    final PelotonPopups popups;
    /** The "Confirm navigation" dialog's continue button, when that dialog is on top. */
    final AccessibilityNodeInfo confirmButton;
    /** The on-screen keyboard's bounds, while it is up. */
    final Rect keyboard;

    private PelotonScreen(Rect handoffTile, Rect jellyfinTileSlot, Rect playerArea,
                          PelotonPopups popups, AccessibilityNodeInfo confirmButton, Rect keyboard) {
        this.handoffTile = handoffTile;
        this.jellyfinTileSlot = jellyfinTileSlot;
        this.playerArea = playerArea;
        this.popups = popups;
        this.confirmButton = confirmButton;
        this.keyboard = keyboard;
    }

    static PelotonScreen read(AccessibilityService service, Point screenSize) {
        AccessibilityNodeInfo topApp = null;
        int topLayer = Integer.MIN_VALUE;
        Rect rideVideoArea = null;
        AccessibilityNodeInfo rideWindowRoot = null;
        int rideLayer = Integer.MIN_VALUE;
        List<AccessibilityWindowInfo> pelotonWindows = new ArrayList<>();
        Rect keyboard = null;

        for (AccessibilityWindowInfo window : service.getWindows()) {
            if (window.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                keyboard = new Rect();
                window.getBoundsInScreen(keyboard);
                continue;
            }
            if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo root = window.getRoot();
            if (root == null) continue;
            if (window.getLayer() > topLayer) {
                topLayer = window.getLayer();
                topApp = root;
            }
            if (!PELOTON_PACKAGE.contentEquals(String.valueOf(root.getPackageName()))) continue;
            pelotonWindows.add(window);
            Rect area = boundsOf(firstById(root, RIDE_VIDEO_AREA_ID));
            if (area != null) {
                rideVideoArea = area;
                rideWindowRoot = root;
                rideLayer = window.getLayer();
            }
        }

        boolean pelotonOnTop = topApp != null
                && PELOTON_PACKAGE.contentEquals(String.valueOf(topApp.getPackageName()));
        List<AccessibilityNodeInfo> pageNodes = new ArrayList<>();
        if (pelotonOnTop) collect(topApp, pageNodes);
        Rect handoffTile = boundsOf(withDescription(pageNodes, HANDOFF_TILE_LABEL));
        Rect jellyfinTileSlot = handoffTile == null ? null : jellyfinTileSlot(pageNodes, handoffTile);
        PelotonPopups popups = pelotonOnTop
                ? popups(pelotonWindows, rideWindowRoot, rideLayer, topLayer, screenSize)
                : PelotonPopups.NONE;
        AccessibilityNodeInfo confirmButton = pelotonOnTop ? firstByText(topApp, CONFIRM_NAVIGATION_BUTTON) : null;
        Rect playerArea = rideVideoArea == null ? null : stretchIntoFreeSpace(rideVideoArea, rideWindowRoot, screenSize);
        return new PelotonScreen(handoffTile, jellyfinTileSlot, playerArea, popups, confirmButton, keyboard);
    }

    /**
     * Theater mode: everything above the stats bar, so Peloton's live stats stay in view while
     * its top controls are covered.
     */
    static Rect theaterArea(Point screenSize) {
        return new Rect(0, 0, screenSize.x, screenSize.y - STATS_BAR_HEIGHT_PX - PLAYER_MARGIN_PX);
    }

    /**
     * Movies are 16:9 and the video area is wider than that, so only height makes the picture
     * bigger. The limits are the nearest visible Peloton views above and below the area, and the
     * stats bar's spot, which stays reserved even while collapsed: nothing reports its state.
     */
    private static Rect stretchIntoFreeSpace(Rect videoArea, AccessibilityNodeInfo rideWindowRoot,
                                             Point screenSize) {
        int top = 0;
        int bottom = screenSize.y - STATS_BAR_HEIGHT_PX;
        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        // Popup layers such as the Settings menu come and go; only the ride layout sets the space.
        AccessibilityNodeInfo rideLayout = firstById(rideWindowRoot, RIDE_LAYOUT_ID);
        collectOutsideVideo(rideLayout != null ? rideLayout : rideWindowRoot, nodes);
        for (AccessibilityNodeInfo node : nodes) {
            if (node.getChildCount() > 0 || !node.isVisibleToUser()) continue;
            Rect bounds = boundsOf(node);
            if (bounds == null || bounds.right <= videoArea.left || bounds.left >= videoArea.right) continue;
            if (bounds.bottom <= videoArea.top) top = Math.max(top, bounds.bottom);
            if (bounds.top >= videoArea.bottom) bottom = Math.min(bottom, bounds.top);
        }
        Rect stretched = new Rect(videoArea);
        stretched.top = Math.min(videoArea.top, top + PLAYER_MARGIN_PX);
        stretched.bottom = Math.max(videoArea.bottom, bottom - PLAYER_MARGIN_PX);
        return stretched;
    }

    /**
     * Popups come three ways: small windows above the ride screen (Ready to Workout, the pause
     * tooltip), full-screen dialog windows that hide the ride screen from accessibility entirely
     * (Bluetooth, Heart Rate, Guidance), and layers inside the ride window itself (Settings menu).
     */
    private static PelotonPopups popups(List<AccessibilityWindowInfo> pelotonWindows,
                                        AccessibilityNodeInfo rideWindowRoot, int rideLayer,
                                        int topLayer, Point screenSize) {
        PelotonPopups popups = PelotonPopups.NONE;
        for (AccessibilityWindowInfo window : pelotonWindows) {
            boolean popupWindow = rideWindowRoot != null ? window.getLayer() > rideLayer
                    : window.getLayer() == topLayer;
            if (popupWindow) popups = popups.plus(windowPopup(window, screenSize));
        }
        if (rideWindowRoot != null) {
            AccessibilityNodeInfo content = firstById(rideWindowRoot, CONTENT_ID);
            for (int i = 0; content != null && i < content.getChildCount(); i++) {
                AccessibilityNodeInfo layer = content.getChild(i);
                if (layer == null || RIDE_LAYOUT_ID.equals(layer.getViewIdResourceName())) continue;
                popups = popups.plus(new PelotonPopups(contentAreas(layer, screenSize), 0));
            }
        }
        return popups;
    }

    private static PelotonPopups windowPopup(AccessibilityWindowInfo window, Point screenSize) {
        AccessibilityNodeInfo root = window.getRoot();
        if (root == null) return PelotonPopups.NONE;
        Rect bounds = new Rect();
        window.getBoundsInScreen(bounds);
        int scrimAlpha = 0;
        if (covers(bounds, screenSize)) {
            scrimAlpha = firstById(root, MODAL_SCRIM_ID) != null ? MODAL_SCRIM_ALPHA : FULL_SCREEN_SCRIM_ALPHA;
        }
        return new PelotonPopups(contentAreas(root, screenSize), scrimAlpha);
    }

    /** The bounds of the visible pieces under {@code node}, looking inside scrims and containers. */
    private static List<Rect> contentAreas(AccessibilityNodeInfo node, Point screenSize) {
        List<Rect> areas = new ArrayList<>();
        addContentAreas(node, screenSize, areas);
        return areas;
    }

    /**
     * Peloton's panels are never full-width, so a full-width view is a scrim or layout row; a bare
     * container of tappable cards (Guidance's carousel) is transparent between the cards.
     */
    private static void addContentAreas(AccessibilityNodeInfo node, Point screenSize, List<Rect> out) {
        Rect bounds = boundsOf(node);
        if (bounds == null) return;
        boolean fullWidth = bounds.width() >= screenSize.x * COVERING_WIDTH_FRACTION;
        if (!fullWidth && !isRowOfCards(node)) {
            out.add(bounds);
            return;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) addContentAreas(child, screenSize, out);
        }
    }

    private static boolean isRowOfCards(AccessibilityNodeInfo node) {
        if (node.isClickable() || node.getChildCount() < 2) return false;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null || !child.isClickable()) return false;
        }
        return true;
    }

    private static boolean covers(Rect bounds, Point screenSize) {
        return bounds.width() >= screenSize.x * COVERING_WIDTH_FRACTION
                && bounds.height() >= screenSize.y * COVERING_HEIGHT_FRACTION;
    }

    private static AccessibilityNodeInfo firstById(AccessibilityNodeInfo root, String id) {
        List<AccessibilityNodeInfo> matches = root.findAccessibilityNodeInfosByViewId(id);
        return matches.isEmpty() ? null : matches.get(0);
    }

    private static AccessibilityNodeInfo firstByText(AccessibilityNodeInfo root, String text) {
        for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(text)) {
            if (text.contentEquals(String.valueOf(node.getText()))) return node;
        }
        return null;
    }

    private static Rect jellyfinTileSlot(List<AccessibilityNodeInfo> pageNodes, Rect handoffTile) {
        List<Rect> row = new ArrayList<>();
        for (AccessibilityNodeInfo node : pageNodes) {
            Rect bounds = boundsOf(node);
            if (bounds != null && node.getContentDescription() != null
                    && bounds.top == handoffTile.top && bounds.height() == handoffTile.height()
                    && !containsBounds(row, bounds)) {
                row.add(bounds);
            }
        }
        if (row.size() < JELLYFIN_TILE_COLUMNS) return null;
        row.sort((a, b) -> Integer.compare(a.left, b.left));
        Rect firstColumn = row.get(row.size() - JELLYFIN_TILE_COLUMNS);
        Rect lastColumn = row.get(row.size() - 1);

        Rect heading = boundsOf(largestTextNode(pageNodes, ENTERTAINMENT_HEADING));
        int bottom = handoffTile.top - TILE_ROW_GAP_PX;
        int top = heading != null && heading.top < bottom ? heading.top : bottom - handoffTile.height() / 2;
        return new Rect(firstColumn.left, top, lastColumn.right, bottom);
    }

    private static boolean containsBounds(List<Rect> rects, Rect bounds) {
        for (Rect rect : rects) {
            if (rect.equals(bounds)) return true;
        }
        return false;
    }

    private static AccessibilityNodeInfo largestTextNode(List<AccessibilityNodeInfo> nodes, String text) {
        AccessibilityNodeInfo largest = null;
        int largestHeight = 0;
        for (AccessibilityNodeInfo node : nodes) {
            Rect bounds = boundsOf(node);
            if (bounds == null || !text.contentEquals(String.valueOf(node.getText()))) continue;
            if (bounds.height() > largestHeight) {
                largest = node;
                largestHeight = bounds.height();
            }
        }
        return largest;
    }

    private static AccessibilityNodeInfo withDescription(List<AccessibilityNodeInfo> nodes, String description) {
        for (AccessibilityNodeInfo node : nodes) {
            if (description.contentEquals(String.valueOf(node.getContentDescription()))) return node;
        }
        return null;
    }

    // The video area's own page scrolls past its edges, so its content says nothing about free space.
    private static void collectOutsideVideo(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out) {
        if (RIDE_VIDEO_AREA_ID.equals(node.getViewIdResourceName())) return;
        out.add(node);
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) collectOutsideVideo(child, out);
        }
    }

    // Peloton's Compose tiles are not found by findAccessibilityNodeInfosByText, so walk the tree.
    private static void collect(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out) {
        out.add(node);
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) collect(child, out);
        }
    }

    private static Rect boundsOf(AccessibilityNodeInfo node) {
        if (node == null) return null;
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        return bounds.isEmpty() ? null : bounds;
    }
}
