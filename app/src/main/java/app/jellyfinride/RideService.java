package app.jellyfinride;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Puts Jellyfin into Peloton's ride screen.
 *
 * <p>A Jellyfin tile sits above the Entertainment page's tile grid. Tapping it opens the YouTube
 * tile and confirms Peloton's navigation prompt, so Peloton opens its normal ride screen with
 * workout metrics. Jellyfin's web client is then laid over that screen. Opening YouTube directly
 * still plays YouTube, since the player only follows a Jellyfin tile tap.
 */
public class RideService extends AccessibilityService {
    private static final long POLL_INTERVAL_MS = 500;
    private static final long TAP_DURATION_MS = 50;
    // Lets the Jellyfin tile's window go away before tapping Peloton's tile.
    private static final long TAP_AFTER_TILE_REMOVED_MS = 150;
    private static final long HANDOFF_TIMEOUT_MS = 15_000;
    // The ride screen's video area briefly vanishes while Peloton re-lays it out.
    private static final long RIDE_GONE_GRACE_MS = 1_500;
    // Theater mode keeps this column on the right clear of Jellyfin, for the toggle button.
    private static final int TOGGLE_COLUMN_PX = 90;

    private enum Mode { IDLE, OPENING_RIDE, PLAYING }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable pollTask = this::poll;
    private final Point screenSize = new Point();
    private Settings settings;
    private JellyfinTile tile;
    private RidePlayer player;
    private TheaterToggle theaterToggle;
    private RideActivityWatcher rideWatcher;
    private Mode mode = Mode.IDLE;
    private long modeSince;
    private long rideLastSeen;
    private Rect lastHandoffTile;
    private Rect lastPlayerArea;
    private boolean keyboardWasUp;

    @Override
    protected void onServiceConnected() {
        settings = new Settings(this);
        tile = new JellyfinTile(this, this::onTileTapped);
        player = new RidePlayer(this, settings);
        theaterToggle = new TheaterToggle(this, this::onTheaterToggled, this::onTheaterLongPressed);
        rideWatcher = new RideActivityWatcher(this);
        getSystemService(WindowManager.class).getDefaultDisplay().getRealSize(screenSize);
        handler.post(pollTask);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Peloton suppresses accessibility events, so its screen is tracked by polling instead.
    }

    @Override
    public void onInterrupt() {
        tile.hide();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (tile != null) tile.hide();
        if (player != null) player.stop();
        if (theaterToggle != null) theaterToggle.hide();
        super.onDestroy();
    }

    private void poll() {
        PelotonScreen screen = PelotonScreen.read(this, screenSize);
        boolean rideVisible = rideWatcher.refresh();
        switch (mode) {
            case IDLE:
                showTileIfPresent(screen);
                break;
            case OPENING_RIDE:
                continueOpeningRide(screen);
                break;
            case PLAYING:
                keepPlaying(screen, rideVisible);
                break;
        }
        handler.postDelayed(pollTask, POLL_INTERVAL_MS);
    }

    private void showTileIfPresent(PelotonScreen screen) {
        lastHandoffTile = screen.handoffTile;
        if (screen.jellyfinTileSlot == null) {
            tile.hide();
        } else {
            tile.showAt(screen.jellyfinTileSlot);
        }
    }

    private void onTileTapped() {
        if (lastHandoffTile == null) return;
        Rect target = new Rect(lastHandoffTile);
        tile.hide();
        enter(Mode.OPENING_RIDE);
        handler.postDelayed(() -> tap(target), TAP_AFTER_TILE_REMOVED_MS);
    }

    private void continueOpeningRide(PelotonScreen screen) {
        if (screen.playerArea != null) {
            enter(Mode.PLAYING);
            keepPlaying(screen, true);
            return;
        }
        if (screen.confirmButton != null
                && !screen.confirmButton.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            Rect button = new Rect();
            screen.confirmButton.getBoundsInScreen(button);
            tap(button);
        }
        if (SystemClock.uptimeMillis() - modeSince > HANDOFF_TIMEOUT_MS) enter(Mode.IDLE);
    }

    private void keepPlaying(PelotonScreen screen, boolean rideVisible) {
        long now = SystemClock.uptimeMillis();
        if (rideVisible) rideLastSeen = now;
        if (screen.playerArea != null) lastPlayerArea = screen.playerArea;
        if (screen.playerArea == null && !rideVisible) {
            if (now - rideLastSeen > RIDE_GONE_GRACE_MS) stopPlaying();
            return;
        }
        // Something covers the ride screen that cannot be read, so keep the player out of its way.
        PelotonPopups popups = screen.playerArea == null && screen.popups.isEmpty()
                ? PelotonPopups.coveringEverything()
                : screen.popups;
        boolean theater = settings.theater() && lastPlayerArea != null;
        Rect area = theater ? PelotonScreen.theaterArea(screenSize) : screen.playerArea;
        Rect insets = new Rect(0, 0, theater ? TOGGLE_COLUMN_PX : 0,
                keyboardOverlap(area != null ? area : lastPlayerArea, screen.keyboard));
        player.show(area, insets, popups);
        if (keyboardWasUp && screen.keyboard == null) player.keyboardClosed();
        keyboardWasUp = screen.keyboard != null;
        placeTheaterToggle(popups, screen.keyboard);
    }

    /**
     * Overlays are not resized for the keyboard, so Jellyfin is lifted above it to keep the field
     * being typed in visible; the player's black frame stays to hide the ride's video behind it.
     */
    private static int keyboardOverlap(Rect area, Rect keyboard) {
        if (area == null || keyboard == null) return 0;
        return Math.max(0, Math.min(area.bottom - keyboard.top, area.height() - 1));
    }

    /**
     * The toggle sits in the right margin at the player's bottom edge: clear of Peloton's top
     * controls, the post-workout summary panel, and Jellyfin itself in both modes.
     */
    private void placeTheaterToggle(PelotonPopups popups, Rect keyboard) {
        // The toggle's window would draw over the keyboard's keys.
        if (!popups.isEmpty() || lastPlayerArea == null || keyboard != null) {
            theaterToggle.hide();
            return;
        }
        int x = screenSize.x - (TOGGLE_COLUMN_PX + TheaterToggle.SIZE_PX) / 2;
        int y = lastPlayerArea.bottom - TheaterToggle.SIZE_PX;
        theaterToggle.showAt(x, y, settings.theater());
    }

    private void onTheaterToggled() {
        settings.setTheater(!settings.theater());
        pollNow();
    }

    private void onTheaterLongPressed() {
        player.openSetup();
    }

    private void pollNow() {
        handler.removeCallbacks(pollTask);
        poll();
    }

    private void stopPlaying() {
        player.stop();
        theaterToggle.hide();
        lastPlayerArea = null;
        keyboardWasUp = false;
        enter(Mode.IDLE);
    }

    private void enter(Mode next) {
        mode = next;
        modeSince = SystemClock.uptimeMillis();
        rideLastSeen = modeSince;
    }

    private void tap(Rect target) {
        Path path = new Path();
        path.moveTo(target.exactCenterX(), target.exactCenterY());
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, TAP_DURATION_MS))
                .build();
        dispatchGesture(gesture, null, null);
    }
}
