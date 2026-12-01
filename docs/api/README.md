# Contratos de API - Restaurant AI Assistant

Prefixo publico unificado no `api-gateway`: `http://localhost:3000/api/v1`.
Documentacao Swagger / OpenAPI: `http://localhost:3000/api/v1/docs` (JSON em `/api/v1/docs-json`).

## Headers Padronizados

| Header                  | Obrigatorio em                                 | Descricao                                                        |
| ----------------------- | ---------------------------------------------- | ---------------------------------------------------------------- |
| `Authorization`         | Rotas administrativas                          | `Bearer <accessToken>` JWT emitido pelo `identity-service`       |
| `X-Tenant-Id`           | Rotas administrativas multi-tenant             | UUID do restaurante alvo (validado contra membership do usuario) |
| `X-Conversation-Token`  | Rotas do cliente no Web Chat e STOMP WebSocket | Token de sessao retornado ao criar a conversa (`WEB`)            |
| `Idempotency-Key`       | `POST /api/v1/carts/{id}/checkout`             | Chave unica para evitar criacao duplicada de pedidos             |
| `X-Correlation-Id`      | Opcional (gerado automaticamente se ausente)   | Identificador de rastreamento distribuido em logs e eventos      |
| `X-RateLimit-Limit`     | Resposta do `api-gateway`                      | Limite por minuto do bucket (`30` para auth, `120` para api)     |
| `X-RateLimit-Remaining` | Resposta do `api-gateway`                      | Requisicoes restantes na janela atual de 1 minuto                |

## Formato Padrao de Erro (`ApiErrorResponse`)

```json
{
  "statusCode": 403,
  "code": "TENANT_ACCESS_DENIED",
  "message": "User does not belong to the requested restaurant tenant",
  "details": [],
  "correlationId": "f47ac10b-58cc-4372-a567-0e02b2c3d479"
}
```

## Endpoints por Dominio

### Gateway e Health Checks (`api-gateway` - 3000)

| Metodo | Rota                      | Auth    | Descricao                                             |
| ------ | ------------------------- | ------- | ----------------------------------------------------- |
| `GET`  | `/health`                 | Publico | Liveness do API Gateway                               |
| `GET`  | `/health/ready`           | Publico | Readiness (valida conectividade com Redis)            |
| `GET`  | `/api/v1/health/services` | Publico | Status agregado de todos os 6 microsservicos internos |

### Identidade e Tenants (`identity-service` - 3001)

| Metodo  | Rota                                | Auth    | Descricao                                                  |
| ------- | ----------------------------------- | ------- | ---------------------------------------------------------- |
| `POST`  | `/api/v1/auth/register`             | Publico | Registra novo usuario                                      |
| `POST`  | `/api/v1/auth/login`                | Publico | Autentica usuario e retorna `accessToken` + `refreshToken` |
| `POST`  | `/api/v1/auth/refresh`              | Publico | Renova par de tokens JWT                                   |
| `POST`  | `/api/v1/auth/logout`               | Publico | Revoga `refreshToken`                                      |
| `GET`   | `/api/v1/users/me`                  | JWT     | Retorna perfil e memberships do usuario autenticado        |
| `GET`   | `/api/v1/public/restaurants/{slug}` | Publico | Consulta dados publicos do restaurante por slug            |
| `GET`   | `/api/v1/restaurants`               | JWT     | Lista restaurantes nos quais o usuario tem vinculo         |
| `POST`  | `/api/v1/restaurants`               | JWT     | Cria restaurante (tenant) e atribui usuario como `OWNER`   |
| `GET`   | `/api/v1/restaurants/{id}`          | JWT     | Consulta detalhes do restaurante (exige membership)        |
| `PATCH` | `/api/v1/restaurants/{id}`          | JWT     | Atualiza configuracoes do restaurante                      |
| `GET`   | `/api/v1/restaurants/{id}/members`  | JWT     | Lista membros do restaurante                               |
| `POST`  | `/api/v1/restaurants/{id}/members`  | JWT     | Adiciona membro ao restaurante com papel RBAC              |

