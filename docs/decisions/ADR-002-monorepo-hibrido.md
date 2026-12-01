# ADR-002: Monorepo Hibrido (Maven Multi-Modulo + npm Workspaces)

- **Status:** Aceito
- **Data:** 2026-11-26
- **Decisores:** Arquitetura Restaurant AI Assistant

## Contexto

O projeto combina um ecossistema backend em Java 21 / Spring Boot (7 aplicacoes e 3 bibliotecas compartilhadas) com um frontend moderno em React / TypeScript / Vite (`apps/web`) e contratos TypeScript compartilhados (`packages/contracts`).

Era necessario organizar o codigo de modo a garantir versionamento atomico de contratos entre backend e frontend, execucao simples de pipelines de CI e padronizacao de ferramentas, sem perder a independencia de build e deploy de cada servico.

## Decisao

Adotar um **monorepo hibrido** no repositorio `restaurant-ai-assistant`:

- **Backend Java (Maven multi-modulo):** `pom.xml` raiz declara os 10 submodulos (`packages/common-contracts`, `packages/event-contracts`, `packages/observability`, `apps/api-gateway` e os 6 microsservicos de dominio), totalizando 11 modulos Maven com o aggregator raiz.
- **Frontend TypeScript (npm Workspaces + Turborepo):** `package.json` raiz gerencia `apps/web` e `packages/contracts`, alem de centralizar scripts de formatacao (`prettier`), lint (`eslint`), infraestrutura (`infra:up`, `services:up`), verificacao backend (`backend:verify`) e testes E2E (`test:e2e`).
- **Empacotamento independente:** `infrastructure/docker/Dockerfile.service` constroi a imagem Docker de qualquer microsservico individualmente via `SERVICE_NAME`.

## Alternativas consideradas

1. **Multi-repo (um repositorio por servico):** dificulta evolucao sincronizada de contratos de eventos e APIs durante o MVP e multiplica a manutencao de CI/CD.
2. **Backend e frontend no mesmo runtime (Node.js/NestJS):** eliminaria o build hibrido, mas abriria mao da maturidade do ecossistema Spring Boot, Flyway e tipagem forte JVM escolhida no ADR-003.

## Consequencias positivas

- **Mudancas atomicas:** alteracoes em contratos de API/eventos e nos consumidores podem ser revisadas e validadas no mesmo commit/PR.
- **Reuso real sem duplicacao:** bibliotecas `common-contracts`, `event-contracts` e `observability` sao compartilhadas de forma nativa pelo Maven.
- **Onboarding simplificado:** um unico `git clone`, `npm run services:up` e `npm run dev` coloca toda a plataforma de pe.
- **CI unificado:** `.github/workflows/ci.yml` valida backend Java e frontend TypeScript em paralelo no mesmo pipeline.

## Consequencias negativas

- **Duas toolchains no mesmo repositorio:** desenvolvedores precisam conhecer comandos basicos tanto de Maven/Docker quanto de npm/Turborepo.
- **Build completo do monorepo pode crescer:** exige cache de dependencias (volume Docker `restaurant-ai-m2` e cache do Turborepo) para manter o tempo de CI baixo.
