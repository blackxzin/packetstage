# PacketStage

Simulador visual de redes, open source, escrito em Java. Monte uma rede virtual, rode uma requisição, acompanhe os eventos na tela e volte a um instante anterior para testar outra decisão. O diferencial: **comparar duas execuções que começaram no mesmo ponto**.

Aplicação desktop, 100% offline — toda a comunicação acontece dentro do simulador.

## Requisitos

- Java 21 (JDK)
- Nada mais: o Gradle Wrapper baixa o resto na primeira execução.

## Como rodar

```bash
./gradlew :desktop:run     # abre a aplicação
./gradlew build            # compila e roda todos os testes
```

## Módulos

```mermaid
flowchart LR
    desktop["desktop<br/>JavaFX + ponto de entrada"] --> scenario["scenario-io<br/>JSON: ler, escrever, validar"]
    desktop --> engine["engine<br/>Java puro: topologia, eventos, relógio"]
    scenario --> engine
```

| Módulo | Responsabilidade |
|--------|------------------|
| `engine` | Topologia, relógio virtual, fila de eventos, simulação, replay e ramificação. Sem JavaFX nem Jackson. |
| `scenario-io` | Leitura, escrita e validação de cenários JSON (Jackson). |
| `desktop` | Interface JavaFX: canvas, linha do tempo, controles de reprodução, comparação. |

## O que é simulado

- **Nós:** cliente, resolvedor DNS e servidor HTTP. **Links** direcionados com latência fixa em ms.
- **Relógio virtual:** eventos numa `PriorityQueue` ordenada por (tempo simulado, número sequencial). Mesma entrada → mesma ordem e mesmo resultado. O relógio real só controla a velocidade da animação.
- **Eventos:** início da requisição, envio e chegada de mensagem, resposta DNS, expiração de timeout, início da consulta ao DNS secundário e resposta HTTP.
- **Falhas:** um resolvedor pode ser marcado como indisponível — recebe a consulta e não responde.
- **Correlação:** cada evento carrega o ID da requisição. Depois que uma resposta DNS é aceita, timeouts antigos e respostas tardias são ignorados.

Os protocolos são simplificados (sem pacotes reais, TTL, cache, TCP/handshake, perda aleatória). Detalhes em [docs/SIMULATION.md](docs/SIMULATION.md).

## Demo: fallback de DNS

O cenário `examples/dns-fallback.json` abre automaticamente. Quatro nós: **Cliente**, **DNS Principal** (indisponível), **DNS Secundário** e **API**; 20 ms por travessia de link.

1. Clique em **Iniciar**. O cliente consulta o DNS Principal, espera o timeout de 3.000 ms, consulta o Secundário e recebe HTTP 200 da API.
2. Na linha do tempo, selecione o evento em que o **DNS Principal recebeu a consulta**.
3. Clique em **Criar ramificação** e reduza o timeout para **500 ms**.
4. Rode a ramificação e veja a comparação lado a lado:

| Métrica | Original | Ramificação |
|---------|---------:|------------:|
| DNS resolvido | 3.040 ms | 540 ms |
| Resposta HTTP | 3.080 ms | 580 ms |

5. Volte para a execução **Original**: ela continua disponível e intacta.

## Contribuindo com um cenário

Veja [CONTRIBUTING.md](CONTRIBUTING.md).

## Fora do escopo da v0.1

Protocolos adicionais, roteamento dinâmico e plugins.

## Licença

[Apache 2.0](LICENSE)
