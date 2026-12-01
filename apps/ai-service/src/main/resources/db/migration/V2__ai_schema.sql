-- Schema do AI Service (database: ai_db) - Sprint 6
-- Tabelas: ai_configurations, prompt_versions, tool_executions, ai_usage, conversation_ai_states, processed_events

CREATE TABLE ai_configurations (
  id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL UNIQUE,
  provider VARCHAR(50) NOT NULL,
  model VARCHAR(100) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  max_tokens INTEGER NOT NULL DEFAULT 1024,
  daily_token_budget INTEGER NOT NULL DEFAULT 100000,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE prompt_versions (
  id UUID PRIMARY KEY,
  configuration_id UUID NOT NULL REFERENCES ai_configurations (id) ON DELETE CASCADE,
  version INTEGER NOT NULL,
  system_prompt TEXT NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT uq_prompt_versions_config_version UNIQUE (configuration_id, version)
);

CREATE TABLE tool_executions (
  id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL,
  conversation_id UUID NOT NULL,
  tool_name VARCHAR(80) NOT NULL,
  status VARCHAR(30) NOT NULL,
  input JSONB NOT NULL,
  result JSONB,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE ai_usage (
  id UUID PRIMARY KEY,
  configuration_id UUID NOT NULL REFERENCES ai_configurations (id) ON DELETE CASCADE,
  restaurant_id UUID NOT NULL,
  conversation_id UUID NOT NULL,
  input_tokens INTEGER NOT NULL,
  output_tokens INTEGER NOT NULL,
  estimated_cost NUMERIC(12, 6),
  evaluation_status VARCHAR(30) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE conversation_ai_states (
  conversation_id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL,
  active_cart_id UUID,
  awaiting_checkout_confirmation BOOLEAN NOT NULL DEFAULT FALSE,
  last_calculated_total NUMERIC(12, 2),
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE processed_events (
  event_id UUID PRIMARY KEY,
  event_type VARCHAR(100) NOT NULL,
  processed_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_prompt_versions_config_active
  ON prompt_versions (configuration_id, active);
CREATE INDEX idx_tool_executions_restaurant_created
  ON tool_executions (restaurant_id, created_at DESC);
CREATE INDEX idx_tool_executions_conversation_created
  ON tool_executions (conversation_id, created_at ASC);
CREATE INDEX idx_ai_usage_restaurant_created
  ON ai_usage (restaurant_id, created_at DESC);
CREATE INDEX idx_ai_usage_conversation_created
  ON ai_usage (conversation_id, created_at DESC);
CREATE INDEX idx_conversation_ai_states_restaurant
  ON conversation_ai_states (restaurant_id);
CREATE INDEX idx_processed_events_processed_at
  ON processed_events (processed_at);
