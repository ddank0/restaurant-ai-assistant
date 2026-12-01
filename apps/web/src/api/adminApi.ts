import {
  TENANT_ID_HEADER,
  type AiConfiguration,
  type AiToolDefinition,
  type AiUsage,
  type ApiErrorResponse,
  type AuthResponse,
  type Category,
  type ChatMessage,
  type Conversation,
  type ConversationStatus,
  type CurrentUser,
  type DeliveryZone,
  type NotificationItem,
  type NotificationStatus,
  type NotificationTemplate,
  type Order,
  type OrderStatus,
  type Product,
  type ProductOption,
  type Restaurant,
  type SendMessageAck,
} from '@restaurant-ai/contracts';
import { API_BASE_URL, ApiClientError } from '../services/chatApi';

const AUTH_STORAGE_KEY = 'restaurant-ai:admin:auth';
const TENANT_STORAGE_KEY = 'restaurant-ai:admin:tenantId';

export interface StoredAdminAuth {
  accessToken: string;
  refreshToken: string;
}

export function readStoredAdminAuth(): StoredAdminAuth | null {
  try {
    const raw = window.localStorage.getItem(AUTH_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<StoredAdminAuth>;
    if (parsed.accessToken && parsed.refreshToken) {
      return {
        accessToken: parsed.accessToken,
        refreshToken: parsed.refreshToken,
      };
    }
    return null;
  } catch {
    return null;
  }
}

export function writeStoredAdminAuth(auth: StoredAdminAuth): void {
  try {
    window.localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(auth));
  } catch {
    // Ignora falha de armazenamento privado
  }
}

export function clearStoredAdminAuth(): void {
  try {
    window.localStorage.removeItem(AUTH_STORAGE_KEY);
    window.localStorage.removeItem(TENANT_STORAGE_KEY);
  } catch {
    // Ignora falha de armazenamento privado
  }
}

export function readStoredTenantId(): string | null {
  try {
    return window.localStorage.getItem(TENANT_STORAGE_KEY);
  } catch {
    return null;
  }
}

export function writeStoredTenantId(tenantId: string): void {
  try {
    window.localStorage.setItem(TENANT_STORAGE_KEY, tenantId);
  } catch {
    // Ignora falha de armazenamento privado
  }
}

async function parseJsonOrVoid<T>(res: Response): Promise<T> {
  if (!res.ok) {
    let errorBody: Partial<ApiErrorResponse> | null = null;
    try {
      errorBody = (await res.json()) as Partial<ApiErrorResponse>;
    } catch {
      // Sem corpo JSON estruturado
    }
    throw new ApiClientError(
      res.status,
      errorBody?.code ?? `HTTP_${res.status}`,
      errorBody?.message ?? `Falha na requisicao (HTTP ${res.status})`,
    );
  }

  if (res.status === 204) {
    return undefined as T;
  }

  const text = await res.text();
  if (!text) {
    return undefined as T;
  }
  return JSON.parse(text) as T;
}

let inFlightRefresh: Promise<StoredAdminAuth | null> | null = null;

async function attemptTokenRefresh(): Promise<StoredAdminAuth | null> {
  if (inFlightRefresh) {
    return inFlightRefresh;
  }

  const current = readStoredAdminAuth();
  if (!current?.refreshToken) {
    return null;
  }

  inFlightRefresh = (async () => {
    try {
      const res = await fetch(`${API_BASE_URL}/auth/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: current.refreshToken }),
      });
      if (!res.ok) {
        clearStoredAdminAuth();
        return null;
      }
      const refreshed = (await res.json()) as AuthResponse;
      const nextAuth: StoredAdminAuth = {
        accessToken: refreshed.accessToken,
        refreshToken: refreshed.refreshToken,
      };
      writeStoredAdminAuth(nextAuth);
      return nextAuth;
    } catch {
      clearStoredAdminAuth();
      return null;
    } finally {
      inFlightRefresh = null;
    }
  })();

  return inFlightRefresh;
}

interface AuthFetchOptions {
  method?: 'GET' | 'POST' | 'PATCH' | 'PUT' | 'DELETE';
  tenantId?: string | null;
  body?: unknown;
  signal?: AbortSignal;
}

async function authRequest<T>(path: string, options: AuthFetchOptions = {}): Promise<T> {
  const execute = async (accessToken: string): Promise<Response> => {
    const headers: Record<string, string> = {
      Authorization: `Bearer ${accessToken}`,
    };
    if (options.tenantId) {
      headers[TENANT_ID_HEADER] = options.tenantId;
    }
    if (options.body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }

    return fetch(`${API_BASE_URL}${path}`, {
      method: options.method ?? 'GET',
      headers,
      body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
      signal: options.signal,
    });
  };

  const auth = readStoredAdminAuth();
  if (!auth?.accessToken) {
    throw new ApiClientError(401, 'UNAUTHORIZED', 'Sessao administrativa nao autenticada.');
  }

  let res = await execute(auth.accessToken);
  if (res.status === 401) {
    const refreshed = await attemptTokenRefresh();
    if (refreshed?.accessToken) {
      res = await execute(refreshed.accessToken);
    }
  }

  return parseJsonOrVoid<T>(res);
}

// ============================================================
// Auth & Identity
// ============================================================

export async function loginAdmin(email: string, password: string): Promise<AuthResponse> {
  const res = await fetch(`${API_BASE_URL}/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: email.trim(), password }),
  });
  const data = await parseJsonOrVoid<AuthResponse>(res);
  writeStoredAdminAuth({ accessToken: data.accessToken, refreshToken: data.refreshToken });
  return data;
}

