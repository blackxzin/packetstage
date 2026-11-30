package io.github.blackxzin.packetstage.desktop;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import io.github.blackxzin.packetstage.scenario.ScenarioFormatException;
import java.nio.file.Files;
import java.nio.file.Path;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class DemoDesktopTest {
    @Test void demoThroughDesktopControls(@TempDir Path temp) throws Exception {
        assumeTrue(System.getenv("DISPLAY") != null, "JavaFX requer um display");
        var result = new CompletableFuture<Void>();
        FxTestSupport.ensureStarted();
        Platform.runLater(() -> {
            Stage stage = new Stage();
            try {
                PacketStageApp app = new PacketStageApp();
                app.start(stage);
                Workspace ui = (Workspace)stage.getScene().getRoot();
                assertFalse(ui.scenarioName.getText().isBlank());
                while (!ui.step.isDisabled()) ui.step.fire();
                assertEquals("3080 ms",ui.clock.getText());
                var original = java.util.List.copyOf(ui.timeline.getItems());
                String arrival = original.stream().filter(row -> row.contains("DNS Principal recebeu")).findFirst().orElseThrow();
                ui.timeline.getSelectionModel().select(arrival);
                assertEquals("20 ms",ui.clock.getText());

                // The action opens a modal dialog and enters a nested JavaFX event loop.
                Platform.runLater(() -> {
                    try {
                        DialogPane dialog = Window.getWindows().stream().filter(w -> w != stage && w.isShowing())
                            .map(w -> w.getScene().getRoot()).filter(DialogPane.class::isInstance)
                            .map(DialogPane.class::cast).findFirst().orElseThrow();
                        ((TextField)dialog.lookup(".text-field")).setText("500");
                        dialog.getButtonTypes().stream().filter(type -> type.getText().equals("Criar ramificação"))
                            .map(dialog::lookupButton).map(Button.class::cast).findFirst().orElseThrow().fire();
                    } catch (Throwable failure) {
                        result.completeExceptionally(failure);
                        Window.getWindows().stream().filter(w -> w != stage).toList().forEach(Window::hide);
                    }
                });
                ui.fork.fire();
                assertEquals("Ramificação 1",ui.runs.getValue());
                while (!ui.step.isDisabled()) ui.step.fire();
                assertEquals("580 ms",ui.clock.getText());
                var values = ui.comparison.getChildren().stream().map(Label.class::cast).map(Label::getText).toList();
                assertTrue(values.containsAll(java.util.List.of("3080 ms","580 ms","3040 ms","540 ms")),values.toString());
                Path invalid = Files.writeString(temp.resolve("invalido.json"),"{\"version\":99}");
                assertThrows(ScenarioFormatException.class,() -> app.importScenario(invalid));
                assertEquals("Ramificação 1",ui.runs.getValue());
                assertEquals("580 ms",ui.clock.getText());
                ui.runs.getSelectionModel().select("Original");
                assertEquals(original,ui.timeline.getItems());
                assertEquals(arrival,ui.timeline.getSelectionModel().getSelectedItem());
                ui.timeline.getSelectionModel().selectFirst();
                assertTrue(ui.back.isDisabled());
                result.complete(null);
            } catch (Throwable failure) { result.completeExceptionally(failure); }
            finally { stage.close(); }
        });
        result.get(20,TimeUnit.SECONDS);
    }
}
