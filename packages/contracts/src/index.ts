export const CORRELATION_ID_HEADER = 'x-correlation-id';
export const TENANT_ID_HEADER = 'x-tenant-id';
export const IDEMPOTENCY_KEY_HEADER = 'idempotency-key';

export type DependencyStatus = 'up' | 'down' | 'not_configured';

export interface DependencyHealth {
  status: DependencyStatus;
  latencyMs?: number;
  message?: string;
}

export interface HealthCheckResponse {
  status: 'ok' | 'degraded' | 'error';
  service: string;
  version: string;
  timestamp: string;
  uptimeSeconds: number;
  dependencies?: Record<string, DependencyHealth>;
}

export interface ApiErrorResponse {
  statusCode: number;
  code: string;
  message: string;
  details?: unknown[];
  correlationId: string;
}

export interface PaginatedResponse<T> {
  items: T[];
  page: number;
  pageSize: number;
  total: number;
  totalPages: number;
}

export type RoleName = 'PLATFORM_ADMIN' | 'RESTAURANT_ADMIN' | 'RESTAURANT_STAFF';

export type ChannelType = 'WEB' | 'WHATSAPP';

export type ConversationStatus = 'OPEN' | 'AI_ACTIVE' | 'WAITING_HUMAN' | 'HUMAN_ACTIVE' | 'CLOSED';

export type OrderStatus =
  | 'PENDING_CONFIRMATION'
  | 'PLACED'
  | 'ACCEPTED'
  | 'PREPARING'
  | 'READY'
  | 'OUT_FOR_DELIVERY'
  | 'DELIVERED'
  | 'CANCELLED';

export interface TenantContext {
  tenantId: string;
  userId?: string;
  role?: RoleName;
  correlationId: string;
}
