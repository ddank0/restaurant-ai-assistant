# ADR-007: Adapter Pattern para Canais de Atendimento no conversation-service

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisores:** Arquitetura Restaurant AI Assistant

## Contexto

No MVP, o atendimento ao cliente ocorre pelo canal Web Chat (`WEB`) via REST + WebSocket/STOMP. Entretanto, a plataforma foi concebida para suportar canais adicionais no roadmap (como WhatsApp Cloud API, Instagram Direct e outros mensageiros) sem duplicar a maquina de estados da conversa, o historico de mensagens, o handoff humano ou a integracao com o `ai-service`.

## Decisao

Aplicar o **Adapter Pattern** no `conversation-service` atraves da interface `ChannelAdapter` e do registro `ChannelAdapterRegistry`:

- `ChannelAdapter` define o contrato padronizado de canal (`channelType()`, normalizacao/envio de mensagens de saida e validacao de suporte).
- `WebChannelAdapter` implementa o canal `WEB` ativo no MVP, entregando mensagens em tempo real via `SimpMessagingTemplate` no topico STOMP `/topic/conversations/{conversationId}` protegido por `X-Conversation-Token` (cliente) ou JWT com membership no tenant (admin/staff).
- `WhatsAppAdapter` permanece estruturado como adaptador pronto para extensao futura (com contrato e registro preparados no `ChannelAdapterRegistry`), sem acoplar credenciais ou SDKs de terceiros ao nucleo de dominio.
- Todo o core de `ConversationService`, `ConversationStateMachine` e publicacao de `message.received.v1` opera de forma agnostica ao canal.

## Alternativas consideradas

1. **Logica condicional (`if/switch`) espalhada em `ConversationService`:** rapida inicialmente, mas degrada a manutenibilidade e exige alterar regras de negocio centrais a cada novo canal adicionado.
2. **Um microsservico separado por canal desde o MVP:** adiciona infraestrutura e contratos extras antes mesmo de existir integracao ativa alem do Web Chat.

## Consequencias positivas

- **Extensibilidade limpa:** adicionar WhatsApp ou outro canal requer implementar um novo `ChannelAdapter` e registra-lo, sem alterar a maquina de estados nem o `ai-service`.
- **Testabilidade isolada:** cada adaptador e testado de forma independente com mocks do transporte (ex.: `SimpMessagingTemplate`).
- **Consistencia entre canais:** mensagens `CUSTOMER`, `AI`, `HUMAN` e `SYSTEM` seguem exatamente o mesmo modelo de dados e fluxo de eventos.

## Consequencias negativas

- **Camada adicional de abstracao:** exige manter um modelo canonico de mensagem capaz de representar recursos especificos de canais futuros (midia, templates aprovados, botoes interativos).
