package io.github.blackxzin.packetstage.desktop;

import javafx.animation.AnimationTimer;

import java.util.function.DoubleSupplier;

final class Playback extends AnimationTimer {
    interface Target {
        boolean hasNext();
        long currentTime();
        long nextTime();
        void advance();
        void draw(double virtualTime);
        void playing(boolean value);
    }

    private final Target target;
    private final DoubleSupplier speed;
    private long previous;
    private double elapsed;

    Playback(Target target, DoubleSupplier speed) {
        this.target = target;
        this.speed = speed;
    }
    void play() {
        if (!target.hasNext()) return;
        previous = 0;
        target.playing(true);
        start();
    }
    void pause() {
        stop();
        previous = 0;
        target.playing(false);
    }
    void reset() {
        pause();
        elapsed = 0;
    }
    @Override public void handle(long now) {
        if (!target.hasNext()) { reset(); return; }
        if (previous == 0) previous = now;
        elapsed += (now-previous)/1_000_000d*speed.getAsDouble();
        previous = now;
        long from = target.currentTime(), to = target.nextTime();
        // Make short link traversals visible and compress long periods without events.
        double duration = Math.clamp((double)to-from,200,1250);
        if (elapsed < duration) target.draw(from+((double)to-from)*elapsed/duration);
        else {
            elapsed = 0;
            target.advance();
            if (!target.hasNext()) reset();
        }
    }
}
