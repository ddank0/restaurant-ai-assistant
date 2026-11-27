import { useEffect, useRef, useState } from 'react';
import { Client } from '@stomp/stompjs';
import type { ConversationRealtimeEvent } from '@restaurant-ai/contracts';
import { CONVERSATION_WS_URL } from '../services/chatApi';

export type SocketConnectionState = 'disconnected' | 'connecting' | 'connected' | 'error';

interface UseConversationSocketOptions {
  conversationId: string | null;
  sessionToken: string | null;
  onEvent: (event: ConversationRealtimeEvent) => void;
}

export function useConversationSocket({
  conversationId,
  sessionToken,
  onEvent,
}: UseConversationSocketOptions): SocketConnectionState {
  const [connectionState, setConnectionState] = useState<SocketConnectionState>('disconnected');
  const onEventRef = useRef(onEvent);

  useEffect(() => {
    onEventRef.current = onEvent;
  }, [onEvent]);

  useEffect(() => {
    if (!conversationId || !sessionToken) {
      setConnectionState('disconnected');
      return;
    }

    setConnectionState('connecting');

    const client = new Client({
      brokerURL: CONVERSATION_WS_URL,
      connectHeaders: {
        'X-Conversation-Token': sessionToken,
      },
      reconnectDelay: 3000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        setConnectionState('connected');
        client.subscribe(
          `/topic/conversations/${conversationId}`,
          (frame) => {
            try {
              const parsed = JSON.parse(frame.body) as ConversationRealtimeEvent;
              onEventRef.current(parsed);
            } catch {
              // Ignora frame malformado sem interromper a assinatura
            }
          },
          {
            'X-Conversation-Token': sessionToken,
          },
        );
      },
      onStompError: () => {
        setConnectionState('error');
      },
      onWebSocketClose: () => {
        setConnectionState((prev) => (prev === 'error' ? 'error' : 'connecting'));
      },
      onWebSocketError: () => {
        setConnectionState('error');
      },
    });

    client.activate();

    return () => {
      void client.deactivate();
      setConnectionState('disconnected');
    };
  }, [conversationId, sessionToken]);

  return connectionState;
}
