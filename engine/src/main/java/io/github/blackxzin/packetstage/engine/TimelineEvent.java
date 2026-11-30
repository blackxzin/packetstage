package io.github.blackxzin.packetstage.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Um evento processado.
 *
 * @param index         posição na linha do tempo (0..n-1); distingue eventos no mesmo ms
 * @param originId      nó que originou o evento
 * @param destinationId nó de destino, ou {@code null} quando o evento é local
 * @param description   frase curta em português
 * @param requestId     correlação (todos os eventos da requisição têm o mesmo)
 * @param message       mensagem enviada/recebida/descartada, ou {@code null}
 * @param waitingReason estado da requisição logo após este evento (por que está esperando)
 */
public record TimelineEvent(int index, long timeMs, String originId, String destinationId, EventType type,
                            String description, String requestId, MessageInfo message, String waitingReason) {

    /** Nós a destacar quando o evento é selecionado. */
    public List<String> involvedNodeIds() {
        List<String> ids = new ArrayList<>();
        ids.add(originId);
        if (destinationId != null && !destinationId.equals(originId)) {
            ids.add(destinationId);
        }
        return List.copyOf(ids);
    }

    /** Igualdade ignorando o índice e o motivo de espera; usada para achar o primeiro evento divergente. */
    public boolean sameOccurrenceAs(TimelineEvent other) {
        return other != null
                && timeMs == other.timeMs
                && type == other.type
                && originId.equals(other.originId)
                && java.util.Objects.equals(destinationId, other.destinationId)
                && description.equals(other.description);
    }
}
