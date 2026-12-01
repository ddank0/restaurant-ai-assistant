# Modelagem de Banco de Dados (PostgreSQL + Flyway)

O projeto adota o padrao **Database per Service** sobre PostgreSQL 16 (provisionado em `infrastructure/postgres/init-databases.sql`). Todos os microsservicos utilizam **Flyway** (`src/main/resources/db/migration/`) com `spring.jpa.hibernate.ddl-auto=validate` e isolamento logico por `restaurant_id`.

## Databases e Tabelas por Servico

### 1. `identity_db` (`identity-service`)

Migrations: `apps/identity-service/src/main/resources/db/migration/` (`V1__init.sql`, `V2__identity_schema.sql`).

- `roles`: papeis RBAC do sistema (`OWNER`, `ADMIN`, `STAFF`).
- `users`: credenciais (BCrypt), nome, e-mail unico e status de conta.
- `restaurants`: cadastro de tenants (`id`, `name`, `slug` unico, telefone, endereco, configuracoes).
- `memberships`: vinculo multi-tenant entre `user_id`, `restaurant_id` e `role_id`.
- `refresh_tokens`: controle de sessoes renovaveis e revogacao no logout.

### 2. `catalog_db` (`catalog-service`)

Migrations: `apps/catalog-service/src/main/resources/db/migration/` (`V1__init.sql`, `V2__catalog_schema.sql`).

- `categories`: categorias do cardapio por `restaurant_id` com ordenacao (`display_order`).
- `products`: itens do cardapio com preco base, descricao, imagem e flag `available`.
- `product_options`: grupos de opcoes/adicionais de um produto (obrigatoriedade, minimo e maximo de selecao).
- `product_option_items`: itens selecionaveis dentro de cada grupo com preco adicional e disponibilidade.
- `restaurant_hours`: grade semanal de horarios de funcionamento por `restaurant_id`.
- `delivery_zones`: zonas de entrega ativas com taxa (`fee`), pedido minimo e tempo estimado.

### 3. `order_db` (`order-service`)

Migrations: `apps/order-service/src/main/resources/db/migration/` (`V1__init.sql`, `V2__order_schema.sql`).

- `carts`, `cart_items`, `cart_item_options`: carrinhos temporarios com snapshots de itens e adicionais validados no `catalog-service`.
- `orders`: pedidos confirmados com `restaurant_id`, `order_number`, `status`, `delivery_type`, `subtotal`, `delivery_fee`, `total` e `idempotency_key` unica por restaurante.
- `order_items`, `order_item_options`: snapshot imutavel dos itens e precos no momento do checkout.
- `order_status_history`: trilha de auditoria de todas as transicoes de status.
- `payments`: metodo e status de pagamento associado ao pedido.
- `outbox_events`: tabela do Transactional Outbox Pattern (`PENDING`, `PUBLISHED`, `FAILED`) para publicacao confiavel de `order.created.v1` e `order.status_changed.v1`.

### 4. `conversation_db` (`conversation-service`)

Migrations: `apps/conversation-service/src/main/resources/db/migration/` (`V1__init.sql`, `V2__conversation_schema.sql`).

- `customers`: clientes finais associados ao `restaurant_id`.
- `customer_addresses`: enderecos de entrega salvos por cliente/restaurante.
- `conversations`: sessoes de atendimento (`channel`, `status`, `session_token_hash` SHA-256 para seguranca do canal `WEB`).
- `messages`: historico de mensagens (`CUSTOMER`, `AI`, `HUMAN`, `SYSTEM`) e metadados JSONB.
- `conversation_assignments`: atribuicoes de atendentes humanos durante handoff.
- `processed_events`: controle de idempotencia de eventos RabbitMQ consumidos.

### 5. `ai_db` (`ai-service`)

Migrations: `apps/ai-service/src/main/resources/db/migration/` (`V1__init.sql`, `V2__ai_schema.sql`).

- `ai_configurations`: configuracoes por restaurante (tom de voz, instrucoes adicionais, limites de tokens e modelo).
- `prompt_versions`: versionamento de prompts de sistema por restaurante.
- `tool_executions`: log de auditoria de cada chamada de ferramenta (`search_menu`, `calculate_order`, `checkout_order`, etc.) com parametros e resultado.
- `ai_usage`: contabilizacao de `input_tokens`, `output_tokens`, latencia e custo estimado por requisicao/restaurante.
- `conversation_ai_states`: estado conversacional da IA (ex.: carrinho calculado e flag `awaiting_checkout_confirmation`).
- `processed_events`: controle de idempotencia de eventos RabbitMQ consumidos.

### 6. `notification_db` (`notification-service`)

Migrations: `apps/notification-service/src/main/resources/db/migration/` (`V1__init.sql`, `V2__notification_schema.sql`).

- `notifications`: notificacoes operacionais exibidas no painel administrativo (`UNREAD` / `READ`).
- `notification_templates`: templates por tipo de evento e `restaurant_id`.
- `notification_attempts`: historico de tentativas de entrega e falhas.
- `processed_events`: controle de idempotencia de eventos RabbitMQ consumidos.
