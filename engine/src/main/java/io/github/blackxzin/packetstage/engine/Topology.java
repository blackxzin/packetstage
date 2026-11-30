package io.github.blackxzin.packetstage.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Nós e links direcionados. Imutável: os métodos {@code withX}/{@code withoutX} devolvem cópias.
 * O construtor não valida referências; use {@link ScenarioValidator} para isso.
 */
public record Topology(List<Node> nodes, List<Link> links) {

    public Topology {
        nodes = List.copyOf(Objects.requireNonNull(nodes, "nodes"));
        links = List.copyOf(Objects.requireNonNull(links, "links"));
    }

    public static Topology empty() {
        return new Topology(List.of(), List.of());
    }

    public Optional<Node> node(String id) {
        return nodes.stream().filter(n -> n.id().equals(id)).findFirst();
    }

    /** @throws IllegalArgumentException se o nó não existir */
    public Node requireNode(String id) {
        return node(id).orElseThrow(() -> new IllegalArgumentException("Nó inexistente: \"" + id + "\""));
    }

    /** Nome do nó, ou o próprio id se ele não existir. */
    public String nameOf(String id) {
        return node(id).map(Node::name).orElse(id);
    }

    public Optional<Link> link(String fromId, String toId) {
        return links.stream().filter(l -> l.connects(fromId, toId)).findFirst();
    }

    public List<Link> linksFrom(String nodeId) {
        return links.stream().filter(l -> l.fromId().equals(nodeId)).toList();
    }

    /** Adiciona o nó ou substitui o nó com o mesmo id. */
    public Topology withNode(Node node) {
        List<Node> copy = new ArrayList<>(nodes);
        int idx = indexOfNode(node.id());
        if (idx >= 0) {
            copy.set(idx, node);
        } else {
            copy.add(node);
        }
        return new Topology(copy, links);
    }

    /** Remove o nó e todos os links ligados a ele. */
    public Topology withoutNode(String nodeId) {
        return new Topology(
                nodes.stream().filter(n -> !n.id().equals(nodeId)).toList(),
                links.stream().filter(l -> !l.touches(nodeId)).toList());
    }

    /** Adiciona o link ou substitui o link com a mesma origem e destino. */
    public Topology withLink(Link link) {
        List<Link> copy = new ArrayList<>(links);
        int idx = -1;
        for (int i = 0; i < copy.size(); i++) {
            if (copy.get(i).connects(link.fromId(), link.toId())) {
                idx = i;
                break;
            }
        }
        if (idx >= 0) {
            copy.set(idx, link);
        } else {
            copy.add(link);
        }
        return new Topology(nodes, copy);
    }

    public Topology withoutLink(String fromId, String toId) {
        return new Topology(nodes, links.stream().filter(l -> !l.connects(fromId, toId)).toList());
    }

    /** Atalho: cria (ou substitui) os links a→b e b→a com a mesma latência. */
    public Topology withBidirectionalLink(String a, String b, long latencyMs) {
        return withLink(new Link(a, b, latencyMs)).withLink(new Link(b, a, latencyMs));
    }

    private int indexOfNode(String id) {
        for (int i = 0; i < nodes.size(); i++) {
            if (nodes.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }
}
