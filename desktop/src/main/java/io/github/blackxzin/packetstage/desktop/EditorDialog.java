package io.github.blackxzin.packetstage.desktop;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;

final class EditorDialog {
    interface Save { void apply() throws Exception; }
    private final Dialog<Void> dialog = new Dialog<>();
    private final GridPane fields = new GridPane();
    private final Label error = new Label();
    private final ButtonType apply;
    private int row;

    EditorDialog(Window owner, String title, String action) {
        dialog.initOwner(owner);
        dialog.setTitle(title);
        dialog.setHeaderText(title);
        fields.setHgap(14);
        fields.setVgap(10);
        fields.setPadding(new Insets(8));
        dialog.getDialogPane().setContent(fields);
        apply = new ButtonType(action,ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(
            new ButtonType("Cancelar",ButtonBar.ButtonData.CANCEL_CLOSE), apply);
    }
    void field(String name, Node node) {
        Label label = new Label(name);
        label.setLabelFor(node);
        fields.addRow(row++,label,node);
    }
    void show(Save save) {
        error.setWrapText(true);
        error.setMaxWidth(350);
        error.setStyle("-fx-text-fill: #a43725;");
        fields.add(error,0,row,2,1);
        dialog.getDialogPane().lookupButton(apply).addEventFilter(ActionEvent.ACTION,event -> {
            try { save.apply(); }
            catch (Exception exception) {
                event.consume();
                error.setText(exception.getMessage());
            }
        });
        dialog.showAndWait();
    }
    static long millis(TextField field, String name, long min) {
        try {
            long value = Long.parseLong(field.getText().trim());
            if (value >= min) return value;
        } catch (NumberFormatException ignored) { }
        throw new IllegalArgumentException(name + " deve ser um inteiro de pelo menos " + min + " ms.");
    }
}
