package io.github.blackxzin.packetstage.desktop;

import io.github.blackxzin.packetstage.engine.*;
import javafx.scene.control.*;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

final class ScenarioEditor {
    private final Scenario scenario;
    private final Window window;
    private final Consumer<Scenario> apply;
    private final Topology topology;
    private final Node selected;

    ScenarioEditor(Scenario scenario, String selectedId, Window window, Consumer<Scenario> apply) {
        this.scenario = scenario;
        this.window = window;
        this.apply = apply;
        topology = scenario.topology();
        selected = topology.node(selectedId).orElse(topology.nodes().getFirst());
    }

    void add() {
        int n = topology.nodes().size()+1;
        while (topology.node("no-"+n).isPresent()) n++;
        String id = "no-"+n;
        TextField name = new TextField("Dispositivo "+n);
        ComboBox<NodeType> type = choice(List.of(NodeType.values()),NodeType::label,NodeType.CLIENT);
        EditorDialog form = new EditorDialog(window,"Adicionar dispositivo","Adicionar");
        form.field("Nome",name);
        form.field("Tipo",type);
        form.show(() -> {
            if (name.getText().isBlank()) throw new IllegalArgumentException("Informe o nome do dispositivo.");
            double x = selected.x()+90, y = selected.y()+80;
            for (int slot=0; occupied(x,y); slot++) {
                x = 120 + (slot%6)*140;
                y = 100 + (slot/6)*100;
            }
            Node node = Node.of(id,name.getText().strip(),type.getValue(),x,y);
            apply.accept(scenario.withTopology(topology.withNode(node)));
        });
    }

    private boolean occupied(double x,double y) {
        return topology.nodes().stream().anyMatch(node -> Math.hypot(node.x()-x,node.y()-y)<60);
    }

    void connect() {
        ComboBox<Node> from = nodeChoice(selected);
        Node other = topology.nodes().stream().filter(n -> !n.equals(selected)).findFirst().orElse(selected);
        ComboBox<Node> to = nodeChoice(other);
        TextField latency = new TextField();
        Runnable load = () -> latency.setText(topology.link(from.getValue().id(),to.getValue().id())
            .map(link -> Long.toString(link.latencyMs())).orElse("20"));
        from.setOnAction(event -> load.run());
        to.setOnAction(event -> load.run());
        load.run();
        EditorDialog form = new EditorDialog(window,"Conectar / editar link","Salvar link");
        form.field("Origem",from);
        form.field("Destino",to);
        form.field("Latência (ms)",latency);
        form.show(() -> {
            if (from.getValue().equals(to.getValue())) throw new IllegalArgumentException("Escolha dispositivos diferentes.");
            Link link = new Link(from.getValue().id(),to.getValue().id(),EditorDialog.millis(latency,"Latência",0));
            apply.accept(scenario.withTopology(topology.withLink(link)));
        });
    }

    void settings() {
        ComboBox<Node> device = nodeChoice(selected);
        CheckBox available = new CheckBox("Disponível");
        available.setSelected(selected.available());
        device.setOnAction(e -> available.setSelected(device.getValue().available()));
        TextField timeout = new TextField(Long.toString(scenario.request().dnsTimeoutMs()));
        EditorDialog form = new EditorDialog(window,"Configurar cenário","Aplicar");
        form.field("Dispositivo",device);
        form.field("Disponibilidade",available);
        form.field("Timeout DNS (ms)",timeout);
        form.show(() -> {
            Node updated = device.getValue().withAvailable(available.isSelected());
            RequestSpec request = scenario.request().withDnsTimeoutMs(EditorDialog.millis(timeout,"Timeout DNS",1));
            apply.accept(scenario.withTopology(topology.withNode(updated)).withRequest(request));
        });
    }

    private ComboBox<Node> nodeChoice(Node initial) {
        return choice(topology.nodes(),Node::label,initial);
    }
    private static <T> ComboBox<T> choice(Collection<T> values, Function<T,String> label, T selected) {
        ComboBox<T> box = new ComboBox<>();
        box.getItems().setAll(values);
        box.setConverter(new StringConverter<>() {
            @Override public String toString(T value) { return value == null ? "" : label.apply(value); }
            @Override public T fromString(String text) { throw new UnsupportedOperationException(); }
        });
        box.setValue(selected);
        return box;
    }
}
