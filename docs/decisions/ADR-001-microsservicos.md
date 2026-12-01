# ADR-001: Arquitetura de Microsservicos por Dominio

- **Status:** Aceito
- **Data:** 2026-11-26
- **Decisores:** Arquitetura Restaurant AI Assistant

## Contexto

A plataforma Restaurant AI Assistant atende multiplos restaurantes em modelo SaaS multi-tenant, integrando dominios com requisitos distintos de escalabilidade, latencia e resiliencia: autenticacao e gestao de tenants (`identity-service`), cardapio e zonas de entrega (`catalog-service`), calculo e ciclo de vida de pedidos (`order-service`), mensageria em tempo real via WebSocket/STOMP (`conversation-service`), orquestracao de LLMs e tool calling (`ai-service`) e notificacoes operacionais (`notification-service`).

O processamento de IA possui latencia variavel e dependencia de provedores externos, enquanto o painel administrativo, o cardapio publico e a recepcao de pedidos precisam permanecer responsivos e isolados de falhas pontuais.

## Decisao

Adotar uma arquitetura de **microsservicos por contexto delimitado (Bounded Context)**, composta por:

- `api-gateway` (porta `3000`): ponto unico de entrada HTTP, roteamento, CORS, `X-Correlation-Id` e rate limiting distribuido com Redis.
- `identity-service` (porta `3001`): usuarios, autenticacao JWT/refresh token, papeis (RBAC) e cadastro de restaurantes (tenants).
- `catalog-service` (porta `3002`): categorias, produtos, grupos de adicionais, horarios de funcionamento e zonas de entrega.
- `order-service` (porta `3003`): carrinhos, calculo autoritativo de totais, checkout idempotente, maquina de estados de pedidos e pagamentos.
- `conversation-service` (porta `3004`): sessoes de chat multi-canal, historico de mensagens, handoff humano e entrega em tempo real via WebSocket/STOMP.
- `ai-service` (porta `3005`): integracao desacoplada com LLMs, guardrails de seguranca, execucao de tools e contabilizacao de consumo.
- `notification-service` (porta `3006`): notificacoes operacionais para o painel administrativo e historico de tentativas.

Cada servico tem deploy, ciclo de vida, configuracao e base de dados independentes, comunicando-se via REST para consultas sincronas e via RabbitMQ para eventos de dominio.

## Alternativas consideradas

1. **Monolito tradicional em uma unica aplicacao Spring Boot:** menor sobrecarga operacional no dia 1, mas acopla o processamento de IA e WebSockets ao core transacional de pedidos e dificulta isolamento de falhas e escalabilidade independente.
2. **Monolito modular com banco compartilhado:** reduz latencia de rede interna, porem nao impoe fronteiras fisicas de schema e deploy independente, aumentando o risco de acoplamento acidental entre dominios.

## Consequencias positivas

- **Isolamento de falhas:** instabilidades no provedor de IA nao impedem o funcionamento do cardapio, pedidos ou painel administrativo.
- **Escalabilidade independente:** `ai-service` e `conversation-service` podem escalar conforme volume de atendimentos sem replicar toda a plataforma.
- **Fronteiras claras de dominio:** contratos explicito via REST (`/api/v1`) e eventos (`packages/event-contracts`).
- **Seguranca por principio do menor privilegio:** credenciais de IA existem apenas no `ai-service` e segredos de emissao de JWT permanecem concentrados no `identity-service`.

## Consequencias negativas

- **Complexidade operacional:** exige orquestracao de multiplos containers (Docker Compose em dev, Kubernetes em producao) e observabilidade distribuida via `X-Correlation-Id`.
- **Consistencia eventual:** fluxos entre servicos (ex.: `message.received.v1` -> `message.processed.v1` e `order.created.v1` -> notificacao) exigem tratamento de idempotencia, retries e DLQ.
- **Sobrecarga de contratos:** mudancas em payloads compartilhados demandam versionamento disciplinado (`v1`).
