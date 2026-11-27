-- Schema do dominio de conversas, clientes, mensagens, handoff e idempotencia de eventos (Sprint 5)

CREATE TABLE customers (
  id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL,
  name VARCHAR(150),
  phone VARCHAR(30),
  email VARCHAR(255),
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_customers_restaurant_id ON customers (restaurant_id);
CREATE INDEX idx_customers_restaurant_created_at ON customers (restaurant_id, created_at DESC);

CREATE TABLE customer_addresses (
  id UUID PRIMARY KEY,
  customer_id UUID NOT NULL REFERENCES customers (id) ON DELETE CASCADE,
  street VARCHAR(200) NOT NULL,
  number VARCHAR(30) NOT NULL,
  complement VARCHAR(120),
  district VARCHAR(120),
  city VARCHAR(120) NOT NULL,
  state VARCHAR(50) NOT NULL,
  postal_code VARCHAR(20) NOT NULL
);

CREATE INDEX idx_customer_addresses_customer_id ON customer_addresses (customer_id);

CREATE TABLE conversations (
  id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL,
  customer_id UUID NOT NULL REFERENCES customers (id) ON DELETE CASCADE,
  channel VARCHAR(20) NOT NULL,
  status VARCHAR(30) NOT NULL,
  assigned_user_id UUID,
  session_token_hash VARCHAR(64) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  closed_at TIMESTAMPTZ
);

CREATE INDEX idx_conversations_restaurant_status_created
  ON conversations (restaurant_id, status, created_at DESC);
CREATE INDEX idx_conversations_restaurant_updated
  ON conversations (restaurant_id, updated_at DESC);
CREATE INDEX idx_conversations_customer_id ON conversations (customer_id);

CREATE TABLE messages (
  id UUID PRIMARY KEY,
  conversation_id UUID NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
  sender VARCHAR(20) NOT NULL,
  content TEXT NOT NULL,
  metadata JSONB,
  created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_messages_conversation_created ON messages (conversation_id, created_at ASC);

CREATE TABLE conversation_assignments (
  id UUID PRIMARY KEY,
  conversation_id UUID NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
  user_id UUID NOT NULL,
  assigned_at TIMESTAMPTZ NOT NULL,
  ended_at TIMESTAMPTZ
);

CREATE INDEX idx_conversation_assignments_conversation_id
  ON conversation_assignments (conversation_id);

CREATE TABLE processed_events (
  event_id UUID PRIMARY KEY,
  event_type VARCHAR(100) NOT NULL,
  processed_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_processed_events_processed_at ON processed_events (processed_at);
