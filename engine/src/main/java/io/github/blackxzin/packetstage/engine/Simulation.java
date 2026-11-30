package io.github.blackxzin.packetstage.engine;

import io.github.blackxzin.packetstage.engine.EventQueue.Action;
import io.github.blackxzin.packetstage.engine.EventQueue.Deliver;
import io.github.blackxzin.packetstage.engine.EventQueue.Fail;
import io.github.blackxzin.packetstage.engine.EventQueue.Marker;
import io.github.blackxzin.packetstage.engine.EventQueue.Scheduled;
import io.github.blackxzin.packetstage.engine.EventQueue.Send;
import io.github.blackxzin.packetstage.engine.EventQueue.StartRequest;
import io.github.blackxzin.packetstage.engine.EventQueue.StartSecondary;
import io.github.blackxzin.packetstage.engine.EventQueue.Timeout;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Simulação de eventos discretos com relógio virtual. Cada {@link #step()} processa exatamente um
 * evento da fila e acrescenta exatamente um {@link TimelineEvent}. Não usa relógio real nem threads.
 * Objeto mutável e não thread-safe; para replay e ramificação use {@link Run} e {@link BranchService}.
 */
public final class Simulation {

    /** Proteção contra cenários patológicos. */
    public static final int MAX_EVENTS = 100_000;
    public static final String REQUEST_ID = "req-1";

    private final Scenario scenario;
    private final Topology topology;
    private final RequestSpec request;
    private final EventQueue queue = new EventQueue();
    private final List<TimelineEvent> events = new ArrayList<>();
    private final Map<Long, MessageInfo> inTransit = new LinkedHashMap<>();

    private long now;
    private long nextMessageId = 1;
    private long nextQueryId = 1;
    private long nextTimeoutToken = 1;
    private long dnsTimeoutMs;

    private boolean started;
    private QueryState activeQuery;
    private boolean secondaryUsed;
    private Long dnsQueryStartedAt;
    private Long dnsResolvedAt;
    private String resolvedBy;
    private boolean httpRequestSent;
    private Long httpRequestSentAt;
    private Long httpResponseAt;
    private Integer httpStatus;
    private Long failedAt;
    private String failureReason;
    private RequestOutcome outcome = RequestOutcome.NOT_STARTED;

    private record QueryState(long queryId, String resolverId, long sentAt, long expiresAt, long token,
                              boolean secondary) {
    }

    /** @throws InvalidScenarioException se o cenário for inválido */
    public Simulation(Scenario scenario) {
        ScenarioValidator.requireValid(scenario);
        this.scenario = scenario;
        this.topology = scenario.topology();
        this.request = scenario.request();
        this.dnsTimeoutMs = request.dnsTimeoutMs();
        queue.schedule(0, new StartRequest());
    }

    public Scenario scenario() {
        return scenario;
    }

    /** Relógio virtual: instante do último evento processado (0 antes do primeiro). */
    public long currentTimeMs() {
        return now;
    }

    /** Índice do último evento processado; -1 no estado inicial. */
    public int lastEventIndex() {
        return events.size() - 1;
    }

    public boolean isFinished() {
        return queue.isEmpty();
    }

    public Timeline timeline() {
        return new Timeline(events);
    }

    /** Processa o próximo evento. Vazio se a simulação terminou. */
    public Optional<TimelineEvent> step() {
        Scheduled next = queue.poll();
        if (next == null) {
            return Optional.empty();
        }
        if (events.size() >= MAX_EVENTS) {
            throw new IllegalStateException("Limite de " + MAX_EVENTS + " eventos atingido.");
        }
        now = next.timeMs();
        return Optional.of(handle(next.action()));
    }

    /** Roda até a fila esvaziar. */
    public Timeline runToEnd() {
        while (step().isPresent()) {
            // continua
        }
        return timeline();
    }

    /** Processa eventos até que o evento {@code eventIndex} tenha sido registrado (-1 = não processa nada). */
    public Timeline runUntil(int eventIndex) {
        while (events.size() <= eventIndex && step().isPresent()) {
            // continua
        }
        return timeline();
    }

    /** Processa todos os eventos com instante {@code <= timeMs}. */
    public Timeline runUntilTime(long timeMs) {
        while (!queue.isEmpty() && peekTime() <= timeMs) {
            step();
        }
        return timeline();
    }

    public SimulationState state() {
        PendingDnsQuery pending = activeQuery == null ? null
                : new PendingDnsQuery(activeQuery.queryId(), activeQuery.resolverId(), activeQuery.sentAt(),
                activeQuery.expiresAt(), activeQuery.secondary());
        return new SimulationState(now, lastEventIndex(), isFinished(), List.copyOf(inTransit.values()), pending,
                dnsTimeoutMs, waitingReason(), result());
    }

    public RunResult result() {
        RequestOutcome current = outcome;
        if (current == RequestOutcome.IN_PROGRESS && isFinished()) {
            current = dnsResolvedAt == null ? RequestOutcome.DNS_FAILED : RequestOutcome.NO_RESPONSE;
        }
        long total;
        if (httpResponseAt != null) {
            total = httpResponseAt;
        } else if (failedAt != null) {
            total = failedAt;
        } else {
            total = now;
        }
        return new RunResult(current, httpStatus, dnsQueryStartedAt, dnsResolvedAt, resolvedBy, httpResponseAt,
                total, summary(current, total));
    }

    /**
     * Ramificação: muda o prazo DNS a partir do instante atual.
     * Se houver consulta pendente, só o prazo dela muda: novo vencimento = {@code envio + novoPrazo}; se já
     * passou, a expiração fica no instante atual. O timeout anterior é removido da fila (invalidado).
     * As consultas seguintes (ex.: ao secundário) continuam com o prazo do cenário.
     * Sem consulta pendente (antes do primeiro envio), o novo prazo vale para todas as próximas consultas.
     *
     * @throws IllegalArgumentException se o prazo for inválido
     * @throws IllegalStateException    se a resolução DNS já terminou
     */
    public BranchChange changeDnsTimeout(long newTimeoutMs) {
        if (newTimeoutMs <= 0 || newTimeoutMs > ScenarioValidator.MAX_TIME_MS) {
            throw new IllegalArgumentException("Prazo de DNS inválido: " + newTimeoutMs
                    + ". Use um número inteiro de milissegundos entre 1 e " + ScenarioValidator.MAX_TIME_MS + ".");
        }
        if (dnsResolvedAt != null || outcome == RequestOutcome.DNS_FAILED || outcome == RequestOutcome.SUCCESS) {
            throw new IllegalStateException("Não há consulta DNS pendente neste ponto: a resolução DNS já terminou"
                    + " (evento #" + lastEventIndex() + ", " + now + " ms). Escolha um evento anterior.");
        }
        if (activeQuery == null) {
            dnsTimeoutMs = newTimeoutMs;
            return new BranchChange(lastEventIndex(), now, newTimeoutMs, null,
                    "Prazo de DNS alterado para " + newTimeoutMs + " ms; vale para as próximas consultas.");
        }
        QueryState q = activeQuery;
        queue.removeIf(s -> s.action() instanceof Timeout t && t.queryId() == q.queryId());
        long deadline = q.sentAt() + newTimeoutMs;
        long fireAt = Math.max(deadline, now);
        long token = nextTimeoutToken++;
        activeQuery = new QueryState(q.queryId(), q.resolverId(), q.sentAt(), fireAt, token, q.secondary());
        queue.schedule(fireAt, new Timeout(q.queryId(), token));
        String when = deadline < now
                ? "o novo vencimento (" + deadline + " ms) já passou, então a expiração fica no instante da ramificação ("
                + now + " ms)"
                : "novo vencimento em " + fireAt + " ms (envio em " + q.sentAt() + " ms + " + newTimeoutMs + " ms)";
        return new BranchChange(lastEventIndex(), now, newTimeoutMs, fireAt,
                "Prazo da consulta a " + topology.nameOf(q.resolverId()) + " alterado de "
                        + (q.expiresAt() - q.sentAt()) + " ms para " + newTimeoutMs + " ms: " + when
                        + ". O timeout anterior foi invalidado; as próximas consultas mantêm "
                        + dnsTimeoutMs + " ms.");
    }

    // ---------------------------------------------------------------- handlers

    private long peekTime() {
        return queue.peek().timeMs();
    }

    private TimelineEvent handle(Action action) {
        return switch (action) {
            case StartRequest ignored -> onStart();
            case Send s -> onSend(s);
            case Deliver d -> onDeliver(d);
            case Timeout t -> onTimeout(t);
            case StartSecondary ignored -> onStartSecondary();
            case Fail f -> onFail(f);
            case Marker m -> record(request.clientId(), null, EventType.REQUEST_STARTED, m.label(), null);
        };
    }

    private TimelineEvent onStart() {
        started = true;
        outcome = RequestOutcome.IN_PROGRESS;
        queue.schedule(now, new Send(MessageKind.DNS_QUERY, request.clientId(), request.primaryResolverId(),
                nextQueryId++));
        return record(request.clientId(), null, EventType.REQUEST_STARTED,
                name(request.clientId()) + " inicia GET http://" + request.hostname()
                        + "/ e precisa resolver o nome via DNS.", null);
    }

    private TimelineEvent onSend(Send s) {
        boolean isQuery = s.kind() == MessageKind.DNS_QUERY;
        if (isQuery) {
            startQuery(s);
        }
        if (s.kind() == MessageKind.HTTP_REQUEST) {
            httpRequestSent = true;
            httpRequestSentAt = now;
        }
        Optional<Link> link = topology.link(s.fromId(), s.toId());
        if (link.isEmpty()) {
            return record(s.fromId(), s.toId(), EventType.MESSAGE_DROPPED, s.kind().label() + " de "
                    + name(s.fromId()) + " para " + name(s.toId()) + " descartada: não existe link nesse sentido.", null);
        }
        long arrives = now + link.get().latencyMs();
        MessageInfo msg = new MessageInfo(nextMessageId++, s.kind(), s.fromId(), s.toId(), now, arrives,
                REQUEST_ID, summaryOf(s.kind()));
        inTransit.put(msg.id(), msg);
        queue.schedule(arrives, new Deliver(msg, s.queryId()));
        return record(s.fromId(), s.toId(), EventType.MESSAGE_SENT, name(s.fromId()) + " envia "
                + msg.summary() + " para " + name(s.toId()) + "; chegada prevista em " + arrives + " ms.", msg);
    }

    private void startQuery(Send s) {
        if (dnsQueryStartedAt == null) {
            dnsQueryStartedAt = now;
        }
        long token = nextTimeoutToken++;
        long expires = now + dnsTimeoutMs;
        activeQuery = new QueryState(s.queryId(), s.toId(), now, expires, token,
                s.toId().equals(request.secondaryResolverId()));
        queue.schedule(expires, new Timeout(s.queryId(), token));
    }

    private TimelineEvent onDeliver(Deliver d) {
        MessageInfo m = d.message();
        inTransit.remove(m.id());
        return switch (m.kind()) {
            case DNS_QUERY -> onQueryArrived(d);
            case DNS_RESPONSE -> onDnsResponseArrived(d);
            case HTTP_REQUEST -> onHttpRequestArrived(m);
            case HTTP_RESPONSE -> onHttpResponseArrived(m);
        };
    }

    private TimelineEvent onQueryArrived(Deliver d) {
        MessageInfo m = d.message();
        Node resolver = topology.requireNode(m.toId());
        if (!resolver.available()) {
            return record(m.fromId(), m.toId(), EventType.MESSAGE_ARRIVED, resolver.name()
                    + " recebeu a consulta DNS, mas está indisponível e não vai responder.", m);
        }
        queue.schedule(now + resolver.responseDelayMs(),
                new Send(MessageKind.DNS_RESPONSE, resolver.id(), m.fromId(), d.queryId()));
        return record(m.fromId(), m.toId(), EventType.MESSAGE_ARRIVED, resolver.name()
                + " recebeu a consulta DNS e responde em " + resolver.responseDelayMs() + " ms.", m);
    }

    private TimelineEvent onDnsResponseArrived(Deliver d) {
        MessageInfo m = d.message();
        boolean matches = activeQuery != null && activeQuery.queryId() == d.queryId();
        if (dnsResolvedAt != null || !matches) {
            String why = dnsResolvedAt != null
                    ? "a resolução já foi aceita em " + dnsResolvedAt + " ms"
                    : "a consulta a " + name(m.fromId()) + " já expirou";
            return record(m.fromId(), m.toId(), EventType.LATE_RESPONSE_IGNORED, "Resposta DNS tardia de "
                    + name(m.fromId()) + " ignorada: " + why + ". Nenhuma nova requisição HTTP.", m);
        }
        dnsResolvedAt = now;
        resolvedBy = m.fromId();
        activeQuery = null;
        queue.removeIf(s -> s.action() instanceof Timeout);
        queue.schedule(now, new Send(MessageKind.HTTP_REQUEST, request.clientId(), request.serverId(), 0));
        return record(m.fromId(), m.toId(), EventType.DNS_RESPONSE, name(m.toId()) + " aceitou a resposta DNS de "
                + name(m.fromId()) + ": " + request.hostname() + " → " + name(request.serverId())
                + " (espera DNS: " + (now - dnsQueryStartedAt) + " ms).", m);
    }

    private TimelineEvent onHttpRequestArrived(MessageInfo m) {
        Node server = topology.requireNode(m.toId());
        if (!server.available()) {
            return record(m.fromId(), m.toId(), EventType.MESSAGE_ARRIVED, server.name()
                    + " recebeu a requisição HTTP, mas está indisponível e não vai responder.", m);
        }
        queue.schedule(now + server.responseDelayMs(),
                new Send(MessageKind.HTTP_RESPONSE, server.id(), m.fromId(), 0));
        return record(m.fromId(), m.toId(), EventType.MESSAGE_ARRIVED, server.name()
                + " recebeu GET / e responde HTTP 200 em " + server.responseDelayMs() + " ms.", m);
    }

    private TimelineEvent onHttpResponseArrived(MessageInfo m) {
        if (outcome != RequestOutcome.IN_PROGRESS) {
            return record(m.fromId(), m.toId(), EventType.LATE_RESPONSE_IGNORED, "Resposta HTTP de "
                    + name(m.fromId()) + " ignorada: a requisição já terminou.", m);
        }
        outcome = RequestOutcome.SUCCESS;
        httpStatus = 200;
        httpResponseAt = now;
        return record(m.fromId(), m.toId(), EventType.HTTP_RESPONSE, name(m.toId()) + " recebeu HTTP 200 de "
                + name(m.fromId()) + " em " + now + " ms. Requisição concluída.", m);
    }

    private TimelineEvent onTimeout(Timeout t) {
        QueryState q = activeQuery;
        if (q == null || q.queryId() != t.queryId() || q.token() != t.token() || dnsResolvedAt != null) {
            return record(request.clientId(), null, EventType.TIMEOUT_IGNORED,
                    "Timeout antigo da consulta #" + t.queryId() + " ignorado: a consulta já foi resolvida ou substituída.",
                    null);
        }
        activeQuery = null;
        String resolverName = name(q.resolverId());
        long waited = q.expiresAt() - q.sentAt();
        boolean canFallback = !q.secondary() && request.secondaryResolverId() != null && !secondaryUsed;
        if (canFallback) {
            queue.schedule(now, new StartSecondary());
            return record(request.clientId(), q.resolverId(), EventType.TIMEOUT_EXPIRED, "Prazo da consulta a "
                    + resolverName + " expirou sem resposta (" + waited + " ms após o envio); o cliente vai consultar "
                    + name(request.secondaryResolverId()) + ".", null);
        }
        queue.schedule(now, new Fail("nenhum resolvedor respondeu dentro do prazo"));
        return record(request.clientId(), q.resolverId(), EventType.TIMEOUT_EXPIRED, "Prazo da consulta a "
                + resolverName + " expirou sem resposta (" + waited + " ms após o envio) e não há outro resolvedor.",
                null);
    }

    private TimelineEvent onStartSecondary() {
        secondaryUsed = true;
        String secondary = request.secondaryResolverId();
        queue.schedule(now, new Send(MessageKind.DNS_QUERY, request.clientId(), secondary, nextQueryId++));
        return record(request.clientId(), secondary, EventType.SECONDARY_QUERY_STARTED,
                name(request.clientId()) + " inicia a consulta ao resolvedor secundário " + name(secondary) + ".",
                null);
    }

    private TimelineEvent onFail(Fail f) {
        outcome = RequestOutcome.DNS_FAILED;
        failedAt = now;
        failureReason = f.reason();
        queue.removeIf(s -> s.action() instanceof Timeout);
        return record(request.clientId(), null, EventType.REQUEST_FAILED, "Requisição falhou em " + now
                + " ms: " + f.reason() + ".", null);
    }

    // ---------------------------------------------------------------- utilidades

    private TimelineEvent record(String origin, String destination, EventType type, String description,
                                 MessageInfo message) {
        TimelineEvent e = new TimelineEvent(events.size(), now, origin, destination, type, description, REQUEST_ID,
                message, null);
        events.add(e);
        // o motivo de espera reflete o estado depois do evento; calculado após registrar
        TimelineEvent withReason = new TimelineEvent(e.index(), e.timeMs(), origin, destination, type, description,
                REQUEST_ID, message, waitingReason());
        events.set(e.index(), withReason);
        return withReason;
    }

    private String waitingReason() {
        if (!started) {
            return "Requisição ainda não iniciada.";
        }
        switch (outcome) {
            case SUCCESS:
                return "Nada pendente: requisição concluída com HTTP 200 em " + httpResponseAt + " ms.";
            case DNS_FAILED:
                return "Nada pendente: requisição falhou em " + failedAt + " ms (" + failureReason + ").";
            default:
                break;
        }
        if (dnsResolvedAt != null) {
            if (!httpRequestSent) {
                return "DNS resolvido; o cliente vai enviar a requisição HTTP para " + name(request.serverId()) + ".";
            }
            if (isFinished()) {
                return "Simulação terminou sem resposta HTTP de " + name(request.serverId()) + ".";
            }
            return "Aguardando resposta HTTP de " + name(request.serverId()) + " (requisição enviada em "
                    + httpRequestSentAt + " ms).";
        }
        if (activeQuery != null) {
            Node resolver = topology.requireNode(activeQuery.resolverId());
            String base = "Aguardando resposta DNS de " + resolver.name() + ": consulta enviada em "
                    + activeQuery.sentAt() + " ms, timeout em " + activeQuery.expiresAt() + " ms.";
            if (!resolver.available()) {
                base += " " + resolver.name() + " está indisponível, então o cliente só sai dessa espera quando o"
                        + " prazo vencer.";
            }
            return base;
        }
        return secondaryUsed
                ? "O cliente vai consultar " + name(request.secondaryResolverId()) + "."
                : "O cliente vai enviar a consulta DNS para " + name(request.primaryResolverId()) + ".";
    }

    private String summary(RequestOutcome o, long total) {
        return switch (o) {
            case NOT_STARTED -> "Requisição não iniciada.";
            case IN_PROGRESS -> "Requisição em andamento (" + now + " ms).";
            case SUCCESS -> "HTTP 200 em " + total + " ms; DNS resolvido por " + name(resolvedBy) + " em "
                    + dnsResolvedAt + " ms.";
            case DNS_FAILED -> "Falha em " + total + " ms: DNS não resolveu.";
            case NO_RESPONSE -> "Sem resposta HTTP; simulação terminou em " + total + " ms.";
        };
    }

    private String summaryOf(MessageKind kind) {
        return switch (kind) {
            case DNS_QUERY -> "consulta DNS (" + request.hostname() + ")";
            case DNS_RESPONSE -> "resposta DNS (" + request.hostname() + " → " + name(request.serverId()) + ")";
            case HTTP_REQUEST -> "requisição HTTP GET /";
            case HTTP_RESPONSE -> "resposta HTTP 200";
        };
    }

    private String name(String id) {
        return topology.nameOf(id);
    }
}
