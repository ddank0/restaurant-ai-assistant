# ADR-008: Abstracao de Provedores de IA (AIProvider) e Tool Calling Seguro

- **Status:** Aceito
- **Data:** 2026-11-29
- **Decisores:** Arquitetura Restaurant AI Assistant

## Contexto

Modelos de linguagem (LLMs) evoluem rapidamente em custo, latencia e fornecedores (OpenAI, Anthropic, Gemini, endpoints compativeis com OpenAI como Azure/OpenRouter/vLLM). Alem disso, testes automatizados em CI e ambientes locais precisam ser deterministicos, rapidos e sem custo de API externa. Por fim, a IA nunca pode inventar precos, calcular totais por conta propria ou criar pedidos sem confirmacao explicita do cliente.

## Decisao

Isolar toda integracao com LLMs no `ai-service` atras da interface `AIProvider` e do `AiProviderRegistry`:

- **`DeterministicMockAiProvider` (`AI_PROVIDER=mock`, padrao em dev/CI):** implementa o ciclo completo de tool calling (`search_menu`, `product_details`, `check_availability`, `calculate_order`, `checkout_order`) de forma 100% deterministica e sem chamadas externas, permitindo validar todo o fluxo real ponta a ponta.
- **`OpenAiCompatibleProvider` (`AI_PROVIDER=openai`):** integra-se via HTTP a qualquer API compativel com OpenAI (`/v1/chat/completions`) usando `AI_BASE_URL`, `AI_API_KEY`, `AI_MODEL`, `AI_REQUEST_TIMEOUT_MS` e `AI_MAX_TOKENS`, com suporte a function/tool calling.
- **Guardrails obrigatorios no backend:**
  - `PromptInjectionGuard`: neutraliza tentativas basicas de sobrescrita de instrucoes do sistema.
  - `ExplicitConfirmationPolicy`: bloqueia a execucao de `checkout_order` caso nao exista calculo previo pendente nem consentimento explicito do cliente na mensagem atual.
  - `AiResponseEvaluator`: valida aderencia da resposta gerada.
- **Tools reais contra os servicos autoritativos:** `search_menu`, `product_details` e `check_availability` consultam o `catalog-service`; `calculate_order` e `checkout_order` delegam calculo e persistencia ao `order-service`.
- **Contabilizacao de uso e auditoria:** toda execucao registra tokens e custos estimados em `ai_usage` e cada chamada de ferramenta em `tool_executions`.

## Alternativas consideradas

1. **Acoplar o codigo diretamente ao SDK oficial da OpenAI:** dificulta troca de provedor e complica testes deterministicos sem stubs HTTP complexos.
2. **Permitir que a IA calcule precos e monte pedidos no prompt sem tools:** alto risco de alucinacao de valores, precos desatualizados e criacao indevida de pedidos.

## Consequencias positivas

- **Portabilidade de provedor:** ativar um LLM real exige apenas configurar variaveis de ambiente no `ai-service`, sem recompilar codigo.
- **CI rapido, gratuito e confiavel:** a suite de testes unitarios e E2E executa o fluxo real de tool calling contra `catalog-service` e `order-service` com `AI_PROVIDER=mock`.
- **Seguranca financeira:** precos e totais sao sempre autoritativos do `catalog-service` e `order-service`, e nenhum pedido e criado sem confirmacao explicita.

## Consequencias negativas

- **Manutencao de dois caminhos de provedor:** recursos avancados especificos de um fornecedor (ex.: structured outputs proprietarios) precisam ser abstraidos ou tratados com cuidado no `OpenAiCompatibleProvider`.
- **Diferenca comportamental entre mock e LLM real:** prompts de sistema ainda devem ser validados periodicamente contra o modelo real em homologacao.
