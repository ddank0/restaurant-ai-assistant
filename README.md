# Restaurant AI Assistant

Plataforma SaaS multi-tenant para restaurantes com atendimento inteligente via IA, gerenciamento de cardapio, pedidos, notificacoes operacionais e conversas em tempo real.

> **Estado atual:** **MVP Completo (Sprints 1 a 8 concluidas)** - 7 servicos Spring Boot 3.4.5 (Java 21) com 6 databases PostgreSQL independentes via Flyway, mensageria RabbitMQ com Outbox Pattern e DLX, rate limiting distribuido com Redis no API Gateway, frontend React + TypeScript (Web Chat + Painel Administrativo), 10 ADRs e suite E2E automatizada cobrindo todos os criterios de sucesso do MVP.

## Visao Geral da Arquitetura

```mermaid
flowchart LR
  Web["Web App (React + Vite - 5173)"] -->|HTTP /api/v1| GW["API Gateway (3000)\nRate Limit + CORS + CorrelationId"]
  Web -->|WebSocket STOMP /ws| Conv["conversation-service (3004)"]

  GW --> Id["identity-service (3001)"]
  GW --> Cat["catalog-service (3002)"]
  GW --> Ord["order-service (3003)"]
  GW --> Conv
  GW --> Ai["ai-service (3005)"]
  GW --> Notif["notification-service (3006)"]

  GW -.-> Redis["Redis (6379)\nRate Limit + Cache"]

  Id --> DB1[("identity_db")]
  Cat --> DB2[("catalog_db")]
  Ord --> DB3[("order_db")]
  Conv --> DB4[("conversation_db")]
  Ai --> DB5[("ai_db")]
  Notif --> DB6[("notification_db")]

  Id <--> MQ["RabbitMQ (5672 / 15672)\nrestaurant.events + DLX"]
  Cat <--> MQ
  Ord <--> MQ
  Conv <--> MQ
  Ai <--> MQ
  Notif <--> MQ

  Ai -->|AIProvider / OpenAI-compatible| LLM["Provedor LLM Externo\nou DeterministicMockAiProvider"]
```

## Servicos, Portas e Responsabilidades

| Servico                | Porta HTTP | Database PostgreSQL | Responsabilidades Principais                                                                       |
| ---------------------- | ---------- | ------------------- | -------------------------------------------------------------------------------------------------- |
| `web` (React + Vite)   | `5173`     | -                   | Web Chat publico do cliente (`/`, `/r/:slug`) e Painel Administrativo (`/admin`)                   |
| `api-gateway`          | `3000`     | - (usa Redis)       | Roteamento `/api/v1/**`, CORS, `X-Correlation-Id`, Swagger `/api/v1/docs` e rate limiting Redis    |
| `identity-service`     | `3001`     | `identity_db`       | Usuarios, JWT + refresh tokens, RBAC (`OWNER`, `ADMIN`, `STAFF`), cadastro e lookup de tenants     |
| `catalog-service`      | `3002`     | `catalog_db`        | Categorias, produtos, grupos de adicionais, horarios de funcionamento, zonas de entrega e cardapio |
| `order-service`        | `3003`     | `order_db`          | Carrinhos, calculo autoritativo de precos, checkout idempotente, maquina de estados e Outbox       |
| `conversation-service` | `3004`     | `conversation_db`   | Sessoes `WEB` com `X-Conversation-Token`, WebSocket STOMP (`/ws`), historico, clientes e handoff   |
| `ai-service`           | `3005`     | `ai_db`             | Orquestracao LLM (`AIProvider`), tools reais, guardrails (confirmacao explicita) e uso de tokens   |
| `notification-service` | `3006`     | `notification_db`   | Alertas operacionais no painel admin (`UNREAD`/`READ`), templates e historico de tentativas        |

## Estrutura do Monorepo

