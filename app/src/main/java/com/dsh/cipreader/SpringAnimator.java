package com.dsh.cipreader;

import android.os.SystemClock;
import android.view.Choreographer;

/** Small spring integrator for indicator motion; no AndroidX dependency. */
final class SpringAnimator implements Choreographer.FrameCallback {
    interface Listener {
        void onSpringUpdate(float value);
    }

    private static final float OMEGA = 16f;
    private static final float ZETA = 0.62f;
    private static final float STOP_DISTANCE = 0.35f;
    private static final float STOP_VELOCITY = 2.5f;

    private final Listener listener;
    private float value;
    private float velocity;
    private float target;
    private long lastFrameNanos;
    private boolean running;

    SpringAnimator(Listener listener) {
        this.listener = listener;
    }

    void snapTo(float v) {
        cancel();
        value = v;
        target = v;
        listener.onSpringUpdate(value);
    }

    void animateTo(float v) {
        cancel();
        target = v;
        lastFrameNanos = SystemClock.uptimeMillis() * 1_000_000L;
        running = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    void cancel() {
        if (running) {
            Choreographer.getInstance().removeFrameCallback(this);
            running = false;
        }
    }

    boolean isRunning() {
        return running;
    }

    float value() {
        return value;
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        if (lastFrameNanos == 0L) {
            lastFrameNanos = frameTimeNanos;
            Choreographer.getInstance().postFrameCallback(this);
            return;
        }
        float dt = (frameTimeNanos - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = frameTimeNanos;
        dt = Math.min(0.032f, Math.max(0.001f, dt));

        float k = OMEGA * OMEGA;
        float c = 2f * ZETA * OMEGA;
        float accel = -k * (value - target) - c * velocity;
        velocity += accel * dt;
        value += velocity * dt;
        listener.onSpringUpdate(value);

        if (Math.abs(value - target) < STOP_DISTANCE
                && Math.abs(velocity) < STOP_VELOCITY) {
            value = target;
            velocity = 0f;
            running = false;
            listener.onSpringUpdate(value);
            return;
        }
        Choreographer.getInstance().postFrameCallback(this);
    }
}
