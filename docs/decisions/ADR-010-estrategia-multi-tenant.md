# ADR-010: Estrategia Multi-Tenant com Isolamento Logico e Defesa em Profundidade

- **Status:** Aceito
- **Data:** 2026-11-26
- **Decisores:** Arquitetura Restaurant AI Assistant

## Contexto

O Restaurant AI Assistant e uma plataforma SaaS onde multiplos restaurantes compartilham a mesma infraestrutura de aplicacao e databases por dominio. Vazamento de dados entre tenants (ex.: um restaurante visualizar pedidos, conversas, catalogo privado, uso de IA ou notificacoes de outro restaurante) representa um risco critico de seguranca e privacidade.

## Decisao

Adotar **isolamento logico por `restaurant_id`** em todos os dominios com **defesa em profundidade**:

- **Modelo de dados:** todas as entidades de negocio (`categories`, `products`, `delivery_zones`, `carts`, `orders`, `customers`, `conversations`, `messages`, `ai_configurations`, `ai_usage`, `notifications`, etc.) carregam a coluna `restaurant_id` indexada e obrigatoria.
- **Identificacao de tenant na requisicao:** operacoes administrativas autenticadas recebem JWT emitido pelo `identity-service` e informam o tenant via header `X-Tenant-Id` ou parametro de rota/query.
- **Verificacao ativa de membership (`TenantGuard` em cada microsservico):** cada servico valida se o usuario autenticado possui vinculo (`memberships`) ativo com o `restaurant_id` alvo (consultando o `identity-service` e validando papeis `OWNER`, `ADMIN`, `STAFF`). Tentativas de acesso a outro tenant sao bloqueadas com HTTP `403 Forbidden` e codigo padronizado `TENANT_ACCESS_DENIED`.
- **Escopo estrito em queries:** todos os repositorios JPA filtram explicitamente por `restaurantId`, nunca buscando recursos sensiveis apenas por `id` sem validar propriedade do tenant.
- **Isolamento no chat publico e WebSocket:** clientes nao autenticados acessam apenas sua propria conversa usando `X-Conversation-Token` (armazenado como hash SHA-256 em `conversations.session_token_hash`), validado tanto nas rotas REST quanto no `ConversationStompChannelInterceptor` ao assinar `/topic/conversations/{conversationId}`.
- **Propagacao em eventos:** todo `DomainEvent` carrega `tenantId` explicitamente para que consumidores sempre persistam e consultem dados no escopo correto.

## Alternativas consideradas

1. **Um database fisico ou schema PostgreSQL por restaurante:** aumenta o isolamento fisico, mas eleva drasticamente o custo operacional de migrations Flyway, pools de conexao e onboarding instantaneo de novos restaurantes no MVP.
2. **Confiar apenas no `X-Tenant-Id` validado no API Gateway:** cria ponto unico de falha de autorizacao; qualquer chamada interna ou erro de configuracao no gateway exporia dados entre tenants.

## Consequencias positivas

- **Onboarding instantaneo:** criar um novo restaurante via `POST /api/v1/restaurants` leva milissegundos, sem provisionar schemas ou pools dinamicos.
- **Seguranca verificada em cada servico:** mesmo que um token valido de outro restaurante seja enviado com `X-Tenant-Id` adulterado, o servico bloqueia com `403 TENANT_ACCESS_DENIED`.
- **Custo operacional previsivel:** conexoes e migrations permanecem constantes independentemente do numero de restaurantes cadastrados.

## Consequencias negativas

- **Disciplina rigorosa em novas queries:** todo novo endpoint ou repositorio precisa obrigatoriamente aplicar o guard de tenant e filtro por `restaurant_id`, mitigado por revisao de codigo e testes automatizados cross-tenant (como na suite E2E `QUA-008`).
- **Vizinho barulhento (noisy neighbor):** um tenant com alto volume compartilha recursos de banco com os demais, exigindo indices compostos iniciando por `restaurant_id` e rate limiting no gateway.
