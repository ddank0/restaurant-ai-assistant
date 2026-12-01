# Arquitetura - Restaurant AI Assistant

Este documento descreve a arquitetura implementada no MVP do **Restaurant AI Assistant**.

## Principios Arquiteturais

- **Microsservicos por dominio:** 6 servicos de negocio independentes + 1 `api-gateway` de borda, sem regras de negocio no gateway.
- **Database per Service:** cada microsservico gerencia seu proprio database logico no PostgreSQL 16 com migrations versionadas via Flyway (`spring.jpa.hibernate.ddl-auto=validate`).
- **Isolamento multi-tenant com defesa em profundidade:** todo recurso de negocio e escopado por `restaurant_id`, com validacao de membership em cada microsservico (`403 TENANT_ACCESS_DENIED`).
- **Autoridade de dominio:** precos pertencem ao `catalog-service` e calculos/totais de pedidos pertencem exclusivamente ao `order-service`; a IA nunca calcula precos nem cria pedidos sem confirmacao explicita.
- **Comunicacao hibrida:** REST sincrono via `/api/v1` para operacoes de leitura/comando e RabbitMQ (`restaurant.events` + `restaurant.events.dlx`) para eventos assincronos com Outbox Pattern e consumidores idempotentes.
- **Observabilidade padronizada:** `CorrelationIdFilter` propaga `X-Correlation-Id` em MDC, logs JSON estruturados e eventos RabbitMQ.

## Fluxos Principais do MVP

### 1. Atendimento via Chat Web + IA + Tool Calling

1. O cliente acessa a pagina publica do restaurante (`GET /api/v1/public/restaurants/{slug}` e `GET /api/v1/restaurants/{id}/catalog`).
2. O cliente inicia uma conversa `WEB` sem login (`POST /api/v1/conversations`), recebendo `conversationId` e `sessionToken` (`X-Conversation-Token`).
3. O frontend conecta-se ao `conversation-service` via WebSocket STOMP (`ws://localhost:3004/ws`) e assina `/topic/conversations/{conversationId}` apresentando `X-Conversation-Token`.
4. Ao enviar uma mensagem (`POST /api/v1/conversations/{id}/messages`), o `conversation-service` persiste a mensagem (`CUSTOMER`) e publica `message.received.v1` no RabbitMQ.
5. O `ai-service` consome `message.received.v1`, carrega o contexto da conversa, aplica `PromptInjectionGuard` e executa o `AIProvider` (`mock` ou `openai`) com tools reais:
   - `search_menu`, `product_details`, `check_availability` -> `catalog-service`
   - `calculate_order`, `checkout_order` -> `order-service`
6. O `ai-service` registra consumo em `ai_usage`, auditoria em `tool_executions` e publica `message.processed.v1`.
7. O `conversation-service` consome `message.processed.v1`, persiste a resposta (`AI`) e envia em tempo real pelo `WebChannelAdapter` no topico STOMP do cliente.

### 2. Criacao de Pedido, Outbox e Notificacao em Tempo Real

1. Apos o calculo previo (`calculate_order`), o `ai-service` marca `awaitingCheckoutConfirmation=true` em `conversation_ai_states`.
2. Somente apos confirmacao explicita do cliente (`ExplicitConfirmationPolicy`), a tool `checkout_order` aciona o `order-service` com `Idempotency-Key` deterministica.
3. O `order-service` valida precos/adicionais/taxa de entrega, grava `orders`, `order_items`, `payments`, `order_status_history` e `outbox_events` (`order.created.v1`) na mesma transacao.
4. O `OutboxRelay` publica `order.created.v1` no RabbitMQ.
5. O `notification-service` consome `order.created.v1` e cria uma notificacao `UNREAD` para o painel administrativo.
6. Quando a equipe atualiza o status (`PATCH /api/v1/orders/{id}/status`, ex.: `PLACED -> ACCEPTED -> PREPARING`), o `order-service` emite `order.status_changed.v1` via Outbox; o `conversation-service` consome o evento e entrega uma mensagem `SYSTEM` em tempo real no WebSocket do cliente.

### 3. Protecao de Borda no API Gateway

- `RedisRateLimitFilter` executa logo apos `CorrelationIdFilter`, aplicando limites por IP e janela de 1 minuto no Redis:
  - Bucket `auth` (`/api/v1/auth/**`): padrao `30 req/min` (`RATE_LIMIT_AUTH_RPM`).
  - Bucket `api` (demais `/api/v1/**`): padrao `120 req/min` (`RATE_LIMIT_RPM`).
  - Bypass para `/health`, `/health/ready`, `/actuator/**`, `/api/v1/docs/**`, `/api/v1/docs-json/**` e `OPTIONS`.
  - Fail-open seguro caso o Redis esteja temporariamente indisponivel.

## Decisoes Arquiteturais

Consulte os 10 ADRs detalhados em [docs/decisions/README.md](../decisions/README.md).
