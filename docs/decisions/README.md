# Architecture Decision Records (ADRs)

Indice das decisoes arquiteturais registradas para o MVP do **Restaurant AI Assistant**:

| ID      | Titulo                                                                 | Status | Documento                                                                                  |
| ------- | ---------------------------------------------------------------------- | ------ | ------------------------------------------------------------------------------------------ |
| ADR-001 | Arquitetura de Microsservicos por Dominio                              | Aceito | [ADR-001-microsservicos.md](./ADR-001-microsservicos.md)                                   |
| ADR-002 | Monorepo Hibrido (Maven Multi-Modulo + npm Workspaces)                 | Aceito | [ADR-002-monorepo-hibrido.md](./ADR-002-monorepo-hibrido.md)                               |
| ADR-003 | Java 21 e Spring Boot 3.4.5 no Backend                                 | Aceito | [ADR-003-java-spring-boot.md](./ADR-003-java-spring-boot.md)                               |
| ADR-004 | PostgreSQL com Database por Servico e Migrations Flyway                | Aceito | [ADR-004-postgresql-database-por-servico.md](./ADR-004-postgresql-database-por-servico.md) |
| ADR-005 | RabbitMQ (Spring AMQP) para Comunicacao Assincrona por Eventos         | Aceito | [ADR-005-rabbitmq-eventos.md](./ADR-005-rabbitmq-eventos.md)                               |
| ADR-006 | API Gateway com Spring Cloud Gateway MVC e Rate Limiting Redis         | Aceito | [ADR-006-api-gateway.md](./ADR-006-api-gateway.md)                                         |
| ADR-007 | Adapter Pattern para Canais de Atendimento no conversation-service     | Aceito | [ADR-007-adapter-pattern-canais.md](./ADR-007-adapter-pattern-canais.md)                   |
| ADR-008 | Abstracao de Provedores de IA (AIProvider) e Tool Calling Seguro       | Aceito | [ADR-008-abstracao-provedores-ia.md](./ADR-008-abstracao-provedores-ia.md)                 |
| ADR-009 | Outbox Pattern e Idempotencia Ponta a Ponta                            | Aceito | [ADR-009-outbox-pattern-e-idempotencia.md](./ADR-009-outbox-pattern-e-idempotencia.md)     |
| ADR-010 | Estrategia Multi-Tenant com Isolamento Logico e Defesa em Profundidade | Aceito | [ADR-010-estrategia-multi-tenant.md](./ADR-010-estrategia-multi-tenant.md)                 |
