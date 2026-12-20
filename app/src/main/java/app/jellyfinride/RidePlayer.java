package app.jellyfinride;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Jellyfin's web client, laid over Peloton's ride screen. Until a server is set up it shows a
 * page asking for the server's address.
 */
final class RidePlayer {
    private static final String SETUP_PAGE = "file:///android_asset/setup.html";
    // The setup page asks to connect by navigating here, so the app sees which page is asking.
    private static final String CONNECT_REQUEST = "jellyfinride://connect";
    private static final float CORNER_RADIUS_PX = 8;
    // Reports when a text field gains or loses focus, so the window can take the keyboard only
    // while the rider types.
    private static final String TYPING_WATCHER = "(function () {"
            + "if (window.__jellyfinRideTyping) return; window.__jellyfinRideTyping = true;"
            + "var nonText = /^(button|checkbox|color|file|image|radio|range|reset|submit)$/i;"
            + "function typing(el) { return !!el && (el.isContentEditable || el.tagName === 'TEXTAREA'"
            + " || (el.tagName === 'INPUT' && !nonText.test(el.type))); }"
            + "document.addEventListener('focusin', function (e) { JellyfinRide.setTyping(typing(e.target)); }, true);"
            + "document.addEventListener('focusout', function () { setTimeout(function () {"
            + " JellyfinRide.setTyping(typing(document.activeElement)); }, 0); }, true);"
            + "})();";

    private final Context context;
    private final Settings settings;
    private final WindowManager windowManager;
    private final Handler mainThread = new Handler(Looper.getMainLooper());
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final Rect shownArea = new Rect();
    private DialogCutoutFrame frame;
    private WebView webView;
    private PelotonPopups shownPopups = PelotonPopups.NONE;
    private final Rect shownInsets = new Rect();
    private boolean typing;

    RidePlayer(Context context, Settings settings) {
        this.context = context;
        this.settings = settings;
        windowManager = context.getSystemService(WindowManager.class);
    }

    /**
     * Shows the player over {@code area} (or where it already is, when null), with Jellyfin kept
     * {@code insets} clear of the area's edges and black behind them. With no popups it takes
     * touches; under popups it is dimmed, cut away where they are, and lets touches through.
     */
    void show(Rect area, Rect insets, PelotonPopups popups) {
        boolean created = frame == null;
        if (created && area == null) return;
        Rect target = area != null ? area : new Rect(shownArea);
        if (!created && shownArea.equals(target) && shownInsets.equals(insets)
                && shownPopups.equals(popups)) return;
        if (created) {
            webView = buildWebView();
            frame = buildFrame(webView);
        }

        List<Rect> popupsInFrame = new ArrayList<>();
        for (Rect popup : popups.areas) {
            Rect inFrame = new Rect(popup);
            inFrame.offset(-target.left, -target.top);
            popupsInFrame.add(inFrame);
        }
        frame.setPopups(popupsInFrame, popups.scrimAlpha);
        FrameLayout.LayoutParams content = (FrameLayout.LayoutParams) webView.getLayoutParams();
        content.setMargins(insets.left, insets.top, insets.right, insets.bottom);
        webView.setLayoutParams(content);

        boolean outlineChanged = shownInsets.right != insets.right;
        shownArea.set(target);
        shownPopups = popups;
        shownInsets.set(insets);
        if (created) {
            windowManager.addView(frame, layoutParams());
            loadStartPage();
        } else {
            windowManager.updateViewLayout(frame, layoutParams());
        }
        if (outlineChanged) frame.invalidateOutline();
    }

    /**
     * Gives focus back to Peloton once the rider puts the keyboard away, which leaves the text
     * field itself focused.
     */
    void keyboardClosed() {
        if (typing) webView.evaluateJavascript("document.activeElement && document.activeElement.blur()", null);
    }

    /** Shows the server setup page, to connect to a different server. */
    void openSetup() {
        if (webView != null) webView.loadUrl(setupPageUrl());
    }

    private String setupPageUrl() {
        String server = settings.serverUrl();
        return server == null ? SETUP_PAGE
                : Uri.parse(SETUP_PAGE).buildUpon().appendQueryParameter("server", server).toString();
    }

    void stop() {
        if (frame == null) return;
        windowManager.removeViewImmediate(frame);
        webView.destroy();
        webView = null;
        frame = null;
        shownPopups = PelotonPopups.NONE;
        typing = false;
        CookieManager.getInstance().flush();
    }

