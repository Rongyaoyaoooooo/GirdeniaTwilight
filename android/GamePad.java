package org.girdenia.twilight;

import android.app.Presentation;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;

final class GamePad extends Presentation implements SurfaceHolder.Callback {
    private static native void lowerSurface(Surface surface, int width, int height);
    private static native void lowerTouch(boolean down, float x, float y);
    private final Handler ui = new Handler(Looper.getMainLooper());
    final Front front;
    private long downAt;
    private float tx, ty;
    private boolean tracking, blocked;
    private android.view.View shade;

    void setBlocked(boolean value) {
        blocked = value;
        if (value) {
            tracking = false;
            ui.removeCallbacks(release);
            lowerTouch(false,0,0);
        }
        if (shade != null) shade.setVisibility(value ? android.view.View.VISIBLE : android.view.View.GONE);
    }
    private final Runnable release = () -> lowerTouch(false, tx, ty);

    GamePad(Context context, Display display) {
        super(context, display);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON |
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        SurfaceView view = new SurfaceView(getContext());
        view.getHolder().addCallback(this);
        view.setOnTouchListener((v,event) -> {
            if (blocked) return true;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                ui.removeCallbacks(release);
                downAt = SystemClock.uptimeMillis();
                tracking = true;
            }
            if (!tracking) return true;
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL ||
                    (action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == 0))
                tracking = false;
            tx = event.getX(); ty = event.getY();
            // VPAD reads once per logic step. Keep a short tap through one
            // polling interval without adding latency to touch-down or drags.
            long delay = downAt + 45 - SystemClock.uptimeMillis();
            if (!tracking && action == MotionEvent.ACTION_UP && delay > 0)
                ui.postDelayed(release, delay);
            else lowerTouch(tracking, tx, ty);
            return true;
        });
        android.widget.FrameLayout layers = new android.widget.FrameLayout(getContext());
        layers.addView(view);
        front=new Front(getContext(),false);
        layers.addView(front);
        shade = new android.view.View(getContext());
        shade.setBackgroundColor(0x99000000);
        shade.setClickable(true);
        layers.addView(shade);
        setContentView(layers);
        setBlocked(blocked);
    }
    @Override public void surfaceCreated(SurfaceHolder holder) {}
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        lowerSurface(holder.getSurface(), width, height);
    }
    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        tracking = false;
        ui.removeCallbacks(release);
        lowerTouch(false,0,0);
        lowerSurface(null,0,0);
    }
}
