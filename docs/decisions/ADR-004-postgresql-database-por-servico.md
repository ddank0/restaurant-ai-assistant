# ADR-004: PostgreSQL com Database por Servico e Migrations Flyway

- **Status:** Aceito
- **Data:** 2026-11-26
- **Decisores:** Arquitetura Restaurant AI Assistant

## Contexto

Em uma arquitetura de microsservicos, o compartilhamento direto de tabelas entre servicos cria acoplamento forte de schema, impede evolucoes independentes e dificulta o isolamento de carga e falhas. Alem disso, o dominio de pedidos, cardapio, identidade e conversas exige integridade referencial, transacoes ACID e suporte a JSONB para metadados e snapshots.

## Decisao

Adotar **PostgreSQL 16** com o padrao **Database per Service**, mantendo 6 databases logicos isolados no cluster (provisionados automaticamente em `infrastructure/postgres/init-databases.sql`):

- `identity_db` -> `identity-service`
- `catalog_db` -> `catalog-service`
- `order_db` -> `order-service`
- `conversation_db` -> `conversation-service`
- `ai_db` -> `ai-service`
- `notification_db` -> `notification-service`

Cada microsservico:

- Possui suas proprias migrations SQL versionadas em `src/main/resources/db/migration/` gerenciadas pelo **Flyway** (`V1__init.sql`, `V2__*_schema.sql`, etc.).
- Executa Hibernate com `spring.jpa.hibernate.ddl-auto=validate`, proibindo alteracoes automaticas de schema em runtime.
- Nunca acessa diretamente o banco de dados de outro servico; toda integracao entre dominios ocorre via APIs REST ou eventos no RabbitMQ.

## Alternativas consideradas

1. **Banco de dados unico compartilhado entre todos os servicos:** simplifica joins entre dominios, mas quebra o encapsulamento dos microsservicos e transforma qualquer alteracao de tabela em risco global.
2. **Bancos NoSQL (MongoDB / DynamoDB) para catalogo e conversas:** flexivel para documentos, mas adiciona mais motores de banco para operar no MVP e perde garantias ACID simples para Outbox Pattern e idempotencia.

## Consequencias positivas

- **Autonomia total de schema:** cada servico evolui suas tabelas e indices sem impactar outros dominios.
- **Consistencia ACID onde importa:** transacoes atomicas garantem gravacao conjunta de pedidos, itens, historico de status e eventos de outbox.
- **Migracoes auditaveis e reproduziveis:** Flyway garante que desenvolvimento, CI e producao apliquem exatamente o mesmo historico SQL.
- **Caminho simples para separacao fisica:** migrar um database logico para uma instancia RDS/PostgreSQL dedicada nao exige mudanca de codigo.

## Consequencias negativas

- **Ausencia de joins SQL entre dominios:** consultas cruzadas exigem chamadas HTTP (ex.: `order-service` consulta `catalog-service` para precos) ou snapshots locais (ex.: nome e preco do produto gravados em `order_items`).
- **Consistencia eventual entre servicos:** alteracoes em um dominio propagam-se de forma assincrona via eventos.
