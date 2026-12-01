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

// ============================================================
// Admin & Identity Contracts
// ============================================================

export type UserStatus = 'ACTIVE' | 'INACTIVE' | 'INVITED';

export interface UserSummary {
  id: string;
  name: string;
  email: string;
  status: UserStatus;
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserSummary;
}

export interface MembershipSummary {
  membershipId: string;
  restaurantId: string;
  restaurantName: string;
  restaurantSlug: string;
  role: RoleName;
}

export interface CurrentUser {
  id: string;
  name: string;
  email: string;
  status: UserStatus;
  createdAt: string;
  memberships: MembershipSummary[];
}

export interface Restaurant {
  id: string;
  name: string;
  slug: string;
  phone?: string | null;
  address?: Record<string, unknown> | null;
  status: RestaurantStatus;
  role: RoleName;
  createdAt: string;
  updatedAt?: string;
}

// ============================================================
// Admin Catalog Contracts
// ============================================================

export interface Category {
  id: string;
  restaurantId: string;
  name: string;
  description?: string | null;
  active: boolean;
  sortOrder: number;
  createdAt: string;
  updatedAt?: string;
}

export interface ProductOptionItem {
  id: string;
  name: string;
  priceDelta: number;
  available: boolean;
}

export interface ProductOption {
  id: string;
  name: string;
  required: boolean;
  minSelections: number;
  maxSelections: number;
  items: ProductOptionItem[];
}

export interface Product {
  id: string;
  restaurantId: string;
  categoryId: string;
  categoryName: string;
  name: string;
  description?: string | null;
  imageUrl?: string | null;
  price: number;
  available: boolean;
  options: ProductOption[];
  createdAt: string;
  updatedAt?: string;
}

export interface DeliveryZone {
  id: string;
  restaurantId: string;
  name: string;
  fee: number;
  active: boolean;
  coverage?: Record<string, unknown> | null;
}

export interface RestaurantHour {
  id: string;
  weekday: number;
  opensAt?: string | null;
  closesAt?: string | null;
  closed: boolean;
}

// ============================================================
// Orders Contracts
// ============================================================

export type DeliveryType = 'DELIVERY' | 'PICKUP';

export type PaymentMethod = 'CASH' | 'CARD_ON_DELIVERY' | 'PIX';

export type PaymentStatus = 'PENDING' | 'PAID' | 'FAILED' | 'REFUNDED' | 'CANCELLED';

export interface OrderItemOption {
  id: string;
  optionName: string;
  itemName: string;
  priceDelta: number;
}

export interface OrderItem {
  id: string;
  productId: string;
  productName: string;
  quantity: number;
  unitPrice: number;
  subtotal: number;
  notes?: string | null;
  options: OrderItemOption[];
}

export interface OrderStatusHistory {
  id: string;
  previousStatus?: OrderStatus | null;
  newStatus: OrderStatus;
  changedBy?: string | null;
  createdAt: string;
}

export interface OrderPayment {
  id: string;
  method: PaymentMethod;
  status: PaymentStatus;
  amount: number;
  createdAt: string;
}

export interface Order {
  id: string;
  restaurantId: string;
  customerId?: string | null;
  conversationId?: string | null;
  orderNumber: number;
  status: OrderStatus;
  deliveryType: DeliveryType;
  subtotal: number;
  deliveryFee: number;
  total: number;
  paymentMethod: PaymentMethod;
  paymentStatus: PaymentStatus;
  deliveryAddressSnapshot?: Record<string, unknown> | null;
  notes?: string | null;
  items: OrderItem[];
  statusHistory: OrderStatusHistory[];
  payments: OrderPayment[];
  createdAt: string;
  updatedAt?: string;
}

// ============================================================
// Notifications Contracts
// ============================================================

export type NotificationStatus = 'UNREAD' | 'READ';

export interface NotificationAttempt {
  id: string;
  notificationId: string;
  attemptNumber: number;
  status: string;
  errorMessage?: string | null;
  attemptedAt: string;
}

export interface NotificationItem {
  id: string;
  restaurantId: string;
  type: string;
  status: NotificationStatus;
  title: string;
  message: string;
  payload: Record<string, unknown>;
  readAt?: string | null;
  createdAt: string;
  attempts?: NotificationAttempt[];
}

export interface NotificationTemplate {
  id: string;
  name: string;
  channel: string;
  content: string;
  createdAt: string;
}

// ============================================================
// AI Service Contracts
// ============================================================

export interface PromptVersion {
  id: string;
  version: number;
  systemPrompt: string;
  active: boolean;
  createdAt: string;
}

export interface AiConfiguration {
  id: string;
  restaurantId: string;
  provider: string;
  model: string;
  enabled: boolean;
  maxTokens: number;
  dailyTokenBudget: number;
  activePrompt?: PromptVersion | null;
  promptVersions: PromptVersion[];
  createdAt: string;
  updatedAt?: string;
}

export interface AiUsageEntry {
  id: string;
  conversationId: string;
  inputTokens: number;
  outputTokens: number;
  estimatedCost: number;
  evaluationStatus: string;
  createdAt: string;
}

export interface AiToolExecution {
  id: string;
  conversationId: string;
  toolName: string;
  status: string;
  input: Record<string, unknown>;
  result?: Record<string, unknown> | null;
  createdAt: string;
}

export interface AiUsage {
  restaurantId: string;
  dailyTokenBudget: number;
  tokensUsedToday: number;
  totalInputTokens: number;
  totalOutputTokens: number;
  totalEstimatedCost: number;
  totalInteractions: number;
  recentUsage: AiUsageEntry[];
  recentToolExecutions: AiToolExecution[];
}

export interface AiToolDefinition {
  name: string;
  description: string;
  parametersSchema: Record<string, unknown>;
}
