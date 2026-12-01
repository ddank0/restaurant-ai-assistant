# ADR-006: API Gateway com Spring Cloud Gateway MVC e Rate Limiting Redis

- **Status:** Aceito
- **Data:** 2026-11-26
- **Decisores:** Arquitetura Restaurant AI Assistant

## Contexto

Com 6 microsservicos de dominio expostos em portas internas distintas (`3001` a `3006`), o frontend React (`apps/web`) e clientes externos precisavam de um ponto unico de entrada HTTP com roteamento uniforme sob `/api/v1`, configuracao centralizada de CORS, propagacao de `X-Correlation-Id`, health check agregado e protecao contra abuso de requisicoes (rate limiting).

## Decisao

Implementar o `api-gateway` na porta `3000` usando **Spring Cloud Gateway Server MVC** (`spring-cloud-starter-gateway-mvc`), mantendo-o estritamente como camada de borda **sem regras de negocio**:

- **Roteamento declarativo** em `application.yml` mapeando prefixos `/api/v1/**` para cada microsservico (`identity-service`, `catalog-service`, `order-service`, `conversation-service`, `ai-service` e `notification-service`).
- **Rate limiting distribuido com Redis (`RedisRateLimitFilter`):** janela fixa de 1 minuto por IP (`X-Forwarded-For` ou `remoteAddr`) e bucket (`auth` com padrao `30 req/min` para `/api/v1/auth/**`; `api` com padrao `120 req/min` para demais rotas `/api/v1/**`), retornando headers `X-RateLimit-Limit` e `X-RateLimit-Remaining`, HTTP `429 RATE_LIMIT_EXCEEDED` ao exceder, bypass para `/health`, `/health/ready`, `/actuator/**`, `/api/v1/docs/**` e `OPTIONS`, e politica **fail-open** segura caso o Redis fique indisponivel.
- **CORS centralizado** (`WebConfig`) e **Observabilidade** (`CorrelationIdFilter` + endpoint agregado `GET /api/v1/health/services`).
- **Documentacao OpenAPI/Swagger** exposta em `/api/v1/docs`.
- **Autorizacao e isolamento multi-tenant** permanecem validados em cada microsservico de destino (defesa em profundidade).

## Alternativas consideradas

1. **Spring Cloud Gateway WebFlux (reativo):** alta escalabilidade reativa, mas introduz pilha diferente (Netty/Reactor) do restante dos servicos Servlet/MVC, aumentando a curva de manutencao de filtros compartilhados como `CorrelationIdFilter`.
2. **NGINX / Kong / Traefik puro:** excelente performance em borda, mas dificulta testes unitarios Java no mesmo pipeline Maven e centralizacao de contratos `ApiErrorResponse` e `HealthCheckResponse`.

## Consequencias positivas

- **Simplicidade para o frontend:** uma unica `VITE_API_BASE_URL` (`http://localhost:3000/api/v1`).
- **Protecao distribuida contra abuso:** multiplas instancias do gateway compartilham contadores no Redis.
- **Padrao uniforme de erros e correlacao:** respostas `429` seguem o mesmo `ApiErrorResponse` dos microsservicos com `correlationId`.
- **Reuso direto de bibliotecas internas:** compartilha `common-contracts` e `observability` sem adaptacao para pilha reativa.

## Consequencias negativas

- **Ponto adicional de salto de rede:** adiciona pequena latencia (alguns milissegundos) por requisicao HTTP.
- **WebSockets STOMP conectados diretamente ao `conversation-service`:** no MVP, o endpoint `ws://localhost:3004/ws` conecta-se diretamente ao `conversation-service` para manter o proxy MVC simples; em producao, um Ingress/Load Balancer L7 faz o roteamento de `/ws`.