```text
restaurant-ai-assistant/
├── apps/
│   ├── api-gateway/           # Spring Cloud Gateway MVC + RedisRateLimitFilter (porta 3000)
│   ├── identity-service/      # Autenticacao JWT, RBAC e tenants (porta 3001)
│   ├── catalog-service/       # Cardapio, adicionais, horarios e zonas de entrega (porta 3002)
│   ├── order-service/         # Carrinho, checkout idempotente, pedidos e Outbox (porta 3003)
│   ├── conversation-service/  # Conversas multi-canal, Adapter Pattern e STOMP WS (porta 3004)
│   ├── ai-service/            # AIProvider (mock/openai), guardrails e tools (porta 3005)
│   ├── notification-service/  # Notificacoes operacionais e templates (porta 3006)
│   └── web/                   # Frontend React + TypeScript + Vite + Tailwind CSS (porta 5173)
├── packages/
│   ├── common-contracts/      # DTOs Java compartilhados (ApiErrorResponse, HealthCheck, enums)
│   ├── event-contracts/       # Envelope DomainEvent<T> e constantes RabbitMQ
│   ├── observability/         # CorrelationIdFilter (MDC) e Logback JSON estruturado
│   └── contracts/             # Tipos TypeScript compartilhados com o frontend
├── infrastructure/
│   ├── docker/Dockerfile.service
│   ├── postgres/init-databases.sql
│   ├── rabbitmq/rabbitmq.conf
│   └── redis/redis.conf
├── scripts/
│   └── e2e-mvp-suite.mjs      # Suite E2E automatizada dos criterios de sucesso do MVP
├── docs/
│   ├── architecture/          # Visao arquitetural e fluxos principais
│   ├── api/                   # Contratos REST, headers e autenticacao
│   ├── events/                # Contratos RabbitMQ, topologia e eventos v1
│   ├── database/              # Databases por servico e tabelas Flyway
│   └── decisions/             # 10 ADRs (ADR-001 a ADR-010)
├── pom.xml                    # Aggregator Maven multi-modulo (11 modulos)
├── docker-compose.yml         # Infraestrutura + perfil services para todos os 7 backends
├── package.json               # npm Workspaces + Turborepo + scripts utilitarios
└── .env.example               # Template de variaveis de ambiente
```

## Pre-requisitos

- **Docker** e **Docker Compose** (suficiente para compilar e executar todo o backend Java e a infraestrutura)
- **Node.js** >= 22.x e **npm** >= 10.x (para o frontend React e a suite E2E)
- Opcional para desenvolvimento Java fora de container: **JDK 21** e **Maven 3.9+**

## Instalacao e Execucao Local

### 1. Configurar variaveis de ambiente

```bash
cp .env.example .env
npm install
```

### 2. Subir infraestrutura (PostgreSQL, RabbitMQ e Redis)

```bash
npm run infra:up
```

Por padrao, o PostgreSQL escuta na porta `5434` no host (`POSTGRES_PORT=5434`) para evitar conflito com instancias locais. Os 6 databases (`identity_db`, `catalog_db`, `order_db`, `conversation_db`, `ai_db`, `notification_db`) sao criados automaticamente via `infrastructure/postgres/init-databases.sql`.

### 3. Subir todos os 7 microsservicos backend via Docker Compose

```bash
npm run services:up
```

Verifique se todos os servicos estao saudaveis:

```bash
curl http://localhost:3000/api/v1/health/services
```

### 4. Iniciar o Frontend (Web Chat e Painel Administrativo)

```bash
npm run dev
```

Acessos locais:

- **Web Chat (Cliente):** `http://localhost:5173` (ou diretamente por slug: `http://localhost:5173/r/{slug}`)
- **Painel Administrativo:** `http://localhost:5173/admin`
- **Swagger / OpenAPI (API Gateway):** `http://localhost:3000/api/v1/docs`
- **RabbitMQ Management UI:** `http://localhost:15672` (usuario/senha padrao em `.env.example`)

## Validacao, Qualidade e Testes

```bash
# Compilar e executar todos os testes unitarios Java (11 modulos Maven via Docker)
npm run backend:verify

# Lint, checagem de tipos, build e formatacao do frontend/monorepo
npm run lint
npm run typecheck
npm run build
npm run format:check

# Executar a suite E2E completa do MVP (13 validacoes ponta a ponta: chat, IA, pedidos, WS, multi-tenant e rate limit)
npm run test:e2e
```

## Ativando um Provedor LLM Real (OpenAI ou Compativel)

Por padrao, o `ai-service` executa com `AI_PROVIDER=mock` (`DeterministicMockAiProvider`), que executa o ciclo real de tool calling contra `catalog-service` e `order-service` sem custo de API externa.

Para conectar um modelo real (OpenAI, OpenRouter, Azure OpenAI, vLLM ou qualquer endpoint compativel com `/v1/chat/completions`), ajuste o arquivo `.env`:

```env
AI_PROVIDER=openai
AI_BASE_URL=https://api.openai.com
AI_API_KEY=sk-sua-chave-real
AI_MODEL=gpt-4o-mini
AI_REQUEST_TIMEOUT_MS=15000
AI_MAX_TOKENS=1024
```

Em seguida, recrie apenas o `ai-service`:

```bash
docker compose -f docker-compose.yml --profile services up -d --build ai-service
```

> **Seguranca:** Nunca exponha `AI_API_KEY` em variaveis `VITE_*` do frontend nem versione o arquivo `.env`.

## Documentacao Adicional

- [Arquitetura](./docs/architecture/README.md)
- [Contratos de API](./docs/api/README.md)
- [Contratos de Eventos (RabbitMQ)](./docs/events/README.md)
- [Modelagem de Banco de Dados](./docs/database/README.md)
- [Architecture Decision Records (ADR-001 a ADR-010)](./docs/decisions/README.md)
