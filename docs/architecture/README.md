# Arquitetura

Documentacao arquitetural do Restaurant AI Assistant.

- Comunicacao sincrona via REST entre API Gateway e servicos internos (prefixo publico `/api/v1`).
- Comunicacao assincrona via RabbitMQ com exchange `restaurant.events` e DLX `restaurant.events.dlx`.
- Isolamento multi-tenant obrigatorio por `restaurant_id` / `tenant_id` em todos os dominios.
- Cada microsservico e independente e possui database proprio no PostgreSQL.
