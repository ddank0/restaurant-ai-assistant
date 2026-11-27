export const CORRELATION_ID_HEADER = 'x-correlation-id';
export const TENANT_ID_HEADER = 'x-tenant-id';
export const IDEMPOTENCY_KEY_HEADER = 'idempotency-key';
export const CONVERSATION_TOKEN_HEADER = 'x-conversation-token';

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

export type RestaurantStatus = 'ACTIVE' | 'INACTIVE';

export interface PublicRestaurant {
  id: string;
  name: string;
  slug: string;
  status: RestaurantStatus;
}

export interface PublicProductOptionItem {
  id: string;
  name: string;
  priceDelta: number;
  available: boolean;
}

export interface PublicProductOption {
  id: string;
  name: string;
  required: boolean;
  minSelections: number;
  maxSelections: number;
  items: PublicProductOptionItem[];
}

export interface PublicProduct {
  id: string;
  restaurantId: string;
  categoryId: string;
  categoryName: string;
  name: string;
  description?: string | null;
  imageUrl?: string | null;
  price: number;
  available: boolean;
  options: PublicProductOption[];
}

export interface PublicCategory {
  id: string;
  name: string;
  description?: string | null;
  sortOrder: number;
  products: PublicProduct[];
}

export interface PublicRestaurantHour {
  id: string;
  weekday: number;
  opensAt?: string | null;
  closesAt?: string | null;
  closed: boolean;
}

export interface PublicDeliveryZone {
  id: string;
  restaurantId: string;
  name: string;
  fee: number;
  active: boolean;
  coverage?: Record<string, unknown> | null;
}

export interface PublicCatalog {
  restaurantId: string;
  categories: PublicCategory[];
  hours: PublicRestaurantHour[];
  deliveryZones: PublicDeliveryZone[];
}

export interface CustomerSummary {
  id: string;
  restaurantId: string;
  name?: string | null;
  phone?: string | null;
  email?: string | null;
  createdAt: string;
}

export interface Conversation {
  id: string;
  restaurantId: string;
  restaurantName?: string;
  channel: ChannelType;
  status: ConversationStatus;
  assignedUserId?: string | null;
  sessionToken?: string;
  customer: CustomerSummary;
  createdAt: string;
  updatedAt?: string;
  closedAt?: string | null;
}

export type MessageSender = 'CUSTOMER' | 'AI' | 'STAFF' | 'SYSTEM';

export interface ChatMessage {
  id: string;
  conversationId: string;
  sender: MessageSender;
  content: string;
  metadata?: Record<string, unknown> | null;
  createdAt: string;
}

export interface SendMessageAck {
  messageId: string;
  conversationId: string;
  status: 'PROCESSING' | 'DELIVERED';
  sender: MessageSender;
  content: string;
  createdAt: string;
}

export type RealtimeEventType = 'MESSAGE_CREATED' | 'STATUS_CHANGED';

export interface ConversationRealtimeEvent {
  type: RealtimeEventType;
  conversationId: string;
  status: ConversationStatus;
  assignedUserId?: string | null;
  message?: ChatMessage | null;
  occurredAt: string;
}
