# Restaurant AI Assistant

Plataforma SaaS multi-tenant para restaurantes com atendimento inteligente via IA, gerenciamento de cardapio, pedidos e conversas em tempo real.

> **Estado atual:** Sprint 1 - Bootstrap do monorepo com **Java 21 + Spring Boot 3.4.5** (Maven multi-modulo) no backend, **React + TypeScript** no frontend e infraestrutura local em Docker Compose. Os modulos de negocio serao implementados nas proximas sprints.

## Arquitetura do Monorepo

```text
restaurant-ai-assistant/
├── apps/
│   ├── api-gateway/           # Spring Boot + Spring Cloud Gateway MVC (porta 3000, Swagger em /api/v1/docs)
│   ├── identity-service/      # Spring Boot + JPA + Flyway (porta 3001, identity_db)
│   ├── catalog-service/       # Spring Boot + JPA + Flyway (porta 3002, catalog_db)
│   ├── order-service/         # Spring Boot + JPA + Flyway (porta 3003, order_db)
│   ├── conversation-service/  # Spring Boot + WebSocket/STOMP + JPA + Flyway (porta 3004, conversation_db)
│   ├── ai-service/            # Spring Boot + AIProvider config + JPA + Flyway (porta 3005, ai_db)
│   ├── notification-service/  # Spring Boot + JPA + Flyway (porta 3006, notification_db)
│   └── web/                   # React + TypeScript + Vite + Tailwind CSS (porta 5173)
├── packages/
│   ├── common-contracts/      # Biblioteca Java: DTOs de health, erros e enums compartilhados
│   ├── event-contracts/       # Biblioteca Java: envelope DomainEvent e constantes RabbitMQ
│   ├── observability/         # Biblioteca Java: CorrelationIdFilter (MDC) e Logback JSON
│   └── contracts/             # Biblioteca TypeScript para o frontend React
├── infrastructure/
│   ├── docker/Dockerfile.service
│   ├── postgres/init-databases.sql
│   ├── rabbitmq/rabbitmq.conf
│   ├── redis/redis.conf
│   └── monitoring/
├── docs/
│   ├── architecture/
│   ├── database/
│   ├── api/
│   ├── events/
│   └── decisions/
├── .github/workflows/ci.yml
├── pom.xml
├── docker-compose.yml
├── package.json
├── turbo.json
└── .env.example
```

## Pre-requisitos

- **Docker** e **Docker Compose** (suficiente para compilar e executar todo o backend Java e a infraestrutura)
- **Node.js** >= 22.x e **npm** >= 10.x (para o frontend React)
- Opcional para desenvolvimento Java fora de container: **JDK 21** e **Maven 3.9+**

## Configuracao Inicial

1. Copie o arquivo de variaveis de ambiente:

```bash
cp .env.example .env
```

2. Suba a infraestrutura local (PostgreSQL, RabbitMQ e Redis):

```bash
npm run infra:up
```

Por padrao, o PostgreSQL do Docker Compose escuta na porta `5434` no host (`POSTGRES_PORT=5434`) para evitar conflito com instancias locais nas portas `5432` e `5433`.

### Databases criados automaticamente no PostgreSQL

| Microsservico          | Database            | Migrations              | Porta HTTP |
| ---------------------- | ------------------- | ----------------------- | ---------- |
| `api-gateway`          | (sem banco proprio) | -                       | `3000`     |
| `identity-service`     | `identity_db`       | Flyway (`db/migration`) | `3001`     |
| `catalog-service`      | `catalog_db`        | Flyway (`db/migration`) | `3002`     |
| `order-service`        | `order_db`          | Flyway (`db/migration`) | `3003`     |
| `conversation-service` | `conversation_db`   | Flyway (`db/migration`) | `3004`     |
| `ai-service`           | `ai_db`             | Flyway (`db/migration`) | `3005`     |
| `notification-service` | `notification_db`   | Flyway (`db/migration`) | `3006`     |

## Comandos Principais

### Backend (Java 21 + Spring Boot)

```bash
# Compilar e rodar testes de todos os modulos Java via Docker (sem precisar de JDK local)
npm run backend:verify

# Ou diretamente com Maven local (se JDK 21 + Maven 3.9+ estiverem instalados)
mvn -B verify

# Subir infraestrutura + todos os 7 microsservicos Spring Boot via Docker Compose
npm run services:up

# Derrubar os containers dos microsservicos e infraestrutura
npm run services:down
```

### Frontend (React + TypeScript)

```bash
npm install
npm run lint
npm run build
npm run typecheck
npm run format:check
npm run dev
```

## Health Checks e Endpoints de Bootstrap

- **Web App:** `http://localhost:5173`
- **API Gateway Liveness:** `GET http://localhost:3000/health`
- **API Gateway Readiness (Redis):** `GET http://localhost:3000/health/ready`
- **API Gateway Status Agregado:** `GET http://localhost:3000/api/v1/health/services`
- **API Gateway Swagger / OpenAPI:** `http://localhost:3000/api/v1/docs`
- **Microsservicos (portas 3001-3006):**
  - `GET /health` (liveness)
  - `GET /health/ready` (readiness validando PostgreSQL, RabbitMQ e Redis)
  - `GET /actuator/health` (Spring Boot Actuator)
- **RabbitMQ Management UI:** `http://localhost:15672`

## Convencoes e Seguranca

- Nunca versionar arquivos `.env` com credenciais reais.
- Cada microsservico gerencia suas proprias migrations SQL via **Flyway** (`src/main/resources/db/migration`) e usa `spring.jpa.hibernate.ddl-auto=validate` (sem sincronizacao automatica de schema em producao).
- Nenhuma regra de negocio deve ser colocada no `api-gateway`.
- Chaves de API de provedores de IA pertencem exclusivamente ao `ai-service` no backend.
