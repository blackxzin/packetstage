package io.github.blackxzin.packetstage.desktop;

import javafx.application.Platform;

import java.util.concurrent.atomic.AtomicBoolean;

final class FxTestSupport {
    private static final AtomicBoolean STARTED = new AtomicBoolean(false);

    private FxTestSupport() {}

    static void ensureStarted() {
        if (STARTED.compareAndSet(false, true)) {
            // Sem shutdown hook com Platform.exit(): ele espera a thread do JavaFX
            // durante o desligamento da JVM e trava o worker de teste do Gradle.
            Platform.startup(() -> Platform.setImplicitExit(false));
        }
    }
}
