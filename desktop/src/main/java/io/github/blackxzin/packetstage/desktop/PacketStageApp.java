package io.github.blackxzin.packetstage.desktop;

import io.github.blackxzin.packetstage.engine.*;
import io.github.blackxzin.packetstage.scenario.ScenarioJson;
import io.github.blackxzin.packetstage.scenario.ScenarioFormatException;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class PacketStageApp extends Application implements TopologyView.Actions, Playback.Target {
    private Workspace ui;
    private Stage window;
    private Scenario scenario;
    private final List<RunView> runs = new ArrayList<>();
    private RunView active;
    private Playback playback;
    private String selectedNode;
    private boolean updating, playing;

    public static void main(String[] args) { launch(args); }

    @Override public void start(Stage stage) {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"));
        window = stage;
        ui = new Workspace(this);
        playback = new Playback(this, () -> switch (ui.speed.getSelectionModel().getSelectedIndex()) {
            case 0 -> .5;
            case 2 -> 2;
            case 3 -> 4;
            default -> 1;
        });
        wire();
        Scene scene = new Scene(ui,1130,740);
        scene.getStylesheets().add(getClass().getResource("/workspace.css").toExternalForm());
        stage.setScene(scene);
        stage.setTitle("PacketStage");
        stage.setMinWidth(640);
        stage.setMinHeight(560);
        stage.show();
        try {
            Path path = Path.of("examples","dns-fallback.json");
            Scenario example;
            if (Files.isRegularFile(path)) example = ScenarioJson.read(path);
            else try (InputStream input = getClass().getResourceAsStream("/dns-fallback.json")) {
                if (input == null) throw new IllegalStateException("Exemplo dns-fallback.json ausente.");
                example = ScenarioJson.read(input);
            }
            install(example);
        } catch (Exception e) { error("Falha ao carregar exemplo",e); }
        controls();
    }

    private void wire() {
        ui.open.setOnAction(e -> files(true));
        ui.save.setOnAction(e -> files(false));
        ui.settings.setOnAction(e -> editor().settings());
        ui.add.setOnAction(e -> editor().add());
        ui.connect.setOnAction(e -> editor().connect());
        ui.play.setOnAction(e -> {
            if (!hasNext()) seek(-1);
            playback.play();
        });
        ui.pause.setOnAction(e -> playback.pause());
        ui.step.setOnAction(e -> { playback.reset(); if (hasNext()) advance(); });
        ui.back.setOnAction(e -> seek(Math.max(-1,active.index-1)));
        ui.fork.setOnAction(e -> branch());
        ui.runs.getSelectionModel().selectedIndexProperty().addListener((o,old,idx) -> {
            if (!updating && idx.intValue() >= 0) showRun(runs.get(idx.intValue()));
        });
        ui.timeline.getSelectionModel().selectedIndexProperty().addListener((o,old,idx) -> {
            if (!updating && idx.intValue() >= 0) seek(idx.intValue()-1);
        });
    }

    private ScenarioEditor editor() {
        playback.pause();
        return new ScenarioEditor(scenario,selectedNode,window,this::install);
    }

    private void files(boolean importing) {
        playback.pause();
        FileChooser chooser = new FileChooser();
        chooser.setTitle(importing ? "Importar cenário" : "Exportar cenário");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Cenários JSON","*.json"));
        if (!importing) chooser.setInitialFileName("cenario.json");
        File file = importing ? chooser.showOpenDialog(window) : chooser.showSaveDialog(window);
        if (file == null) return;
        try {
            if (importing) importScenario(file.toPath());
            else ScenarioJson.write(scenario,file.toPath());
            ui.status.setText((importing ? "Cenário importado" : "Cenário exportado")+" · "+file.getName());
        } catch (Exception e) { error(importing ? "Falha na importação" : "Falha na exportação",e); }
    }

    void importScenario(Path path) throws ScenarioFormatException {
        install(ScenarioJson.read(path));
    }

    private void install(Scenario candidate) {
        RunView original = new RunView(Run.original(candidate), -1);
        playback.reset();
        scenario = candidate;
        runs.clear();
        runs.add(original);
        selectedNode = candidate.request().clientId();
        updating = true;
        ui.runs.getItems().setAll("Original");
        ui.runs.getSelectionModel().select(0);
        updating = false;
        ui.scenarioName.setText(candidate.name());
        ui.status.setText("Tempo virtual em milissegundos");
        topology(true);
        showRun(original);
    }

    private void topology(boolean refit) {
        ui.graph.topology(scenario.topology().nodes().stream().map(n -> new TopologyView.Device(
            n.id(),n.name(),n.type().label(),n.x(),n.y(),n.available())).toList(),
            scenario.topology().links().stream().map(l -> new TopologyView.Edge(l.fromId(),l.toId(),l.latencyMs())).toList(), refit);
    }

    @Override public void select(String id) {
        selectedNode = id;
        render();
    }
    @Override public void move(String id,double x,double y) {
        Node moved = scenario.topology().requireNode(id).withPosition(x,y);
        Scenario updated = scenario.withTopology(scenario.topology().withNode(moved));
        if (!updated.validate().isEmpty()) { ui.status.setText("Posição inválida para o dispositivo."); return; }
        scenario = updated;
        selectedNode = id;
        topology(false);
        render();
    }

    private void branch() {
        playback.pause();
        TextField timeout = new TextField("500");
        EditorDialog form = new EditorDialog(window,"Criar ramificação","Criar ramificação");
        form.field("Novo timeout DNS (ms)",timeout);
        form.show(() -> {
            long value = EditorDialog.millis(timeout,"Timeout DNS",1);
            String name = "Ramificação "+runs.size();
            Run branched = new BranchService().branchWithDnsTimeout(active.run,active.index,value,name);
            RunView run = new RunView(branched,active.index);
            runs.add(run);
            updating = true;
            ui.runs.getItems().add(name);
            ui.runs.getSelectionModel().selectLast();
            updating = false;
            showRun(run);
            ui.status.setText(name+" · timeout DNS de "+value+" ms");
        });
    }

    private void showRun(RunView run) {
        playback.reset();
        active = run;
        List<String> rows = new ArrayList<>();
        rows.add("0 ms   ·   Estado inicial");
        for (TimelineEvent e : run.run.timeline().events()) rows.add(e.timeMs()+" ms   ·   "+e.description());
        updating = true;
        ui.timeline.getItems().setAll(rows);
        updating = false;
        seek(run.index);
        compare();
    }

    private void seek(int index) {
        playback.reset();
        active.seek(index);
        render();
    }
    @Override public void advance() {
        active.seek(active.index+1);
        render();
    }
    @Override public long currentTime() { return active.state.timeMs(); }
    @Override public long nextTime() { return active.run.timeline().get(active.index+1).timeMs(); }
    @Override public boolean hasNext() { return active != null && active.index+1 < active.run.timeline().size(); }
    @Override public void playing(boolean value) { playing=value; controls(); }

    private void controls() {
        boolean empty = active == null;
        ui.play.setDisable(empty || playing);
        ui.pause.setDisable(!playing);
        ui.step.setDisable(!hasNext());
        ui.back.setDisable(empty || active.index<0);
        ui.fork.setDisable(empty);
        for (Button button : List.of(ui.save,ui.add,ui.settings,ui.connect)) button.setDisable(empty);
    }

    private void render() {
        TimelineEvent e = active.index < 0 ? null : active.run.timeline().get(active.index);
        updating = true;
        ui.timeline.getSelectionModel().select(active.index+1);
        ui.timeline.scrollTo(Math.max(0,active.index-1));
        updating = false;
        ui.detail.setText(e == null ? "Estado inicial" : e.type().label()+" · "+e.timeMs()+" ms\n"+e.description());
        if (e != null) {
            String route = scenario.topology().nameOf(e.originId());
            if (e.destinationId() != null) route += " → "+scenario.topology().nameOf(e.destinationId());
            ui.detail.setText(ui.detail.getText()+"\n"+route);
        }
        ui.reason.setText(active.state.waitingReason());
        Node node = scenario.topology().requireNode(selectedNode);
        ui.selection.setText(node.label()+" · "+(node.available() ? "disponível" : "indisponível"));
        draw(currentTime());
        controls();
    }
    @Override public void draw(double time) {
        TimelineEvent e = active.index < 0 ? null : active.run.timeline().get(active.index);
        ui.graph.mark(selectedNode,e==null ? null : e.originId(),e==null ? null : e.destinationId(),
            active.state.inTransit().stream().map(m -> new TopologyView.Packet(
                m.fromId(),m.toId(),m.progressAt(time))).toList());
        ui.clock.setText(Math.round(time)+" ms");
    }

    private void compare() {
        boolean visible = runs.size()>1;
        ui.compareBox.setVisible(visible);
        ui.compareBox.setManaged(visible);
        if (!visible) return;
        RunView original = runs.getFirst();
        RunView branch = active==original ? runs.getLast() : active;
        RunComparison comparison = RunComparison.compare(original.run,branch.run);
        var left = comparison.left();
        var right = comparison.right();
        var difference = comparison.firstDivergence();
        ui.comparison(new String[][]{
            {"",left.label(),right.label()},
            {"Tempo total",ms(left.totalTimeMs()),ms(right.totalTimeMs())},
            {"Espera DNS",ms(left.dnsWaitMs()),ms(right.dnsWaitMs())},
            {"1º evento divergente",difference == null ? "Nenhum" : occurrence(difference.left()),
                difference == null ? "Nenhum" : occurrence(difference.right())},
            {"Resultado",left.resultDescription(),right.resultDescription()}
        });
    }
    private static String occurrence(TimelineEvent e) {
        if (e == null) return "Fim da execução";
        return "#"+e.index()+" · "+ms(e.timeMs())+"\n"+e.type().label();
    }
    private static String ms(Long value) { return value==null ? "—" : value+" ms"; }
    private void error(String title,Exception e) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(window);
        alert.setTitle(title);
        alert.setHeaderText(title);
        String detail = e instanceof ScenarioFormatException ? e.getMessage()
            : "Não foi possível concluir a operação. Verifique o arquivo e tente novamente.";
        TextArea message = new TextArea(detail);
        message.setEditable(false);
        message.setWrapText(true);
        message.setPrefRowCount(5);
        alert.getDialogPane().setContent(message);
        alert.showAndWait();
    }
    private static final class RunView {
        final Run run;
        int index;
        SimulationState state;

        RunView(Run run, int index) {
            this.run = run;
            seek(index);
        }
        void seek(int index) {
            state = run.stateAt(index);
            this.index = index;
        }
    }
    @Override public void stop() { playback.stop(); }
}
