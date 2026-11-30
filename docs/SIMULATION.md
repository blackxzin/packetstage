# O que o PacketStage simula (e o que simplifica)

O motor (`engine`) é um simulador de eventos discretos. Ele modela só o necessário para a demo
"fallback de DNS": um cliente resolve um nome, cai para o resolvedor secundário se o primário não
responder a tempo, e faz uma requisição HTTP.

## Relógio e ordem dos eventos

- Usa um relógio virtual em milissegundos inteiros. O relógio real nunca é usado pelo motor; a interface
  usa o relógio real só para controlar a velocidade da animação.
- Os eventos ficam em uma `PriorityQueue` ordenada por (tempo, número sequencial). Eventos no mesmo
  milissegundo saem na ordem em que foram agendados. Com o mesmo cenário, a linha do tempo é sempre idêntica.
- Cada passo (`Simulation.step()`) processa um evento e registra um `TimelineEvent`. Por isso, o índice
  na linha do tempo identifica um ponto de forma única, mesmo quando há vários eventos no mesmo ms.

## Rede

- Os links são direcionados e têm latência fixa: a mensagem chega em `envio + latência`. Não há
  banda, fila, perda aleatória, jitter, MTU, fragmentação nem TCP (handshake, janelas, retransmissão).
- Não há roteamento: uma mensagem só vai de A para B se existir o link `A → B`. Sem link, ela é
  descartada (`MESSAGE_DROPPED`). Roteamento dinâmico fica para depois da v1.
- Não há endereços IP nem portas; os nós são identificados pelo `id`.

## DNS

- A consulta tem um único nome (`request.hostname`). O resolvedor que responde devolve sempre o servidor
  HTTP da requisição (`request.serverId`). Não há registros, TTL, cache, recursão, UDP nem truncamento.
- O resolvedor **indisponível** (`available: false`) recebe a consulta (o evento de chegada aparece na
  linha do tempo) e nunca responde.
- O resolvedor disponível responde após `responseDelayMs` (0 na demo = instantâneo).
- Cada consulta tem um prazo (`request.dnsTimeoutMs`) contado **a partir do envio**. Ao vencer o prazo
  da consulta ao primário, o cliente inicia a consulta ao secundário. Se o secundário também não
  responder a tempo, ou se não houver secundário, a requisição falha (`REQUEST_FAILED`). Não há
  novas tentativas no mesmo resolvedor.
- Correlação: todos os eventos levam o `requestId` (`req-1`), e cada consulta tem um id interno.
  O cliente só aceita a resposta da consulta **ativa**. Depois que uma resposta é aceita:
  - os timeouts pendentes são cancelados e saem da fila;
  - respostas DNS que chegarem depois viram `LATE_RESPONSE_IGNORED`;
  - não existe caminho para uma segunda requisição HTTP.

  A resposta de uma consulta que já expirou também é ignorada, mesmo que chegue antes da resposta do
  secundário.

## HTTP

- Sempre `GET /`. O servidor disponível responde `200` após `responseDelayMs`. Não há cabeçalhos, corpo,
  outros status, keep-alive nem TLS.
- Não existe timeout HTTP. Se o servidor estiver indisponível, a simulação termina com o resultado
  `NO_RESPONSE`.
- A simulação tem uma requisição por cenário e um único cliente.

## Replay e ramificação

- O replay **reexecuta** o cenário desde o início até o índice escolhido (`Run.replayTo(i)`).
  O índice `-1` é o estado inicial, antes do primeiro evento. Não guardamos fotos do estado.
- A ramificação (`BranchService.branchWithDnsTimeout`) faz o replay até o índice, muda o prazo DNS e
  roda até o fim, gerando um novo `Run`. A execução de origem é imutável e não muda.
  - Se houver consulta pendente, só o prazo **dela** muda: o novo vencimento é o envio mais o novo prazo.
    Se esse instante já passou, a expiração fica no instante da ramificação, depois do evento
    selecionado. O timeout anterior sai da fila. As consultas seguintes (ex.: ao secundário) mantêm o
    prazo do cenário.
  - Sem consulta pendente (estado inicial, ou antes do envio da primeira consulta), o novo prazo vale para
    todas as próximas consultas.
  - Se a resolução DNS já terminou nesse ponto, a ramificação é recusada com `IllegalStateException`.
- Comparação (`RunComparison`):
  - tempo total: conclusão da requisição, ou o último evento se ela não concluiu;
  - espera DNS: resposta aceita − envio da primeira consulta;
  - primeiro evento divergente: o primeiro índice em que o tempo, o tipo, a origem, o destino ou a
    descrição diferem;
  - resultado final.

## Números da demo (`examples/dns-fallback.json`)

| | Original (timeout 3000 ms) | Ramificação (500 ms no evento #2, t = 20 ms) |
|---|---|---|
| Timeout do primário | 3000 ms | 500 ms |
| DNS resolvido (secundário) | 3040 ms | 540 ms |
| Resposta HTTP 200 | 3080 ms | 580 ms |
| Primeiro evento divergente | #3 (timeout em 3000) | #3 (timeout em 500) |

## Formato do cenário JSON (versão 1)

```json
{
  "version": 1,
  "name": "texto",
  "nodes": [ { "id": "texto", "name": "texto", "type": "CLIENT | DNS_RESOLVER | HTTP_SERVER",
               "x": 0, "y": 0, "available": true, "responseDelayMs": 0 } ],
  "links": [ { "from": "id", "to": "id", "latencyMs": 20 } ],
  "request": { "clientId": "id", "hostname": "texto", "primaryResolverId": "id",
               "secondaryResolverId": "id (opcional)", "serverId": "id", "dnsTimeoutMs": 3000 }
}
```

- Campos opcionais e padrões: `name` ("Cenário sem nome"), `x`/`y` (0), `available` (true),
  `responseDelayMs` (0), `secondaryResolverId` (sem fallback).
- Os tempos são inteiros em milissegundos, de 0 a 86.400.000. `dnsTimeoutMs` precisa ser maior que 0.
  Números fracionários (`1.5`), em notação científica (`1e20`) ou em texto são rejeitados.
- Os IDs são únicos. Links e requisição só podem citar nós que existem. Os resolvedores precisam ser
  `DNS_RESOLVER`, o servidor `HTTP_SERVER` e o cliente `CLIENT`.
- Campos desconhecidos são **ignorados**.
- Limites do importador: 1 MiB, aninhamento 32, 500 nós, 2000 links e 200 caracteres por texto.
  Chaves repetidas e conteúdo depois do objeto são rejeitados.
- O importador junta todos os erros encontrados e os mostra em português, citando o campo e o ID.
