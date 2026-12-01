# ADR-003: Java 21 e Spring Boot 3.4.5 no Backend

- **Status:** Aceito
- **Data:** 2026-11-26
- **Decisores:** Arquitetura Restaurant AI Assistant

## Contexto

O backend da plataforma precisa lidar com regras transacionais criticas (calculo de pedidos, idempotencia, transacoes com outbox), seguranca multi-tenant com JWT/RBAC, mensageria AMQP com RabbitMQ, WebSockets STOMP e integracoes HTTP resilientes com provedores de IA.

## Decisao

Padronizar todo o backend em **Java 21 (LTS)** com **Spring Boot 3.4.5** e **Spring Cloud 2024.0.1**, utilizando:

- `records`, `switch` expressions e tipagem forte do Java 21 para DTOs, contratos de eventos e configuracoes imutaveis (`@ConfigurationProperties`).
- `Spring Web`, `Spring Security`, `Spring Data JPA` (Hibernate com `ddl-auto=validate`), `Spring Data Redis`, `Spring AMQP` (RabbitMQ) e `Spring WebSocket` (STOMP).
- `Flyway` para versionamento deterministico de schemas SQL.
- `JUnit 5`, `Mockito` e `AssertJ` para testes unitarios e de integracao.
- `springdoc-openapi` para documentacao OpenAPI/Swagger e `logstash-logback-encoder` para logs estruturados em JSON.

## Alternativas consideradas

1. **Node.js com TypeScript (NestJS / Fastify):** excelente integracao com o frontend React, mas menor robustez nativa para transacoes JDBC complexas e gerenciamento de threads/pool de conexoes em microsservicos corporativos.
2. **Go:** baixo consumo de memoria e binarios leves, porem exige mais codigo boilerplate para JPA/ORM, seguranca declarativa, validacao de DTOs e integracao STOMP/AMQP no prazo do MVP.

## Consequencias positivas

- **Ecossistema maduro e produtivo:** integracao nativa e testada em producao com PostgreSQL, RabbitMQ, Redis, Flyway, JWT (`jjwt`) e Actuator.
- **Seguranca de tipos em tempo de compilacao:** reduz bugs de contrato entre camadas e microsservicos.
- **Suporte LTS prolongado:** Java 21 LTS garante estabilidade, performance (GC moderno, Virtual Threads disponiveis para evolucao futura) e facil manutencao.
- **Padronizacao entre os 7 servicos:** mesma estrutura de pacotes, filtros de observabilidade (`CorrelationIdFilter`) e tratamento padronizado de erros (`ApiErrorResponse`).

## Consequencias negativas

- **Maior consumo de memoria por servico:** cada JVM consome mais RAM que binarios Go ou servicos leves em Node.js, exigindo dimensionamento adequado dos containers.
- **Tempo de startup maior que runtimes compilados nativamente:** mitigado em producao com probes de liveness/readiness (`/health` e `/health/ready`) e possibilidade futura de GraalVM/CDS.