### Catalogo e Operacao (`catalog-service` - 3002)

| Metodo   | Rota                                 | Auth         | Descricao                                                                     |
| -------- | ------------------------------------ | ------------ | ----------------------------------------------------------------------------- |
| `GET`    | `/api/v1/restaurants/{id}/catalog`   | Publico      | Retorna cardapio completo (categorias, produtos, adicionais, horarios, zonas) |
| `GET`    | `/api/v1/categories`                 | JWT + Tenant | Lista categorias do restaurante                                               |
| `POST`   | `/api/v1/categories`                 | JWT + Tenant | Cria categoria                                                                |
| `PATCH`  | `/api/v1/categories/{id}`            | JWT + Tenant | Atualiza categoria                                                            |
| `DELETE` | `/api/v1/categories/{id}`            | JWT + Tenant | Remove categoria                                                              |
| `GET`    | `/api/v1/products`                   | JWT + Tenant | Lista produtos do restaurante                                                 |
| `POST`   | `/api/v1/products`                   | JWT + Tenant | Cria produto                                                                  |
| `GET`    | `/api/v1/products/{id}`              | JWT + Tenant | Consulta produto com grupos de adicionais                                     |
| `PATCH`  | `/api/v1/products/{id}`              | JWT + Tenant | Atualiza produto                                                              |
| `DELETE` | `/api/v1/products/{id}`              | JWT + Tenant | Remove produto                                                                |
| `PATCH`  | `/api/v1/products/{id}/availability` | JWT + Tenant | Alterna disponibilidade e emite `product.availability_changed.v1`             |
| `POST`   | `/api/v1/products/{id}/options`      | JWT + Tenant | Adiciona grupo de opcoes/adicionais ao produto                                |
| `GET`    | `/api/v1/restaurant-hours`           | JWT + Tenant | Consulta horarios de funcionamento                                            |
| `PUT`    | `/api/v1/restaurant-hours`           | JWT + Tenant | Substitui grade de horarios de funcionamento                                  |
| `GET`    | `/api/v1/delivery-zones`             | JWT + Tenant | Lista zonas e taxas de entrega                                                |
| `POST`   | `/api/v1/delivery-zones`             | JWT + Tenant | Cadastra zona de entrega                                                      |
| `PATCH`  | `/api/v1/delivery-zones/{id}`        | JWT + Tenant | Atualiza zona de entrega                                                      |

### Carrinhos e Pedidos (`order-service` - 3003)

| Metodo   | Rota                                | Auth                 | Descricao                                                                                                                        |
| -------- | ----------------------------------- | -------------------- | -------------------------------------------------------------------------------------------------------------------------------- |
| `POST`   | `/api/v1/carts`                     | Publico/JWT + Tenant | Cria carrinho de compras                                                                                                         |
| `GET`    | `/api/v1/carts/{id}`                | Publico/JWT + Tenant | Consulta carrinho com totais calculados                                                                                          |
| `POST`   | `/api/v1/carts/{id}/items`          | Publico/JWT + Tenant | Adiciona item validando preco no `catalog-service`                                                                               |
| `PATCH`  | `/api/v1/carts/{id}/items/{itemId}` | Publico/JWT + Tenant | Atualiza quantidade/observacao do item                                                                                           |
| `DELETE` | `/api/v1/carts/{id}/items/{itemId}` | Publico/JWT + Tenant | Remove item do carrinho                                                                                                          |
| `POST`   | `/api/v1/carts/{id}/checkout`       | Publico/JWT + Tenant | Converte carrinho em pedido (`PLACED`) de forma idempotente                                                                      |
| `GET`    | `/api/v1/orders`                    | JWT + Tenant         | Lista pedidos do restaurante (com filtros de status)                                                                             |
| `GET`    | `/api/v1/orders/{id}`               | JWT + Tenant         | Consulta detalhes, itens e historico do pedido                                                                                   |
| `PATCH`  | `/api/v1/orders/{id}/status`        | JWT + Tenant         | Atualiza status seguindo a maquina de estados (`PLACED -> ACCEPTED -> PREPARING -> OUT_FOR_DELIVERY -> COMPLETED` / `CANCELLED`) |

