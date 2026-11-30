package io.github.blackxzin.packetstage.desktop;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class LayoutDesktopTest {
    @Test void narrowWindowKeepsControlsInsideScene() throws Exception {
        assumeTrue(System.getenv("DISPLAY") != null, "JavaFX requer um display");
        double sceneWidth = 668, sceneHeight = 858;
        var result = new CompletableFuture<Void>();
        FxTestSupport.ensureStarted();
        Platform.runLater(() -> {
            Stage stage = new Stage();
            try {
                Workspace ui = new Workspace(new TopologyView.Actions() {
                    @Override public void select(String id) {}
                    @Override public void move(String id, double x, double y) {}
                });
                Scene scene = new Scene(ui, sceneWidth, sceneHeight);
                scene.getStylesheets().add(getClass().getResource("/workspace.css").toExternalForm());
                stage.setScene(scene);
                stage.show();
                ui.applyCss();
                ui.layout();

                List<Node> controls = List.of(ui.open, ui.save, ui.add, ui.connect, ui.settings,
                    ui.play, ui.pause, ui.step, ui.back, ui.fork, ui.runs);
                for (Node control : controls) {
                    double maxX = control.localToScene(control.getBoundsInLocal()).getMaxX();
                    assertTrue(maxX <= sceneWidth + 0.5,
                        control + " vaza da janela: maxX=" + maxX + " largura=" + sceneWidth);
                }
                result.complete(null);
            } catch (Throwable failure) { result.completeExceptionally(failure); }
            finally { stage.close(); }
        });
        result.get(20, TimeUnit.SECONDS);
    }
}
