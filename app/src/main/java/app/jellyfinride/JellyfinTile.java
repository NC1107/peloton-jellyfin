package app.jellyfinride;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The Jellyfin tile drawn on Peloton's Entertainment page, styled like Peloton's own tiles. */
final class JellyfinTile {
    private static final float CORNER_RADIUS_PX = 14;

    private final WindowManager windowManager;
    private final View view;
    private final Rect shownBounds = new Rect();
    private boolean attached;

    JellyfinTile(Context context, Runnable onTap) {
        windowManager = context.getSystemService(WindowManager.class);
        view = buildView(context);
        view.setOnClickListener(v -> onTap.run());
    }

    void showAt(Rect bounds) {
        if (attached && shownBounds.equals(bounds)) return;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                bounds.width(), bounds.height(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = bounds.left;
        params.y = bounds.top;
        if (attached) {
            windowManager.updateViewLayout(view, params);
        } else {
            windowManager.addView(view, params);
        }
        shownBounds.set(bounds);
        attached = true;
    }

    void hide() {
        if (!attached) return;
        windowManager.removeView(view);
        attached = false;
    }

    private static View buildView(Context context) {
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#AA5CC3"), Color.parseColor("#00A4DC")});
        background.setCornerRadius(CORNER_RADIUS_PX);

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setBackground(background);
        layout.addView(label(context, "Jellyfin", 54, true));
        layout.addView(label(context, "your media server", 22, false));
        return layout;
    }

    private static TextView label(Context context, String text, float sizePx, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(Color.WHITE);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx);
        view.setGravity(Gravity.CENTER);
        if (bold) view.setTypeface(view.getTypeface(), Typeface.BOLD);
        return view;
    }
}