### Conversas e WebSocket (`conversation-service` - 3004)

| Metodo  | Rota                                   | Auth                      | Descricao                                                              |
| ------- | -------------------------------------- | ------------------------- | ---------------------------------------------------------------------- |
| `POST`  | `/api/v1/conversations`                | Publico                   | Inicia conversa `WEB` e retorna `sessionToken`                         |
| `GET`   | `/api/v1/conversations`                | JWT + Tenant              | Lista conversas do restaurante no painel administrativo                |
| `GET`   | `/api/v1/conversations/{id}`           | JWT ou Conversation Token | Consulta detalhes da conversa                                          |
| `GET`   | `/api/v1/conversations/{id}/messages`  | JWT ou Conversation Token | Lista historico de mensagens                                           |
| `POST`  | `/api/v1/conversations/{id}/messages`  | JWT ou Conversation Token | Envia mensagem (`CUSTOMER` ou `HUMAN` no handoff)                      |
| `POST`  | `/api/v1/conversations/{id}/handoff`   | JWT + Tenant              | Transfere conversa para atendimento humano                             |
| `POST`  | `/api/v1/conversations/{id}/assign`    | JWT + Tenant              | Atribui atendente humano a conversa                                    |
| `PATCH` | `/api/v1/conversations/{id}/status`    | JWT + Tenant              | Altera status (`AI_ACTIVE`, `WAITING_HUMAN`, `HUMAN_ACTIVE`, `CLOSED`) |
| `POST`  | `/api/v1/conversations/{id}/addresses` | JWT ou Conversation Token | Salva endereco de entrega do cliente                                   |
| `GET`   | `/api/v1/conversations/{id}/addresses` | JWT ou Conversation Token | Lista enderecos do cliente na conversa                                 |
| `GET`   | `/api/v1/customers`                    | JWT + Tenant              | Lista clientes do restaurante                                          |
| `GET`   | `/api/v1/customers/{id}`               | JWT + Tenant              | Consulta detalhes do cliente                                           |
| `WS`    | `ws://localhost:3004/ws` (STOMP)       | Token ou JWT              | Assinatura em `/topic/conversations/{conversationId}`                  |

### Inteligencia Artificial (`ai-service` - 3005)

| Metodo  | Rota                       | Auth         | Descricao                                              |
| ------- | -------------------------- | ------------ | ------------------------------------------------------ |
| `POST`  | `/api/v1/ai/respond`       | JWT + Tenant | Executa resposta sincrona de IA para diagnostico/teste |
| `GET`   | `/api/v1/ai/configuration` | JWT + Tenant | Consulta configuracao de IA e prompts do restaurante   |
| `PATCH` | `/api/v1/ai/configuration` | JWT + Tenant | Atualiza tom de voz, modelo, limites e instrucoes      |
| `GET`   | `/api/v1/ai/usage`         | JWT + Tenant | Consulta metricas de tokens, latencia e custo estimado |
| `GET`   | `/api/v1/ai/tools`         | JWT + Tenant | Lista tools disponiveis no `AiToolRegistry`            |

### Notificacoes (`notification-service` - 3006)

| Metodo  | Rota                              | Auth         | Descricao                                      |
| ------- | --------------------------------- | ------------ | ---------------------------------------------- |
| `GET`   | `/api/v1/notifications`           | JWT + Tenant | Lista notificacoes operacionais do restaurante |
| `GET`   | `/api/v1/notifications/{id}`      | JWT + Tenant | Consulta detalhes de uma notificacao           |
| `PATCH` | `/api/v1/notifications/{id}/read` | JWT + Tenant | Marca notificacao como `READ`                  |
| `GET`   | `/api/v1/notification-templates`  | JWT + Tenant | Lista templates de notificacao do restaurante  |
