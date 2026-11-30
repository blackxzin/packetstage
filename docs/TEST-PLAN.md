# PacketStage — Plano de testes (QA)

Escopo: SPEC.md seções 1, 2, 4 e 5, mais casos de borda. Cada caso indica o módulo, o tipo de teste e o resultado esperado. Os IDs (`ENG-`, `BR-`, `IO-`, `DEMO-`, `UI-`) são usados no relatório de bugs.

Convenção de tempos: travessia de link = 20 ms, salvo indicação. Tempos em ms do relógio virtual. Nenhum teste usa `Thread.sleep` nem relógio real.

## 0. Critérios gerais

| ID | Critério | Como verificar |
|----|----------|----------------|
| GEN-01 | `./gradlew build` passa no Linux com Java 21 | comando local + CI |
| GEN-02 | `engine` não depende de JavaFX nem Jackson | `./gradlew :engine:dependencies` e inspeção de imports |
| GEN-03 | Determinismo: mesmo cenário rodado 2× gera linha do tempo idêntica (índice, tempo, origem, destino, tipo, descrição, requestId) | JUnit |
| GEN-04 | `runToEnd()` termina sem relógio real (teste com `assertTimeoutPreemptively` de 2 s para cenário com timeout de 3000 ms virtuais) | JUnit |
| GEN-05 | Objetos de domínio imutáveis: `withX` retorna cópia; original inalterado | JUnit |

## 1. Motor de simulação (engine)

### 1.1 Ordenação de eventos

| ID | Caso | Esperado |
|----|------|----------|
| ENG-01 | Dois eventos agendados no mesmo ms | Saem na ordem de agendamento (número sequencial crescente) |
| ENG-02 | Eventos agendados fora de ordem de tempo | Processados em ordem crescente de tempo |
| ENG-03 | Muitos eventos no mesmo ms (≥ 3), agendados intercalados com eventos de outro ms | Ordem estável por (tempo, seq); repetível em N execuções |
| ENG-04 | Índice da linha do tempo | Índices contíguos 0..n-1, tempos não decrescentes |

### 1.2 Resolução DNS e HTTP

| ID | Caso | Cenário | Esperado |
|----|------|---------|----------|
| ENG-10 | DNS responde antes do timeout | Primário disponível, timeout 3000 | Consulta chega em 20, resposta DNS chega em 40; HTTP enviado em 40, chega na API em 60, resposta HTTP 200 em 80. Nenhuma consulta ao secundário |
| ENG-11 | Timeout antigo após resposta aceita (borda) | Igual ENG-10 | Evento de timeout em 3000 não aparece como efetivo (ou aparece marcado como ignorado); não inicia consulta ao secundário; exatamente 1 requisição HTTP |
| ENG-12 | Fallback | Primário indisponível, timeout 3000 | Primário recebe em 20 e não responde; timeout em 3000; início da consulta ao secundário em 3000; resposta DNS em 3040; HTTP 200 em 3080 |
| ENG-13 | Resposta tardia não gera 2ª requisição HTTP (borda) | Primário disponível com link lento (ex.: 2000 ms por sentido, resposta chega em 4000), timeout 500, secundário normal | DNS aceito do secundário em 540; resposta do primário em 4000 ignorada; exatamente 1 HTTP request e 1 resposta HTTP |
| ENG-14 | Resolvedor indisponível | Primário `available=false` | Linha do tempo mostra chegada da consulta no primário e nenhuma resposta dele |
| ENG-15 | Correlação por requestId | Qualquer cenário | Todos os eventos da requisição têm o mesmo requestId |
| ENG-16 | Ambos resolvedores indisponíveis | Primário e secundário off | Requisição termina com falha (resultado final ≠ 200), sem HTTP, sem loop infinito |
| ENG-17 | Motivo da espera | Fallback, estado no instante 1000 | Estado expõe motivo legível (ex.: "aguardando resposta do DNS Principal, timeout em 3000 ms") |
| ENG-18 | Mensagens em trânsito | Instante 10 do ENG-12 | 1 mensagem em trânsito Cliente→DNS Principal, envio 0, chegada 20 |
| ENG-19 | Campos da linha do tempo | Qualquer evento | Tem horário, origem, destino, tipo e descrição não vazia |

## 2. Replay e ramificação

| ID | Caso | Esperado |
|----|------|----------|
| BR-01 | Replay até índice k | Estado igual ao obtido executando passo a passo até k (comparar linha do tempo prefixo) |
| BR-02 | Replay com eventos no mesmo ms | Seleciona pelo índice, não pelo tempo: replay até o 1º de dois eventos simultâneos não aplica o 2º |
| BR-03 | Estado inicial (antes do 1º evento) | Possível selecionar; linha do tempo vazia, nada em trânsito |
| BR-04 | Ramificação reduz timeout (demo) | Ramificar no evento "DNS Principal recebeu consulta" (t=20), timeout 500 → novo vencimento = envio (0) + 500 = 500; secundário inicia em 500; DNS em 540; HTTP 200 em 580 |
| BR-05 | Timeout anterior invalidado | Na ramificação do BR-04 não há timeout efetivo em 3000 nem 2ª consulta ao secundário |
| BR-06 | Ramificação com prazo já vencido (borda) | Ramificar em t=20 com timeout 10 (envio 0 + 10 = 10 < 20) → expiração agendada em 20 (instante da ramificação), não no passado; secundário inicia em 20, DNS em 60, HTTP 200 em 100 |
| BR-07 | Prazo exatamente igual ao instante da ramificação | Timeout 20 ramificando em t=20 → expira em 20, depois do evento selecionado (ordem por seq) |
| BR-08 | Preservação da original | Após criar e rodar a ramificação, a original tem a mesma linha do tempo (equals) e resultados 3040/3080 |
| BR-09 | Ramificação sem consulta DNS pendente | Ramificar depois da resposta DNS aceita → erro claro ou operação recusada; original intacta |
| BR-10 | Comparação | `RunComparison`: tempo total 3080 vs 580; espera DNS 3040 vs 540; primeiro evento divergente = 1º evento após o ponto da ramificação (timeout em 500 na ramificação); resultado final HTTP 200 nos dois |
| BR-11 | Ramificar a ramificação | Gera 3ª execução; as duas anteriores intactas |

