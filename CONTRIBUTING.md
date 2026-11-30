# Contribuindo com o PacketStage

## Ambiente

1. Instale o JDK 21.
2. `./gradlew build` — precisa passar antes de abrir um PR.
3. `./gradlew :desktop:run` para testar a interface.

## Regras de código

- `engine` é Java puro: não adicione JavaFX nem Jackson nele.
- Objetos de modelo imutáveis; alterações retornam cópias.
- Toda mudança no motor vem com teste JUnit 5. Nada de `Thread.sleep` em testes: use o relógio virtual.
- Commits no formato `tipo: descrição` (`feat`, `fix`, `docs`, `test`, `refactor`, `chore`).

## Contribuindo com um cenário JSON

1. Copie `examples/dns-fallback.json` para `examples/<seu-cenario>.json`.
2. Mantenha `"version": 1`.
3. Cada nó em `nodes` precisa de `id` único, `name`, `type` (`CLIENT`, `DNS_RESOLVER` ou `HTTP_SERVER`), posição `x`/`y`, `available` (`false` = recebe e não responde) e `responseDelayMs`.
4. Cada link em `links` é direcionado (`from` → `to`), referencia IDs existentes e tem `latencyMs` inteiro ≥ 0. Para ida e volta, crie os dois sentidos.
5. Em `request`, informe `clientId`, `hostname`, `primaryResolverId`, `secondaryResolverId`, `serverId` e `dnsTimeoutMs` (inteiro positivo, em ms).
6. Abra o arquivo pela interface (**Importar**): o validador mostra o erro exato se algo estiver errado (nó inexistente, ID duplicado, tempo inválido, versão incompatível).
7. Descreva no PR o que o cenário demonstra e o resultado esperado (tempos e resposta final).
