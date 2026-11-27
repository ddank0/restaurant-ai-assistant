import {
  CONVERSATION_TOKEN_HEADER,
  type ApiErrorResponse,
  type ChatMessage,
  type Conversation,
  type HealthCheckResponse,
  type PublicCatalog,
  type PublicRestaurant,
  type SendMessageAck,
} from '@restaurant-ai/contracts';

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:3000/api/v1';
export const CONVERSATION_WS_URL =
  import.meta.env.VITE_CONVERSATION_WS_URL ?? 'ws://localhost:3004/ws';

export class ApiClientError extends Error {
  readonly statusCode: number;
  readonly code: string;

  constructor(statusCode: number, code: string, message: string) {
    super(message);
    this.name = 'ApiClientError';
    this.statusCode = statusCode;
    this.code = code;
  }
}

async function parseResponse<T>(res: Response): Promise<T> {
  if (!res.ok) {
    let errorBody: Partial<ApiErrorResponse> | null = null;
    try {
      errorBody = (await res.json()) as Partial<ApiErrorResponse>;
    } catch {
      // Resposta sem JSON estruturado
    }
    throw new ApiClientError(
      res.status,
      errorBody?.code ?? `HTTP_${res.status}`,
      errorBody?.message ?? `Falha na requisicao (HTTP ${res.status})`,
    );
  }
  return (await res.json()) as T;
}

export async function fetchPublicRestaurantBySlug(
  slug: string,
  signal?: AbortSignal,
): Promise<PublicRestaurant> {
  const normalized = slug.trim().toLowerCase();
  const res = await fetch(`${API_BASE_URL}/public/restaurants/${encodeURIComponent(normalized)}`, {
    signal,
  });
  return parseResponse<PublicRestaurant>(res);
}

export async function fetchPublicCatalog(
  restaurantId: string,
  signal?: AbortSignal,
): Promise<PublicCatalog> {
  const res = await fetch(
    `${API_BASE_URL}/restaurants/${encodeURIComponent(restaurantId)}/catalog`,
    {
      signal,
    },
  );
  return parseResponse<PublicCatalog>(res);
}

export interface StartConversationPayload {
  restaurantSlug: string;
  name?: string;
  phone?: string;
}

export async function createWebConversation(
  payload: StartConversationPayload,
): Promise<Conversation> {
  const res = await fetch(`${API_BASE_URL}/conversations`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({
      restaurantSlug: payload.restaurantSlug.trim().toLowerCase(),
      channel: 'WEB',
      customer: {
        name: payload.name?.trim() || undefined,
        phone: payload.phone?.trim() || undefined,
      },
    }),
  });
  return parseResponse<Conversation>(res);
}

export async function fetchConversation(
  conversationId: string,
  sessionToken: string,
  signal?: AbortSignal,
): Promise<Conversation> {
  const res = await fetch(`${API_BASE_URL}/conversations/${encodeURIComponent(conversationId)}`, {
    headers: {
      [CONVERSATION_TOKEN_HEADER]: sessionToken,
    },
    signal,
  });
  return parseResponse<Conversation>(res);
}

export async function fetchConversationMessages(
  conversationId: string,
  sessionToken: string,
  signal?: AbortSignal,
): Promise<ChatMessage[]> {
  const res = await fetch(
    `${API_BASE_URL}/conversations/${encodeURIComponent(conversationId)}/messages`,
    {
      headers: {
        [CONVERSATION_TOKEN_HEADER]: sessionToken,
      },
      signal,
    },
  );
  return parseResponse<ChatMessage[]>(res);
}

export async function sendCustomerMessage(
  conversationId: string,
  sessionToken: string,
  content: string,
): Promise<SendMessageAck> {
  const res = await fetch(
    `${API_BASE_URL}/conversations/${encodeURIComponent(conversationId)}/messages`,
    {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        [CONVERSATION_TOKEN_HEADER]: sessionToken,
      },
      body: JSON.stringify({ content }),
    },
  );
  return parseResponse<SendMessageAck>(res);
}

export async function requestHumanHandoff(
  conversationId: string,
  sessionToken: string,
  reason?: string,
): Promise<Conversation> {
  const res = await fetch(
    `${API_BASE_URL}/conversations/${encodeURIComponent(conversationId)}/handoff`,
    {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        [CONVERSATION_TOKEN_HEADER]: sessionToken,
      },
      body: JSON.stringify(reason ? { reason } : {}),
    },
  );
  return parseResponse<Conversation>(res);
}

export async function fetchGatewayHealth(signal?: AbortSignal): Promise<HealthCheckResponse> {
  const res = await fetch(`${API_BASE_URL}/health/services`, { signal });
  return parseResponse<HealthCheckResponse>(res);
}
