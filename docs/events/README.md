# Contratos de Eventos (RabbitMQ)

Os contratos Java compartilhados de eventos ficam em `packages/event-contracts` (`com.restaurantai.events`).

## Topologia RabbitMQ

- **Exchange principal:** `restaurant.events` (`topic`, `durable=true`)
- **Dead Letter Exchange (DLX):** `restaurant.events.dlx` (`topic`, `durable=true`)
- Cada servico consumidor declara sua fila duravel com argumento `x-dead-letter-exchange=restaurant.events.dlx` e respectiva fila `.dlq` para falhas permanentes.

## Envelope Padrao (`DomainEvent<T>`)

Todos os eventos trafegam em JSON seguindo o record `DomainEvent<T>`:

```json
{
  "eventId": "3f9a6e82-9e2b-4a76-9f64-2c12f9b98412",
  "eventType": "order.created.v1",
  "occurredAt": "2026-12-01T04:00:00Z",
  "producer": "order-service",
  "correlationId": "corr-123456",
  "tenantId": "8f2b1c40-7d1e-4b92-8e1a-1234567890ab",
  "data": {}
}
```

## Catalogo de Eventos Implementados (v1)

| Routing Key / `eventType`         | Produtor               | Consumidores                                   | Garantia / Observacoes                                                      |
| --------------------------------- | ---------------------- | ---------------------------------------------- | --------------------------------------------------------------------------- |
| `restaurant.created.v1`           | `identity-service`     | `ai-service`, `notification-service`           | Provisiona configuracao inicial de IA e templates padrao para o novo tenant |
| `message.received.v1`             | `conversation-service` | `ai-service`                                   | Dispara orquestracao de IA quando a conversa esta em `AI_ACTIVE`            |
| `message.processed.v1`            | `ai-service`           | `conversation-service`                         | Persiste resposta `AI` e faz broadcast em tempo real via STOMP WebSocket    |
| `order.created.v1`                | `order-service`        | `notification-service`, `conversation-service` | Publicado via Transactional Outbox (`outbox_events`)                        |
| `order.status_changed.v1`         | `order-service`        | `notification-service`, `conversation-service` | Publicado via Outbox; envia notificacao admin e mensagem `SYSTEM` no chat   |
| `product.availability_changed.v1` | `catalog-service`      | `ai-service` (e futuros caches)                | Notifica alteracao de disponibilidade de produto no cardapio                |

## Idempotencia e Resiliencia

- **Produtor (`order-service`):** grava `outbox_events` na mesma transacao do pedido; `OutboxRelay` garante publicacao at-least-once no RabbitMQ.
- **Consumidores (`conversation-service`, `ai-service`, `notification-service`):** registram cada `eventId` na tabela `processed_events` antes de aplicar efeitos colaterais, descartando entregas duplicadas de forma segura.
