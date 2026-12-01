# ADR-009: Outbox Pattern e Idempotencia Ponta a Ponta

- **Status:** Aceito
- **Data:** 2026-11-27
- **Decisores:** Arquitetura Restaurant AI Assistant

## Contexto

Em sistemas distribuidos com PostgreSQL e RabbitMQ, atualizar o banco de dados e publicar um evento no broker em duas operacoes separadas cria o problema de escrita dupla (dual-write): se o banco commita mas o broker falha, o evento se perde; se o evento e publicado mas o banco faz rollback, consumidores reagem a um estado inexistente. Alem disso, clientes web, retries de rede e tool calling de IA podem reenviar o mesmo comando de checkout mais de uma vez.

## Decisao

Adotar o **Transactional Outbox Pattern** no `order-service` combinado com **idempotencia em comandos HTTP e consumidores AMQP**:

1. **Transactional Outbox (`outbox_events` em `order_db`):**
   - Ao criar um pedido (`PLACED`) ou alterar seu status (`ACCEPTED`, `PREPARING`, `OUT_FOR_DELIVERY`, `COMPLETED`, `CANCELLED`), o `order-service` grava a entidade de dominio e o registro correspondente em `outbox_events` (`PENDING`) **na mesma transacao JDBC**.
   - Um worker agendado (`OutboxRelay`) consulta eventos pendentes, publica no exchange `restaurant.events` do RabbitMQ e marca como `PUBLISHED` (com controle de tentativas e falha).
2. **Idempotencia em checkout (`Idempotency-Key`):**
   - O endpoint `POST /api/v1/carts/{id}/checkout` aceita o header `Idempotency-Key` (e a tool `checkout_order` do `ai-service` deriva chave deterministica por conversa/calculo).
   - A restricao de unicidade por `(restaurant_id, idempotency_key)` na tabela `orders` garante que repeticoes retornem o mesmo pedido sem duplicar registros nem eventos.
3. **Consumidores idempotentes (`processed_events`):**
   - `conversation-service`, `ai-service` e `notification-service` persistem o `event_id` processado em `processed_events`, ignorando entregas duplicadas do RabbitMQ.

## Alternativas consideradas

1. **Publicacao direta no RabbitMQ dentro do servico HTTP:** mais simples, mas vulneravel a perda silenciosa de eventos ou eventos fantasmas em caso de crash entre o commit SQL e o `rabbitTemplate.convertAndSend`.
2. **Transacoes distribuidas (2PC / XA):** introduz forte acoplamento, locks prolongados e degradacao severa de throughput, alem de suporte limitado em brokers modernos.

## Consequencias positivas

- **Garantia de entrega at-least-once consistente com o banco:** nenhum pedido confirmado deixa de gerar `order.created.v1` para notificacao e acompanhamento.
- **Protecao contra pedidos duplicados:** cliques duplos, retries HTTP ou reexecucoes de IA nunca criam dois pedidos para a mesma confirmacao.
- **Reprocessamento seguro:** consumidores descartam eventos ja registrados em `processed_events`.

## Consequencias negativas

- **Pequeno atraso de propagacao:** eventos dependem do intervalo de polling do `OutboxRelay` (tipicamente centenas de milissegundos).
- **Crescimento das tabelas `outbox_events` e `processed_events`:** em producao, recomenda-se rotina periodica de arquivamento/expurgo de registros antigos ja publicados.
