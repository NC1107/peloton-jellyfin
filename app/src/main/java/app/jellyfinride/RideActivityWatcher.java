package app.jellyfinride;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;

/**
 * Tells whether Peloton's ride screen is still on screen, from usage events.
 *
 * <p>Peloton's dialogs over the ride (Bluetooth audio, heart rate, guidance) are activities of
 * their own and hide the ride's window from accessibility. They only pause the ride screen,
 * while leaving the ride stops it, so the ride counts as visible until it is stopped.
 */
final class RideActivityWatcher {
    private static final String RIDE_ACTIVITY =
            "com.onepeloton.freestyle.consolidated.activity.FreestyleWorkoutActivity";
    private static final long INITIAL_LOOKBACK_MS = 60_000;

    private final UsageStatsManager usageStats;
    private long readUpTo = System.currentTimeMillis() - INITIAL_LOOKBACK_MS;
    private boolean rideVisible;

    RideActivityWatcher(Context context) {
        usageStats = context.getSystemService(UsageStatsManager.class);
    }

    boolean refresh() {
        long now = System.currentTimeMillis();
        UsageEvents events = usageStats.queryEvents(readUpTo, now);
        UsageEvents.Event event = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            if (!RIDE_ACTIVITY.equals(event.getClassName())) continue;
            switch (event.getEventType()) {
                case UsageEvents.Event.ACTIVITY_RESUMED:
                    rideVisible = true;
                    break;
                case UsageEvents.Event.ACTIVITY_STOPPED:
                    rideVisible = false;
                    break;
                default:
                    break;
            }
        }
        readUpTo = now;
        return rideVisible;
    }
}
