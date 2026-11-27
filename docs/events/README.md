# Contratos de Eventos (RabbitMQ)

Os tipos e constantes de eventos ficam em `packages/event-contracts`.

Exchanges provisionados:

- `restaurant.events` (topic, durable)
- `restaurant.events.dlx` (topic, durable)

Eventos planejados:

- `restaurant.created.v1`
- `message.received.v1`
- `message.processed.v1`
- `order.created.v1`
- `order.status_changed.v1`
- `product.availability_changed.v1`
