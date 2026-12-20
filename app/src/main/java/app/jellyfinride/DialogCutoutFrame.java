package app.jellyfinride;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.widget.FrameLayout;

import java.util.List;

/**
 * Holds the player on a black backdrop and, while Peloton popups are open, dims it the way Peloton
 * dims its own screen and leaves holes where the popups are.
 *
 * <p>The player window sits above every app window, popups included, so the holes are what let
 * the popups underneath show through. The backdrop is drawn here rather than as the view's
 * background, which Android paints before this clip and would fill the holes.
 */
final class DialogCutoutFrame extends FrameLayout {
    private static final float POPUP_CORNER_RADIUS_PX = 12;

    private final Path cutout = new Path();
    private int scrimColor = Color.TRANSPARENT;

    DialogCutoutFrame(Context context) {
        super(context);
    }

    /** {@code popups} are in this view's coordinates; an empty list means none are open. */
    void setPopups(List<Rect> popups, int scrimAlpha) {
        cutout.reset();
        for (Rect popup : popups) {
            cutout.addRoundRect(new RectF(popup), POPUP_CORNER_RADIUS_PX, POPUP_CORNER_RADIUS_PX,
                    Path.Direction.CW);
        }
        scrimColor = Color.argb(scrimAlpha, 0, 0, 0);
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        int saved = canvas.save();
        if (!cutout.isEmpty()) canvas.clipOutPath(cutout);
        canvas.drawColor(Color.BLACK);
        super.dispatchDraw(canvas);
        canvas.drawColor(scrimColor);
        canvas.restoreToCount(saved);
    }
}
