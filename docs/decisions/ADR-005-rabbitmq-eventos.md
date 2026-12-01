# ADR-005: RabbitMQ (Spring AMQP) para Comunicacao Assincrona por Eventos

- **Status:** Aceito
- **Data:** 2026-11-26
- **Decisores:** Arquitetura Restaurant AI Assistant

## Contexto

Diversos fluxos da plataforma nao devem bloquear a requisicao HTTP do cliente nem criar dependencias sincronas frageis em cadeia:

- Quando o cliente envia uma mensagem no chat (`conversation-service`), o `ai-service` deve processa-la de forma assincrona e publicar a resposta de volta.
- Quando um pedido e criado ou muda de status (`order-service`), tanto o `notification-service` (alertas no painel) quanto o `conversation-service` (mensagem `SYSTEM` em tempo real no WebSocket do cliente) precisam reagir de forma desacoplada.
- Quando um restaurante e criado (`identity-service`), configuracoes iniciais de IA e templates de notificacao podem ser provisionados automaticamente.

## Decisao

Adotar **RabbitMQ 3.13** com **Spring AMQP** como broker de eventos de dominio:

- Exchange principal duravel do tipo `topic`: `restaurant.events`.
- Dead Letter Exchange (DLX) duravel do tipo `topic`: `restaurant.events.dlx`, com filas `.dlq` por consumidor para mensagens que excedem tentativas ou falham na desserializacao.
- Envelope padronizado `DomainEvent<T>` em `packages/event-contracts` contendo `eventId`, `eventType`, `occurredAt`, `producer`, `correlationId`, `tenantId` e `data`.
- Eventos versionados por routing key: `restaurant.created.v1`, `message.received.v1`, `message.processed.v1`, `order.created.v1`, `order.status_changed.v1` e `product.availability_changed.v1`.
- Consumidores com deduplicacao por `eventId` na tabela `processed_events` de cada servico consumidor.

## Alternativas consideradas

1. **Apache Kafka:** excelente para altissima vazao e replay longo de streams, mas traz maior complexidade operacional (brokers, particoes, schemas) desproporcional ao estagio de MVP.
2. **Chamadas HTTP sincronas em cadeia:** acopla a disponibilidade de todos os servicos e degrada a latencia da experiencia do cliente caso um consumidor esteja lento ou indisponivel.
3. **Redis Streams / Pub-Sub:** Pub-Sub nao garante entrega duravel; Streams exige construir manualmente recursos que o RabbitMQ oferece nativamente (roteamento por topic, acks, DLX e UI de gerenciamento).

## Consequencias positivas

- **Desacoplamento temporal e espacial:** produtores nao precisam conhecer quem consome os eventos.
- **Resiliencia a falhas:** mensagens falhas sao encaminhadas para filas DLQ sem travar o processamento das demais.
- **Rastreabilidade ponta a ponta:** `correlationId` e `tenantId` viajam no envelope `DomainEvent`, preservando logs correlacionados entre servicos.
- **Operacao simples em dev e producao:** interface de gerenciamento nativa na porta `15672` e integracao de primeira classe com Spring AMQP.

## Consequencias negativas

- **Entrega at-least-once:** exige consumidores estritamente idempotentes (`processed_events`) para evitar efeitos colaterais duplicados.
- **Latencia assincrona:** a interface web precisa combinar respostas HTTP imediatas com atualizacoes em tempo real (WebSocket STOMP e polling/refresh de notificacoes).