export async function registerAdmin(
  name: string,
  email: string,
  password: string,
): Promise<AuthResponse> {
  const res = await fetch(`${API_BASE_URL}/auth/register`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name: name.trim(), email: email.trim(), password }),
  });
  const data = await parseJsonOrVoid<AuthResponse>(res);
  writeStoredAdminAuth({ accessToken: data.accessToken, refreshToken: data.refreshToken });
  return data;
}

export async function logoutAdmin(): Promise<void> {
  const auth = readStoredAdminAuth();
  if (auth?.refreshToken) {
    try {
      await fetch(`${API_BASE_URL}/auth/logout`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${auth.accessToken}`,
        },
        body: JSON.stringify({ refreshToken: auth.refreshToken }),
      });
    } catch {
      // Logout local continua mesmo se chamada remota falhar
    }
  }
  clearStoredAdminAuth();
}

export function getCurrentUser(signal?: AbortSignal): Promise<CurrentUser> {
  return authRequest<CurrentUser>('/users/me', { signal });
}

export function listRestaurants(signal?: AbortSignal): Promise<Restaurant[]> {
  return authRequest<Restaurant[]>('/restaurants', { signal });
}

export function createRestaurant(payload: {
  name: string;
  slug: string;
  phone?: string;
}): Promise<Restaurant> {
  return authRequest<Restaurant>('/restaurants', {
    method: 'POST',
    body: {
      name: payload.name.trim(),
      slug: payload.slug.trim().toLowerCase(),
      phone: payload.phone?.trim() || undefined,
    },
  });
}

// ============================================================
// Catalog
// ============================================================

export function listCategories(tenantId: string, signal?: AbortSignal): Promise<Category[]> {
  return authRequest<Category[]>('/categories', { tenantId, signal });
}

export function createCategory(
  tenantId: string,
  payload: { name: string; description?: string; sortOrder?: number },
): Promise<Category> {
  return authRequest<Category>('/categories', {
    method: 'POST',
    tenantId,
    body: payload,
  });
}

export function updateCategory(
  tenantId: string,
  categoryId: string,
  payload: { name?: string; description?: string; active?: boolean; sortOrder?: number },
): Promise<Category> {
  return authRequest<Category>(`/categories/${encodeURIComponent(categoryId)}`, {
    method: 'PATCH',
    tenantId,
    body: payload,
  });
}

export function deleteCategory(tenantId: string, categoryId: string): Promise<void> {
  return authRequest<void>(`/categories/${encodeURIComponent(categoryId)}`, {
    method: 'DELETE',
    tenantId,
  });
}

export function listProducts(tenantId: string, signal?: AbortSignal): Promise<Product[]> {
  return authRequest<Product[]>('/products', { tenantId, signal });
}

export function createProduct(
  tenantId: string,
  payload: {
    categoryId: string;
    name: string;
    description?: string;
    price: number;
    available?: boolean;
  },
): Promise<Product> {
  return authRequest<Product>('/products', {
    method: 'POST',
    tenantId,
    body: payload,
  });
}

export function updateProductAvailability(
  tenantId: string,
  productId: string,
  available: boolean,
): Promise<Product> {
  return authRequest<Product>(`/products/${encodeURIComponent(productId)}/availability`, {
    method: 'PATCH',
    tenantId,
    body: { available },
  });
}

export function deleteProduct(tenantId: string, productId: string): Promise<void> {
  return authRequest<void>(`/products/${encodeURIComponent(productId)}`, {
    method: 'DELETE',
    tenantId,
  });
}

export function addProductOption(
  tenantId: string,
  productId: string,
  payload: {
    name: string;
    required: boolean;
    minSelections: number;
    maxSelections: number;
    items: Array<{ name: string; priceDelta: number; available?: boolean }>;
  },
): Promise<ProductOption> {
  return authRequest<ProductOption>(`/products/${encodeURIComponent(productId)}/options`, {
    method: 'POST',
    tenantId,
    body: payload,
  });
}

export function listDeliveryZones(tenantId: string, signal?: AbortSignal): Promise<DeliveryZone[]> {
  return authRequest<DeliveryZone[]>('/delivery-zones', { tenantId, signal });
}

export function createDeliveryZone(
  tenantId: string,
  payload: { name: string; fee: number; active?: boolean },
): Promise<DeliveryZone> {
  return authRequest<DeliveryZone>('/delivery-zones', {
    method: 'POST',
    tenantId,
    body: payload,
  });
}

// ============================================================
// Orders
// ============================================================

export function listOrders(
  tenantId: string,
  status?: OrderStatus,
  signal?: AbortSignal,
): Promise<Order[]> {
  const query = status ? `?status=${encodeURIComponent(status)}` : '';
  return authRequest<Order[]>(`/orders${query}`, { tenantId, signal });
}

export function getOrder(tenantId: string, orderId: string, signal?: AbortSignal): Promise<Order> {
  return authRequest<Order>(`/orders/${encodeURIComponent(orderId)}`, { tenantId, signal });
}

export function updateOrderStatus(
  tenantId: string,
  orderId: string,
  status: OrderStatus,
): Promise<Order> {
  return authRequest<Order>(`/orders/${encodeURIComponent(orderId)}/status`, {
    method: 'PATCH',
    tenantId,
    body: { status },
  });
}

export function cancelOrder(tenantId: string, orderId: string, reason?: string): Promise<Order> {
  return authRequest<Order>(`/orders/${encodeURIComponent(orderId)}/cancel`, {
    method: 'POST',
    tenantId,
    body: reason ? { reason } : {},
  });
}

// ============================================================
// Conversations
// ============================================================

export function listConversations(
  tenantId: string,
  status?: ConversationStatus,
  signal?: AbortSignal,
): Promise<Conversation[]> {
  const query = status ? `?status=${encodeURIComponent(status)}` : '';
  return authRequest<Conversation[]>(`/conversations${query}`, { tenantId, signal });
}

export function listAdminConversationMessages(
  tenantId: string,
  conversationId: string,
  signal?: AbortSignal,
): Promise<ChatMessage[]> {
  return authRequest<ChatMessage[]>(
    `/conversations/${encodeURIComponent(conversationId)}/messages`,
    {
      tenantId,
      signal,
    },
  );
}

export function assignConversation(
  tenantId: string,
  conversationId: string,
): Promise<Conversation> {
  return authRequest<Conversation>(`/conversations/${encodeURIComponent(conversationId)}/assign`, {
    method: 'POST',
    tenantId,
    body: {},
  });
}

export function sendStaffMessage(
  tenantId: string,
  conversationId: string,
  content: string,
): Promise<SendMessageAck> {
  return authRequest<SendMessageAck>(
    `/conversations/${encodeURIComponent(conversationId)}/messages`,
    {
      method: 'POST',
      tenantId,
      body: { content },
    },
  );
}

export function updateConversationStatus(
  tenantId: string,
  conversationId: string,
  status: ConversationStatus,
): Promise<Conversation> {
  return authRequest<Conversation>(`/conversations/${encodeURIComponent(conversationId)}/status`, {
    method: 'PATCH',
    tenantId,
    body: { status },
  });
}

// ============================================================
// AI Configuration & Usage
// ============================================================

export function getAiConfiguration(
  tenantId: string,
  signal?: AbortSignal,
): Promise<AiConfiguration> {
  return authRequest<AiConfiguration>('/ai/configuration', { tenantId, signal });
}

export function updateAiConfiguration(
  tenantId: string,
  payload: {
    provider?: string;
    model?: string;
    enabled?: boolean;
    maxTokens?: number;
    dailyTokenBudget?: number;
    systemPrompt?: string;
  },
): Promise<AiConfiguration> {
  return authRequest<AiConfiguration>('/ai/configuration', {
    method: 'PATCH',
    tenantId,
    body: payload,
  });
}

export function getAiUsage(tenantId: string, signal?: AbortSignal): Promise<AiUsage> {
  return authRequest<AiUsage>('/ai/usage', { tenantId, signal });
}

export function listAiTools(tenantId: string, signal?: AbortSignal): Promise<AiToolDefinition[]> {
  return authRequest<AiToolDefinition[]>('/ai/tools', { tenantId, signal });
}

// ============================================================
// Notifications
// ============================================================

export function listNotifications(
  tenantId: string,
  status?: NotificationStatus,
  signal?: AbortSignal,
): Promise<NotificationItem[]> {
  const query = status ? `?status=${encodeURIComponent(status)}` : '';
  return authRequest<NotificationItem[]>(`/notifications${query}`, { tenantId, signal });
}

export function getNotification(
  tenantId: string,
  notificationId: string,
  signal?: AbortSignal,
): Promise<NotificationItem> {
  return authRequest<NotificationItem>(`/notifications/${encodeURIComponent(notificationId)}`, {
    tenantId,
    signal,
  });
}

export function markNotificationAsRead(
  tenantId: string,
  notificationId: string,
): Promise<NotificationItem> {
  return authRequest<NotificationItem>(
    `/notifications/${encodeURIComponent(notificationId)}/read`,
    {
      method: 'PATCH',
      tenantId,
    },
  );
}

export function listNotificationTemplates(
  tenantId: string,
  signal?: AbortSignal,
): Promise<NotificationTemplate[]> {
  return authRequest<NotificationTemplate[]>('/notification-templates', { tenantId, signal });
}
