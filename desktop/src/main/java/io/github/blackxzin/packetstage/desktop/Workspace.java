package io.github.blackxzin.packetstage.desktop;

import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

final class Workspace extends BorderPane {
    final Button open = button("Importar JSON"), save = button("Exportar JSON");
    final Button add = button("Adicionar dispositivo"), connect = button("Conectar / editar link");
    final Button settings = button("Configurar"), play = button("Iniciar"), pause = button("Pausar");
    final Button step = button("Avançar evento"), back = button("Anterior");
    final Button fork = button("Criar ramificação");
    final ComboBox<String> runs = new ComboBox<>(), speed = new ComboBox<>();
    final ListView<String> timeline = new ListView<>();
    final Label clock = new Label("0 ms"), detail = wrap(""), reason = wrap("");
    final Label selection = wrap("Selecione um dispositivo na topologia.");
    final Label scenarioName = new Label(), status = new Label();
    final GridPane comparison = new GridPane();
    final VBox compareBox;
    final TopologyView graph;

    Workspace(TopologyView.Actions actions) {
        graph = new TopologyView(actions);
        Label title = new Label("PacketStage");
        title.getStyleClass().add("brand");
        HBox headerTitle = row(title, new Separator(Orientation.VERTICAL), scenarioName, spacer());
        FlowPane headerActions = new FlowPane(6,6,open,save);
        headerActions.setPadding(new Insets(0,12,8,12));
        VBox header = new VBox(headerTitle, headerActions);
        header.getStyleClass().add("header");
        setTop(header);

        HBox topologyTitle = row(heading("Topologia"), spacer());
        FlowPane topologyControls = new FlowPane(6,6,add,connect,settings);
        topologyControls.setPadding(new Insets(0,12,8,12));
        VBox network = new VBox(topologyTitle, topologyControls, graph);
        VBox.setVgrow(graph,Priority.ALWAYS);

        Label timelineTitle = heading("Linha do tempo");
        clock.getStyleClass().add("clock");
        HBox transport = row(timelineTitle, spacer(), clock);
        speed.getItems().setAll("0,5×","1×","2×","4×");
        speed.setValue("1×");
        speed.setAccessibleText("Velocidade da animação");
        FlowPane playback = new FlowPane(6,6,play,pause,back,step,speed);
        VBox trace = new VBox(transport,playback,timeline);
        playback.setPadding(new Insets(0,12,8,12));
        VBox.setVgrow(timeline,Priority.ALWAYS);
        timeline.setCellFactory(list -> new TimelineCell());
        SplitPane left = new SplitPane(network,trace);
        left.setOrientation(Orientation.VERTICAL);
        left.setDividerPositions(.59);
        left.setMinWidth(280);

        runs.setAccessibleText("Execução selecionada");
        runs.setMaxWidth(Double.MAX_VALUE);
        Tooltip runsTip = new Tooltip();
        runsTip.textProperty().bind(runs.valueProperty().asString());
        runs.setTooltip(runsTip);
        fork.setMaxWidth(Double.MAX_VALUE);
        fork.getStyleClass().add("accent");
        comparison.setHgap(8);
        comparison.setVgap(8);
        for (int width : new int[]{30,35,35}) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(width);
            comparison.getColumnConstraints().add(column);
        }
        compareBox = new VBox(12,heading("Comparação"),comparison);
        VBox inspector = new VBox(12,heading("Execução"),runs,fork,new Separator(),
            heading("Evento selecionado"), detail,subheading("Estado da requisição"),reason,
            new Separator(),heading("Dispositivo"),selection,new Separator(),compareBox);
        inspector.setPadding(new Insets(16));
        ScrollPane scroll = new ScrollPane(inspector);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMinWidth(200);
        scroll.setPrefWidth(240);
        scroll.setMaxWidth(280);
        SplitPane body = new SplitPane(left,scroll);
        SplitPane.setResizableWithParent(scroll, Boolean.FALSE);
        body.setDividerPositions(.68);
        setCenter(body);
        status.setPadding(new Insets(6,14,6,14));
        setBottom(status);
        play.getStyleClass().add("accent");
    }

    void comparison(String[][] rows) {
        comparison.getChildren().clear();
        for (int r=0;r<rows.length;r++) for (int c=0;c<3;c++) {
            Label cell = wrap(rows[r][c]);
            if (r==0) cell.getStyleClass().add("metric-head");
            comparison.add(cell,c,r);
        }
    }

    private static final class TimelineCell extends ListCell<String> {
        private final Label text = wrap("");
        private final Tooltip tip = new Tooltip();

        TimelineCell() {
            text.prefWidthProperty().bind(widthProperty().subtract(24));
            setGraphic(text);
            setTooltip(tip);
        }

        @Override
        protected void updateItem(String item, boolean empty) {
            super.updateItem(item, empty);
            text.setText(empty || item == null ? "" : item);
            tip.setText(item == null ? "" : item);
        }
    }

    private static Label heading(String text) {
        Label label = new Label(text);
        label.setMinWidth(Region.USE_PREF_SIZE);
        label.getStyleClass().add("heading");
        return label;
    }
    private static Label subheading(String text) {
        Label label = wrap(text);
        label.getStyleClass().add("metric-head");
        return label;
    }
    private static Label wrap(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setMinWidth(0);
        return label;
    }
    private static Button button(String text) {
        Button button = new Button(text);
        button.setMinWidth(Region.USE_PREF_SIZE);
        button.setTooltip(new Tooltip(text));
        return button;
    }
    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r,Priority.ALWAYS);
        return r;
    }
    private static HBox row(Node... nodes) {
        HBox box = new HBox(8,nodes);
        box.setPadding(new Insets(10,12,10,12));
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }
}
