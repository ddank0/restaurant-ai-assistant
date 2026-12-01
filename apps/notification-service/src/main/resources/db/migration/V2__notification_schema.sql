-- Migration V2: schema completo do notification-service (notificacoes, templates, tentativas e idempotencia)

CREATE TABLE notifications (
  id UUID PRIMARY KEY,
  restaurant_id UUID NOT NULL,
  type VARCHAR(80) NOT NULL,
  status VARCHAR(30) NOT NULL DEFAULT 'UNREAD',
  title VARCHAR(200) NOT NULL,
  message TEXT NOT NULL,
  payload JSONB NOT NULL,
  read_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE notification_templates (
  id UUID PRIMARY KEY,
  name VARCHAR(100) NOT NULL UNIQUE,
  channel VARCHAR(30) NOT NULL,
  content TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE notification_attempts (
  id UUID PRIMARY KEY,
  notification_id UUID NOT NULL REFERENCES notifications(id) ON DELETE CASCADE,
  attempt_number INTEGER NOT NULL,
  status VARCHAR(30) NOT NULL,
  error_message TEXT,
  attempted_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE processed_events (
  event_id UUID PRIMARY KEY,
  event_type VARCHAR(100) NOT NULL,
  processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notifications_restaurant_id ON notifications (restaurant_id);
CREATE INDEX idx_notifications_status ON notifications (status);
CREATE INDEX idx_notifications_created_at ON notifications (created_at DESC);
CREATE INDEX idx_notifications_restaurant_status_created ON notifications (restaurant_id, status, created_at DESC);
CREATE INDEX idx_notification_attempts_notification_id ON notification_attempts (notification_id);

INSERT INTO notification_templates (id, name, channel, content, created_at)
VALUES
  (
    '11111111-1111-4111-8111-111111111101',
    'ORDER_CREATED',
    'DASHBOARD',
    'Novo pedido #{{orderNumber}} recebido no valor de R$ {{total}}.',
    NOW()
  ),
  (
    '11111111-1111-4111-8111-111111111102',
    'ORDER_STATUS_CHANGED',
    'DASHBOARD',
    'Pedido #{{orderNumber}} atualizado de {{previousStatus}} para {{newStatus}}.',
    NOW()
  ),
  (
    '11111111-1111-4111-8111-111111111103',
    'HUMAN_HANDOFF_REQUESTED',
    'DASHBOARD',
    'Cliente solicitou atendimento humano na conversa {{conversationId}}.',
    NOW()
  );
