# PacketStage

[![CI](https://github.com/blackxzin/packetstage/actions/workflows/ci.yml/badge.svg)](https://github.com/blackxzin/packetstage/actions/workflows/ci.yml)
[![Licença: Apache 2.0](https://img.shields.io/badge/licen%C3%A7a-Apache%202.0-blue.svg)](LICENSE)

Simulador visual de redes, open source, escrito em Java. Monte uma rede virtual, rode uma requisição, acompanhe os eventos na tela e volte a um instante anterior para testar outra decisão. O diferencial: **comparar duas execuções que começaram no mesmo ponto**.

Aplicação desktop, 100% offline — toda a comunicação acontece dentro do simulador.

## Open source, livre para estudar e usar

O PacketStage é **100% open source** sob a licença [Apache 2.0](LICENSE). Isso significa que você pode, sem pedir permissão:

- **Estudar** — usar em aulas, trabalhos, cursos e estudos individuais de redes, DNS, HTTP, timeouts e sistemas distribuídos.
- **Ensinar** — professores podem usar a demo e criar cenários próprios para mostrar o que acontece quando um servidor cai ou um timeout está mal configurado.
- **Usar e adaptar** — em projetos pessoais, acadêmicos ou comerciais, inclusive modificando o código.
- **Contribuir** — novos cenários, correções e melhorias são bem-vindos (veja [CONTRIBUTING.md](CONTRIBUTING.md)).

A única exigência da licença é manter o aviso de copyright e a cópia da licença ao redistribuir.

### Por que é bom para aprender

- Você **vê** cada mensagem atravessando a rede, com o horário exato em que ela sai e chega.
- A linha do tempo **explica por que a requisição está esperando**.
- Dá para **voltar no tempo**, mudar uma decisão (por exemplo, o timeout do DNS) e **comparar** o resultado com a execução original, lado a lado.
- O motor é Java puro, determinístico e bem testado: um bom exemplo de simulação por eventos discretos para ler e estudar.

## Requisitos

- Java 21 (JDK)
- Nada mais: o Gradle Wrapper baixa o resto na primeira execução.

## Como rodar

```bash
git clone https://github.com/blackxzin/packetstage.git
cd packetstage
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

[Apache 2.0](LICENSE) — livre para estudar, usar, modificar e distribuir.
