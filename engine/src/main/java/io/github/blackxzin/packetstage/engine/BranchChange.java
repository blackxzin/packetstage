package io.github.blackxzin.packetstage.engine;

/**
 * Alteração aplicada ao criar uma ramificação.
 *
 * @param afterEventIndex evento após o qual a mudança foi aplicada (-1 = estado inicial)
 * @param atTimeMs        instante da ramificação (relógio virtual)
 * @param newDnsTimeoutMs novo prazo das consultas DNS
 * @param newExpiryMs     novo vencimento da consulta pendente, ou {@code null} se não havia consulta pendente
 * @param description     frase em português
 */
public record BranchChange(int afterEventIndex, long atTimeMs, long newDnsTimeoutMs, Long newExpiryMs,
                           String description) {
}
