package abcs.tugella;

import android.view.View;
import java.util.concurrent.atomic.AtomicBoolean;

/** The decoder updates a persistent bitmap. Schedule only one draw per frame. */
public final class FrameRefresh implements Runnable, View.OnLayoutChangeListener,
        View.OnAttachStateChangeListener {
    private final View canvas;
    private final AtomicBoolean pending = new AtomicBoolean();

    public FrameRefresh(View canvas) {
        this.canvas = canvas;
        canvas.addOnLayoutChangeListener(this);
        canvas.addOnAttachStateChangeListener(this);
    }

    public void request() {
        if (canvas.isAttachedToWindow() && pending.compareAndSet(false, true))
            canvas.postOnAnimation(this);
    }

    @Override public void run() {
        pending.set(false);
        canvas.invalidate();
    }

    @Override public void onLayoutChange(View v, int l, int t, int r, int b,
            int oldL, int oldT, int oldR, int oldB) {
        if (l != oldL || t != oldT || r != oldR || b != oldB) request();
    }

    @Override public void onViewDetachedFromWindow(View v) {
        v.removeCallbacks(this);
        pending.set(false);
    }

    @Override public void onViewAttachedToWindow(View v) { request(); }
}
