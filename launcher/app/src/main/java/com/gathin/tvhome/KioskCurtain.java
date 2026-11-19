package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/**
 * kiosk_guard: a black full-screen curtain that swallows every key while the TV is taken back from a stock
 * launcher to this one, so nothing can be pressed on the stock home in between.
 *
 * HomeKeyService shows it as an accessibility overlay, which needs no permission; KioskGuardService as an
 * application overlay when "Display over other apps" is granted. MainActivity.onResume takes it down, and
 * a timeout does too, so a launcher that never comes up cannot leave the TV behind a black screen.
 * Main thread only.
 */
final class KioskCurtain {
    /** The curtain comes down by itself after this long, whether Home came up or not. */
    static final long TIMEOUT_MS = 4000L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable TIMEOUT = KioskCurtain::hide;
    // Held only while the curtain is up (TIMEOUT_MS at most) and cleared by hide(), so the service context it
    // carries cannot outlive the curtain.
    @SuppressLint("StaticFieldLeak")
    private static View curtain;
    private static WindowManager windows;

    private KioskCurtain() { }

    /** Shows the curtain with the given window type; does nothing if it is already up or the window is refused. */
    static void show(Context context, int windowType) {
        if (curtain != null) return;
        WindowManager wm = context.getSystemService(WindowManager.class);
        if (wm == null) return;
        View view = build(context);
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, windowType,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                android.graphics.PixelFormat.OPAQUE);
        params.gravity = Gravity.CENTER;
        try {
            wm.addView(view, params);
        } catch (RuntimeException refused) {
            return;
        }
        curtain = view;
        windows = wm;
        view.requestFocus();
        MAIN.removeCallbacks(TIMEOUT);
        MAIN.postDelayed(TIMEOUT, TIMEOUT_MS);
    }

    static boolean showing() {
        return curtain != null;
    }

    static void hide() {
        MAIN.removeCallbacks(TIMEOUT);
        View view = curtain;
        WindowManager wm = windows;
        curtain = null;
        windows = null;
        if (view == null || wm == null) return;
        try {
            wm.removeViewImmediate(view);
        } catch (RuntimeException alreadyGone) {
            // the service that owned the window went away with it
        }
    }

    private static View build(Context context) {
        FrameLayout root = new FrameLayout(context);
        root.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.setBackgroundColor(Color.BLACK);
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);
        root.setOnKeyListener((v, keyCode, event) -> true);

        ProgressBar spinner = new ProgressBar(context);
        spinner.setIndeterminate(true);
        root.addView(spinner, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        TextView text = new TextView(context);
        text.setText(R.string.kiosk_curtain_text);
        text.setTextColor(Color.WHITE);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        text.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams textParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        textParams.bottomMargin = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 96,
                context.getResources().getDisplayMetrics());
        root.addView(text, textParams);
        return root;
    }
}
