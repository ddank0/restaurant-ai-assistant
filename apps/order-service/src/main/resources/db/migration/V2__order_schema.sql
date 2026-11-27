-- Schema do Order Service (database: order_db)
-- Tabelas: carts, cart_items, cart_item_options, orders, order_items, order_item_options, order_status_history, payments, outbox_events

CREATE TABLE carts (
  id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL,
  customer_id UUID NOT NULL,
  conversation_id UUID,
  status VARCHAR(30) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE cart_items (
  id UUID PRIMARY KEY,
  cart_id UUID NOT NULL REFERENCES carts (id) ON DELETE CASCADE,
  product_id UUID NOT NULL,
  product_name VARCHAR(150) NOT NULL,
  quantity INTEGER NOT NULL CHECK (quantity > 0),
  unit_price NUMERIC(12, 2) NOT NULL CHECK (unit_price >= 0),
  notes TEXT
);

CREATE TABLE cart_item_options (
  id UUID PRIMARY KEY,
  cart_item_id UUID NOT NULL REFERENCES cart_items (id) ON DELETE CASCADE,
  option_id UUID NOT NULL,
  option_item_id UUID NOT NULL,
  option_name VARCHAR(120) NOT NULL,
  item_name VARCHAR(120) NOT NULL,
  price_delta NUMERIC(12, 2) NOT NULL CHECK (price_delta >= 0)
);

CREATE TABLE orders (
  id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL,
  customer_id UUID NOT NULL,
  conversation_id UUID,
  order_number INTEGER NOT NULL,
  status VARCHAR(30) NOT NULL,
  delivery_type VARCHAR(20) NOT NULL,
  subtotal NUMERIC(12, 2) NOT NULL CHECK (subtotal >= 0),
  delivery_fee NUMERIC(12, 2) NOT NULL CHECK (delivery_fee >= 0),
  total NUMERIC(12, 2) NOT NULL CHECK (total >= 0),
  payment_method VARCHAR(30) NOT NULL,
  payment_status VARCHAR(30) NOT NULL,
  delivery_address_snapshot JSONB,
  notes TEXT,
  idempotency_key VARCHAR(120) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  CONSTRAINT uq_orders_restaurant_idempotency UNIQUE (restaurant_id, idempotency_key),
  CONSTRAINT uq_orders_restaurant_order_number UNIQUE (restaurant_id, order_number)
);

CREATE TABLE order_items (
  id UUID PRIMARY KEY,
  order_id UUID NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
  product_id UUID NOT NULL,
  product_name VARCHAR(150) NOT NULL,
  quantity INTEGER NOT NULL CHECK (quantity > 0),
  unit_price NUMERIC(12, 2) NOT NULL CHECK (unit_price >= 0),
  subtotal NUMERIC(12, 2) NOT NULL CHECK (subtotal >= 0),
  notes TEXT
);

CREATE TABLE order_item_options (
  id UUID PRIMARY KEY,
  order_item_id UUID NOT NULL REFERENCES order_items (id) ON DELETE CASCADE,
  option_name VARCHAR(120) NOT NULL,
  item_name VARCHAR(120) NOT NULL,
  price_delta NUMERIC(12, 2) NOT NULL CHECK (price_delta >= 0)
);

CREATE TABLE order_status_history (
  id UUID PRIMARY KEY,
  order_id UUID NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
  previous_status VARCHAR(30),
  new_status VARCHAR(30) NOT NULL,
  changed_by VARCHAR(120),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE payments (
  id UUID PRIMARY KEY,
  order_id UUID NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
  method VARCHAR(30) NOT NULL,
  status VARCHAR(30) NOT NULL,
  amount NUMERIC(12, 2) NOT NULL CHECK (amount >= 0),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE outbox_events (
  id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL,
  event_type VARCHAR(100) NOT NULL,
  correlation_id VARCHAR(100) NOT NULL,
  payload JSONB NOT NULL,
  status VARCHAR(30) NOT NULL,
  attempts INTEGER NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  published_at TIMESTAMPTZ
);

CREATE INDEX idx_carts_restaurant_status ON carts (restaurant_id, status);
CREATE INDEX idx_carts_customer ON carts (customer_id);
CREATE INDEX idx_cart_items_cart ON cart_items (cart_id);
CREATE INDEX idx_cart_item_options_item ON cart_item_options (cart_item_id);
CREATE INDEX idx_orders_restaurant_created ON orders (restaurant_id, created_at DESC);
CREATE INDEX idx_orders_restaurant_status ON orders (restaurant_id, status);
CREATE INDEX idx_order_items_order ON order_items (order_id);
CREATE INDEX idx_order_item_options_item ON order_item_options (order_item_id);
CREATE INDEX idx_order_status_history_order ON order_status_history (order_id, created_at ASC);
CREATE INDEX idx_payments_order ON payments (order_id);
CREATE INDEX idx_outbox_events_status_created ON outbox_events (status, created_at ASC);
CREATE INDEX idx_outbox_events_restaurant ON outbox_events (restaurant_id);
