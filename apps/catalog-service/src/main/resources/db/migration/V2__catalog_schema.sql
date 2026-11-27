-- Schema inicial do Catalog Service (database: catalog_db)
-- Tabelas: categories, products, product_options, product_option_items, restaurant_hours, delivery_zones

CREATE TABLE categories (
  id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL,
  name VARCHAR(120) NOT NULL,
  description TEXT,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE products (
  id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL,
  category_id UUID NOT NULL REFERENCES categories (id) ON DELETE RESTRICT,
  name VARCHAR(150) NOT NULL,
  description TEXT,
  image_url VARCHAR(500),
  price NUMERIC(12, 2) NOT NULL CHECK (price >= 0),
  available BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE product_options (
  id UUID PRIMARY KEY,
  product_id UUID NOT NULL REFERENCES products (id) ON DELETE CASCADE,
  name VARCHAR(120) NOT NULL,
  required BOOLEAN NOT NULL DEFAULT FALSE,
  min_selections INTEGER NOT NULL DEFAULT 0 CHECK (min_selections >= 0),
  max_selections INTEGER NOT NULL DEFAULT 1 CHECK (max_selections >= 1)
);

CREATE TABLE product_option_items (
  id UUID PRIMARY KEY,
  option_id UUID NOT NULL REFERENCES product_options (id) ON DELETE CASCADE,
  name VARCHAR(120) NOT NULL,
  price_delta NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (price_delta >= 0),
  available BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE restaurant_hours (
  id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL,
  weekday SMALLINT NOT NULL CHECK (weekday >= 0 AND weekday <= 6),
  opens_at TIME,
  closes_at TIME,
  closed BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT uq_restaurant_hours_weekday UNIQUE (restaurant_id, weekday)
);

CREATE TABLE delivery_zones (
  id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL,
  name VARCHAR(120) NOT NULL,
  fee NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (fee >= 0),
  active BOOLEAN NOT NULL DEFAULT TRUE,
  coverage JSONB
);

CREATE INDEX idx_categories_restaurant_sort ON categories (restaurant_id, sort_order);
CREATE INDEX idx_products_restaurant_category ON products (restaurant_id, category_id);
CREATE INDEX idx_products_restaurant_available ON products (restaurant_id, available);
CREATE INDEX idx_product_options_product ON product_options (product_id);
CREATE INDEX idx_product_option_items_option ON product_option_items (option_id);
CREATE INDEX idx_restaurant_hours_restaurant ON restaurant_hours (restaurant_id);
CREATE INDEX idx_delivery_zones_restaurant ON delivery_zones (restaurant_id, active);
