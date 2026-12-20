package app.jellyfinride;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/**
 * Round button beside the player that switches theater mode, styled like Peloton's own
 * fullscreen button: arrows pointing out to enlarge, in to shrink back. Pressing and holding it
 * opens the server setup page.
 */
final class TheaterToggle {
    static final int SIZE_PX = 48;
    private static final int BUTTON_COLOR = Color.rgb(50, 49, 56);
    private static final float ARROW_STROKE_PX = 3;
    // Arrow geometry, as fractions of the button size.
    private static final float ARROW_INNER = 0.40f;
    private static final float ARROW_OUTER = 0.29f;
    private static final float ARROW_HEAD = 0.13f;

    private final WindowManager windowManager;
    private final ToggleView view;
    private boolean shown;
    private int shownX = Integer.MIN_VALUE;
    private int shownY = Integer.MIN_VALUE;

    TheaterToggle(Context context, Runnable onTap, Runnable onLongPress) {
        windowManager = context.getSystemService(WindowManager.class);
        view = new ToggleView(context);
        view.setOnClickListener(v -> onTap.run());
        view.setOnLongClickListener(v -> {
            onLongPress.run();
            return true;
        });
    }

    void showAt(int x, int y, boolean theater) {
        if (view.theater != theater) {
            view.theater = theater;
            view.invalidate();
        }
        if (shown && x == shownX && y == shownY) return;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                SIZE_PX, SIZE_PX,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = x;
        params.y = y;
        if (shown) {
            windowManager.updateViewLayout(view, params);
        } else {
            windowManager.addView(view, params);
            shown = true;
        }
        shownX = x;
        shownY = y;
    }

    void hide() {
        if (!shown) return;
        windowManager.removeViewImmediate(view);
        shown = false;
    }

    private static final class ToggleView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean theater;

        ToggleView(Context context) {
            super(context);
            fill.setColor(BUTTON_COLOR);
            stroke.setColor(Color.WHITE);
            stroke.setStrokeWidth(ARROW_STROKE_PX);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            setContentDescription("Theater mode");
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float size = getWidth();
            float center = size / 2;
            canvas.drawCircle(center, center, center, fill);
            // One arrow toward the top-right corner and one toward the bottom-left, pointing
            // outward to enlarge or inward to shrink.
            drawArrow(canvas, size, 1, -1);
            drawArrow(canvas, size, -1, 1);
        }

        private void drawArrow(Canvas canvas, float size, int dx, int dy) {
            float c = size / 2;
            float nearX = c + dx * size * (0.5f - ARROW_INNER);
            float nearY = c + dy * size * (0.5f - ARROW_INNER);
            float farX = c + dx * size * ARROW_OUTER;
            float farY = c + dy * size * ARROW_OUTER;
            canvas.drawLine(nearX, nearY, farX, farY, stroke);
            float tipX = theater ? nearX : farX;
            float tipY = theater ? nearY : farY;
            int sx = theater ? dx : -dx;
            int sy = theater ? dy : -dy;
            float head = size * ARROW_HEAD;
            canvas.drawLine(tipX, tipY, tipX + sx * head, tipY, stroke);
            canvas.drawLine(tipX, tipY, tipX, tipY + sy * head, stroke);
        }
    }
}