    private void loadStartPage() {
        String server = settings.serverUrl();
        webView.loadUrl(server == null ? setupPageUrl() : server + "/web/");
    }

    /**
     * Peloton treats whichever window has input focus as the app in use, and switches its own
     * overlays off for other apps; so the player takes focus only while the rider types.
     */
    private WindowManager.LayoutParams layoutParams() {
        boolean interactive = shownPopups.isEmpty();
        int flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        if (!interactive || !typing) flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        if (!interactive) flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                shownArea.width(), shownArea.height(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = shownArea.left;
        params.y = shownArea.top;
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN;
        return params;
    }

    private void setTyping(boolean nowTyping) {
        if (frame == null || typing == nowTyping) return;
        typing = nowTyping;
        windowManager.updateViewLayout(frame, layoutParams());
        if (typing) showKeyboardOnceFocused();
    }

    /**
     * The window only becomes focusable after the tap that focused the field, and the keyboard
     * attaches only to a focused window, which the system grants a moment later.
     */
    private void showKeyboardOnceFocused() {
        DialogCutoutFrame target = frame;
        ViewTreeObserver.OnWindowFocusChangeListener[] listener = {null};
        listener[0] = hasFocus -> {
            if (!hasFocus) return;
            target.getViewTreeObserver().removeOnWindowFocusChangeListener(listener[0]);
            if (frame != target || !typing) return;
            webView.requestFocus();
            context.getSystemService(InputMethodManager.class).showSoftInput(webView, 0);
        };
        target.getViewTreeObserver().addOnWindowFocusChangeListener(listener[0]);
    }

    private void connect(String typedAddress) {
        network.execute(() -> {
            JellyfinServer server;
            try {
                server = JellyfinServer.find(typedAddress);
            } catch (IOException e) {
                mainThread.post(() -> reportConnectResult(false, e.getMessage()));
                return;
            }
            mainThread.post(() -> {
                settings.setServerUrl(server.baseUrl);
                reportConnectResult(true, "Connected to " + server.name + ".");
                if (webView != null) webView.loadUrl(server.webUrl());
            });
        });
    }

    private void reportConnectResult(boolean ok, String message) {
        if (webView == null) return;
        webView.evaluateJavascript("window.onConnectResult(" + ok + ", "
                + JSONObject.quote(message) + ")", null);
    }

    private DialogCutoutFrame buildFrame(WebView content) {
        DialogCutoutFrame view = new DialogCutoutFrame(context);
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                // Theater mode runs edge to edge, where rounded corners would show Peloton behind.
                float radius = shownInsets.right > 0 ? 0 : CORNER_RADIUS_PX;
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        view.setClipToOutline(true);
        view.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        return view;
    }

    // Jellyfin's web client is a JavaScript app; it cannot run without it.
    @SuppressLint("SetJavaScriptEnabled")
    private WebView buildWebView() {
        WebView view = new WebView(context);
        view.setBackgroundColor(Color.BLACK);

        WebSettings webSettings = view.getSettings();
        webSettings.setJavaScriptEnabled(true);
        webSettings.setDomStorageEnabled(true);
        webSettings.setDatabaseEnabled(true);
        webSettings.setMediaPlaybackRequiresUserGesture(false);
        CookieManager.getInstance().setAcceptCookie(true);

        view.addJavascriptInterface(new TypingBridge(), "JellyfinRide");
        view.setWebChromeClient(new WebChromeClient());
        view.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView page, String url, Bitmap favicon) {
                setTyping(false);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView page, WebResourceRequest request) {
                Uri url = request.getUrl();
                if (!url.toString().startsWith(CONNECT_REQUEST)) return false;
                // Only the bundled setup page may change the server, not the server's own pages.
                String current = page.getUrl();
                if (current != null && current.startsWith(SETUP_PAGE)) {
                    String address = url.getQueryParameter("address");
                    connect(address == null ? "" : address);
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView page, String url) {
                page.evaluateJavascript(TYPING_WATCHER, null);
            }
        });
        return view;
    }

    /** Lets pages report text field focus. Calls arrive on a WebView thread. */
    private final class TypingBridge {
        @JavascriptInterface
        public void setTyping(boolean typing) {
            mainThread.post(() -> RidePlayer.this.setTyping(typing));
        }
    }
}