## 3. Cenário JSON (scenario-io)

### 3.1 Caminho feliz

| ID | Caso | Esperado |
|----|------|----------|
| IO-01 | Ler `examples/dns-fallback.json` | 4 nós (Cliente, DNS Principal, DNS Secundário, API), links de 20 ms, primário indisponível, timeout 3000 |
| IO-02 | Round-trip: ler → escrever → ler | Cenário igual ao original |
| IO-03 | Exemplo rodado | `runToEnd()` produz 3040 / 3080 |
| IO-04 | Exportar cenário editado (latência, posição, disponibilidade) | Valores persistidos |

### 3.2 Cenários inválidos (validar antes de substituir o aberto)

Cada caso deve lançar erro de validação com mensagem clara em português que identifique o problema (campo/ID) e **não** alterar o cenário aberto.

| ID | Entrada inválida | Mensagem deve citar |
|----|------------------|---------------------|
| IO-10 | Link para nó inexistente | o ID do nó ausente |
| IO-11 | Requisição referencia cliente/resolvedor/servidor inexistente | o campo e o ID |
| IO-12 | ID de nó duplicado | o ID duplicado |
| IO-13 | Latência negativa | o campo e o valor |
| IO-14 | Timeout negativo ou zero | o campo |
| IO-15 | Tempo não numérico (`"latencyMs": "abc"`) | o campo |
| IO-16 | Tempo fracionário/gigante (`1.5`, `1e20`) | rejeitado ou regra documentada |
| IO-17 | Versão incompatível (ex.: 99) e versão ausente | versão encontrada e suportada |
| IO-18 | Arquivo vazio (0 bytes) | "arquivo vazio" ou equivalente; sem stack trace |
| IO-19 | JSON malformado (sintaxe) | linha/coluna ou "JSON inválido" |
| IO-20 | Tipo de nó desconhecido | o tipo |
| IO-21 | Campos desconhecidos/extras | política documentada (ignorar ou rejeitar) |
| IO-22 | Resolvedor apontado para nó que não é DNS_RESOLVER | o ID e o tipo esperado |
| IO-23 | Arquivo enorme / aninhamento profundo | falha controlada, sem OOM (revisão com Cyber) |

## 4. Demo (seção 4) — aceite

| ID | Passo | Esperado |
|----|-------|----------|
| DEMO-01 | Abrir app pela 1ª vez | Cenário de exemplo carregado, nós com nome e tipo, interface em português |
| DEMO-02 | Rodar original (timeout 3000) | Cliente→Principal, espera, Secundário, HTTP 200. **DNS em 3040 ms, HTTP em 3080 ms** |
| DEMO-03 | Selecionar evento "DNS Principal recebeu a consulta" | Dispositivos destacados, descrição exibida |
| DEMO-04 | Criar ramificação, timeout 500 | Ramificação criada a partir do ponto |
| DEMO-05 | Rodar ramificação | **DNS em 540 ms, HTTP em 580 ms** |
| DEMO-06 | Comparação lado a lado | Tempo total, espera DNS, 1º evento divergente, resultado final |
| DEMO-07 | Voltar à original | Linha do tempo original intacta, ainda 3040/3080 |

Os passos DEMO-02..07 também são cobertos por teste automatizado no engine (BR-04, BR-08, BR-10).

## 5. Interface (manual, se houver display)

| ID | Caso |
|----|------|
| UI-01 | Adicionar e arrastar dispositivos; conectar nós |
| UI-02 | Editar latência, timeout e disponibilidade; valores inválidos rejeitados no formulário |
| UI-03 | Iniciar, pausar, avançar um evento, selecionar evento anterior |
| UI-04 | Mensagens animadas atravessando links |
| UI-05 | Painel explica por que a requisição está esperando |
| UI-06 | Importar JSON inválido (IO-10..IO-19) mostra mensagem clara e mantém cenário aberto |
| UI-07 | Exportar e reimportar |

## 6. Execução e relatório

1. `./gradlew build` (unit + integração).
2. Cobertura: JaCoCo se disponível (`./gradlew jacocoTestReport`), meta 80% em `engine` e `scenario-io`.
3. `./gradlew :desktop:run` para DEMO/UI; se não houver display, registrar bloqueio.
4. Bugs: enviados ao dev responsável (engine/scenario-io → Dev back end; desktop → Dev front end), com cópia ao Boss, referenciando o ID do caso.
