import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import type {
  ChatMessage,
  Conversation,
  ConversationRealtimeEvent,
  ConversationStatus,
  PublicCatalog,
  PublicRestaurant,
} from '@restaurant-ai/contracts';
import { AdminDashboard } from './admin/AdminDashboard';
import { CatalogSidebar } from './components/CatalogSidebar';
import { HealthStatusFooter } from './components/HealthStatusFooter';
import { useConversationSocket } from './hooks/useConversationSocket';
import {
  ApiClientError,
  createWebConversation,
  fetchConversation,
  fetchConversationMessages,
  fetchPublicCatalog,
  fetchPublicRestaurantBySlug,
  requestHumanHandoff,
  sendCustomerMessage,
} from './services/chatApi';

interface StoredSession {
  conversationId: string;
  sessionToken: string;
}

const SESSION_STORAGE_PREFIX = 'restaurant-ai:chat:';

function readStoredSession(slug: string): StoredSession | null {
  try {
    const raw = window.sessionStorage.getItem(`${SESSION_STORAGE_PREFIX}${slug.toLowerCase()}`);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<StoredSession>;
    if (parsed.conversationId && parsed.sessionToken) {
      return {
        conversationId: parsed.conversationId,
        sessionToken: parsed.sessionToken,
      };
    }
    return null;
  } catch {
    return null;
  }
}

function writeStoredSession(slug: string, session: StoredSession): void {
  try {
    window.sessionStorage.setItem(
      `${SESSION_STORAGE_PREFIX}${slug.toLowerCase()}`,
      JSON.stringify(session),
    );
  } catch {
    // Ignora falha de armazenamento privado
  }
}

function clearStoredSession(slug: string): void {
  try {
    window.sessionStorage.removeItem(`${SESSION_STORAGE_PREFIX}${slug.toLowerCase()}`);
  } catch {
    // Ignora falha de armazenamento privado
  }
}

function getInitialSlugFromUrl(): string {
  const params = new URLSearchParams(window.location.search);
  return params.get('restaurant')?.trim().toLowerCase() ?? '';
}

type AppView = 'chat' | 'admin';

function resolveViewFromPathname(pathname: string): AppView {
  return pathname.startsWith('/admin') ? 'admin' : 'chat';
}

function formatConversationStatus(status: ConversationStatus): {
  label: string;
  badgeClass: string;
} {
  switch (status) {
    case 'AI_ACTIVE':
    case 'OPEN':
      return {
        label: 'IA em atendimento',
        badgeClass: 'border-indigo-500/40 bg-indigo-500/15 text-indigo-200',
      };
    case 'WAITING_HUMAN':
      return {
        label: 'Aguardando atendente',
        badgeClass: 'border-amber-500/40 bg-amber-500/15 text-amber-200',
      };
    case 'HUMAN_ACTIVE':
      return {
        label: 'Atendente conectado',
        badgeClass: 'border-sky-500/40 bg-sky-500/15 text-sky-200',
      };
    case 'CLOSED':
      return {
        label: 'Conversa encerrada',
        badgeClass: 'border-slate-600 bg-slate-800 text-slate-300',
      };
  }
}

function formatTime(iso: string): string {
  try {
    return new Date(iso).toLocaleTimeString('pt-BR', {
      hour: '2-digit',
      minute: '2-digit',
    });
  } catch {
    return '';
  }
}

export function App() {
  const [view, setView] = useState<AppView>(() =>
    resolveViewFromPathname(window.location.pathname),
  );
  const [slugInput, setSlugInput] = useState<string>(() => getInitialSlugFromUrl());
  const [activeSlug, setActiveSlug] = useState<string>(() => getInitialSlugFromUrl());

  useEffect(() => {
    const onPopState = () => {
      setView(resolveViewFromPathname(window.location.pathname));
    };
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, []);

  const navigateToView = useCallback((nextView: AppView) => {
    const nextPath = nextView === 'admin' ? '/admin' : '/';
    if (window.location.pathname !== nextPath) {
      window.history.pushState({}, '', nextPath);
    }
    setView(nextView);
  }, []);

  const [restaurant, setRestaurant] = useState<PublicRestaurant | null>(null);
  const [catalog, setCatalog] = useState<PublicCatalog | null>(null);
  const [loadingRestaurant, setLoadingRestaurant] = useState<boolean>(false);
  const [restaurantError, setRestaurantError] = useState<string | null>(null);

  const [customerName, setCustomerName] = useState<string>('');
  const [customerPhone, setCustomerPhone] = useState<string>('');

  const [conversation, setConversation] = useState<Conversation | null>(null);
  const [sessionToken, setSessionToken] = useState<string | null>(null);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [startingChat, setStartingChat] = useState<boolean>(false);

  const [draftMessage, setDraftMessage] = useState<string>('');
  const [sendingMessage, setSendingMessage] = useState<boolean>(false);
  const [waitingAiReply, setWaitingAiReply] = useState<boolean>(false);
  const [requestingHandoff, setRequestingHandoff] = useState<boolean>(false);
  const [chatError, setChatError] = useState<string | null>(null);

  const messagesEndRef = useRef<HTMLDivElement | null>(null);

  const appendUniqueMessage = useCallback((incoming: ChatMessage) => {
    setMessages((prev) => {
      if (prev.some((m) => m.id === incoming.id)) {
        return prev;
      }
      return [...prev, incoming];
    });
  }, []);

  const handleRealtimeEvent = useCallback(
    (event: ConversationRealtimeEvent) => {
      setConversation((prev) =>
        prev
          ? {
              ...prev,
              status: event.status,
              assignedUserId: event.assignedUserId ?? null,
            }
          : prev,
      );

      if (event.type === 'MESSAGE_CREATED' && event.message) {
        appendUniqueMessage(event.message);
        if (event.message.sender === 'AI' || event.message.sender === 'STAFF') {
          setWaitingAiReply(false);
        }
      }

      if (event.status !== 'AI_ACTIVE') {
        setWaitingAiReply(false);
      }
    },
    [appendUniqueMessage],
  );

  const socketState = useConversationSocket({
    conversationId: conversation?.id ?? null,
    sessionToken,
    onEvent: handleRealtimeEvent,
  });

  // Carrega restaurante publico, catalogo e retoma sessao salva no navegador se existir
  useEffect(() => {
    if (!activeSlug) {
      setRestaurant(null);
      setCatalog(null);
      setConversation(null);
      setSessionToken(null);
      setMessages([]);
      return;
    }

    const controller = new AbortController();
    setLoadingRestaurant(true);
    setRestaurantError(null);
    setChatError(null);

    (async () => {
      try {
        const resolved = await fetchPublicRestaurantBySlug(activeSlug, controller.signal);
        setRestaurant(resolved);

        const catalogData = await fetchPublicCatalog(resolved.id, controller.signal).catch(
          () => null,
        );
        setCatalog(catalogData);

        const saved = readStoredSession(resolved.slug);
        if (saved) {
          try {
            const [resumedConv, history] = await Promise.all([
              fetchConversation(saved.conversationId, saved.sessionToken, controller.signal),
              fetchConversationMessages(
                saved.conversationId,
                saved.sessionToken,
                controller.signal,
              ),
            ]);
            setConversation(resumedConv);
            setSessionToken(saved.sessionToken);
            setMessages(history);
          } catch {
            clearStoredSession(resolved.slug);
            setConversation(null);
            setSessionToken(null);
            setMessages([]);
          }
        } else {
          setConversation(null);
          setSessionToken(null);
          setMessages([]);
        }
      } catch (err: unknown) {
        if (err instanceof Error && err.name === 'AbortError') return;
        setRestaurant(null);
        setCatalog(null);
        setConversation(null);
        setSessionToken(null);
        setMessages([]);
        if (err instanceof ApiClientError && err.statusCode === 404) {
          setRestaurantError(
            `Restaurante "${activeSlug}" nao encontrado ou indisponivel no momento.`,
          );
        } else {
          setRestaurantError(
            err instanceof Error
              ? err.message
              : 'Nao foi possivel carregar os dados do restaurante.',
          );
        }
      } finally {
        setLoadingRestaurant(false);
      }
    })();

    return () => controller.abort();
  }, [activeSlug]);

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, waitingAiReply]);

  const handleLoadSlug = (event: FormEvent) => {
    event.preventDefault();
    const cleaned = slugInput.trim().toLowerCase();
    if (!cleaned) return;

    const url = new URL(window.location.href);
    url.searchParams.set('restaurant', cleaned);
    window.history.replaceState({}, '', url.toString());
    setActiveSlug(cleaned);
  };

  const handleStartConversation = async (event: FormEvent) => {
    event.preventDefault();
    if (!restaurant) return;

    setStartingChat(true);
    setChatError(null);
    try {
      const created = await createWebConversation({
        restaurantSlug: restaurant.slug,
        name: customerName,
        phone: customerPhone,
      });

      const token = created.sessionToken ?? '';
      writeStoredSession(restaurant.slug, {
        conversationId: created.id,
        sessionToken: token,
      });

      const initialMessages = await fetchConversationMessages(created.id, token);
      setConversation(created);
      setSessionToken(token);
      setMessages(initialMessages);
    } catch (err: unknown) {
      setChatError(
        err instanceof Error ? err.message : 'Nao foi possivel iniciar o atendimento agora.',
      );
    } finally {
      setStartingChat(false);
    }
  };

  const handleResetConversation = () => {
    if (restaurant) {
      clearStoredSession(restaurant.slug);
    }
    setConversation(null);
    setSessionToken(null);
    setMessages([]);
    setWaitingAiReply(false);
    setChatError(null);
  };

  const handleSendMessage = async (event: FormEvent) => {
    event.preventDefault();
    if (!conversation || !sessionToken || !draftMessage.trim() || sendingMessage) return;

    const content = draftMessage.trim();
    setDraftMessage('');
    setSendingMessage(true);
    setChatError(null);

    try {
      const ack = await sendCustomerMessage(conversation.id, sessionToken, content);
      appendUniqueMessage({
        id: ack.messageId,
        conversationId: ack.conversationId,
        sender: ack.sender,
        content: ack.content,
        createdAt: ack.createdAt,
      });
      if (ack.status === 'PROCESSING') {
        setWaitingAiReply(true);
      }
    } catch (err: unknown) {
      setDraftMessage(content);
      setChatError(err instanceof Error ? err.message : 'Falha ao enviar mensagem.');
    } finally {
      setSendingMessage(false);
    }
  };

  const handleRequestHandoff = async () => {
    if (!conversation || !sessionToken || requestingHandoff) return;

    setRequestingHandoff(true);
    setChatError(null);
    try {
      const updated = await requestHumanHandoff(
        conversation.id,
        sessionToken,
        'Solicitado pelo cliente no Web Chat',
      );
      setConversation(updated);
      setWaitingAiReply(false);
      const refreshedMessages = await fetchConversationMessages(conversation.id, sessionToken);
      setMessages(refreshedMessages);
    } catch (err: unknown) {
      setChatError(
        err instanceof Error ? err.message : 'Nao foi possivel solicitar um atendente agora.',
      );
    } finally {
      setRequestingHandoff(false);
    }
  };

  const handleQuickAskProduct = (productName: string) => {
    setDraftMessage(`Gostaria de saber mais sobre ${productName} e pedir este item.`);
  };

  const statusMeta = useMemo(
    () => (conversation ? formatConversationStatus(conversation.status) : null),
    [conversation],
  );

  return (
    <div className="mx-auto flex min-h-screen max-w-6xl flex-col px-4 py-6 sm:px-6 lg:px-8">
      <header className="mb-6 flex flex-col justify-between gap-4 border-b border-slate-800 pb-5 sm:flex-row sm:items-center">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-block rounded-full border border-emerald-500/30 bg-emerald-500/10 px-3 py-0.5 text-xs font-medium text-emerald-300">
              {view === 'admin' ? 'Painel Administrativo' : 'Atendimento Online - Web Chat'}
            </span>
            <div className="inline-flex rounded-xl border border-slate-800 bg-slate-900 p-0.5">
              <button
                type="button"
                onClick={() => navigateToView('chat')}
                className={`rounded-lg px-3 py-1 text-xs font-semibold transition ${
                  view === 'chat'
                    ? 'bg-emerald-500 text-slate-950'
                    : 'text-slate-300 hover:text-white'
                }`}
              >
                Web Chat
              </button>
              <button
                type="button"
                onClick={() => navigateToView('admin')}
                className={`rounded-lg px-3 py-1 text-xs font-semibold transition ${
                  view === 'admin' ? 'bg-indigo-500 text-white' : 'text-slate-300 hover:text-white'
                }`}
              >
                Painel Admin
              </button>
            </div>
          </div>
          <h1 className="mt-1.5 text-2xl font-bold tracking-tight text-white sm:text-3xl">
            Restaurant AI Assistant
          </h1>
          <p className="text-sm text-slate-400">
            {view === 'admin'
              ? 'Gestao completa de cardapio, pedidos, conversas, assistente de IA e notificacoes.'
              : 'Converse sem precisar criar conta, consulte o cardapio e acompanhe seu pedido em tempo real.'}
          </p>
        </div>

        {view === 'chat' && (
          <form onSubmit={handleLoadSlug} className="flex w-full gap-2 sm:w-auto">
            <input
              type="text"
              value={slugInput}
              onChange={(e) => setSlugInput(e.target.value)}
              placeholder="Slug do restaurante (ex: pizzaria-demo)"
              aria-label="Slug do restaurante"
              className="w-full rounded-xl border border-slate-700 bg-slate-900 px-3.5 py-2 text-sm text-white placeholder-slate-500 focus:border-emerald-500 focus:outline-none sm:w-64"
            />
            <button
              type="submit"
              disabled={loadingRestaurant || !slugInput.trim()}
              className="shrink-0 rounded-xl bg-emerald-500 px-4 py-2 text-sm font-semibold text-slate-950 transition hover:bg-emerald-400 disabled:cursor-not-allowed disabled:opacity-50"
            >
              {loadingRestaurant ? 'Abrindo...' : 'Acessar'}
            </button>
          </form>
        )}
      </header>

      {view === 'admin' ? (
        <AdminDashboard />
      ) : (
        <>
          {restaurantError && (
            <div className="mb-6 rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">
              {restaurantError}
            </div>
          )}

          <main className="grid flex-1 gap-6 lg:grid-cols-12">
            <div className="lg:col-span-5">
              <CatalogSidebar
                restaurant={restaurant}
                catalog={catalog}
                loading={loadingRestaurant}
                canQuickAsk={Boolean(conversation && conversation.status !== 'CLOSED')}
                onQuickAsk={handleQuickAskProduct}
              />
            </div>

            <section className="flex min-h-[540px] flex-col rounded-2xl border border-slate-800 bg-slate-900/70 lg:col-span-7">
              {!restaurant && (
                <div className="flex flex-1 flex-col items-center justify-center p-8 text-center">
                  <div className="rounded-2xl border border-slate-800 bg-slate-950/70 p-6">
                    <h2 className="text-lg font-semibold text-white">Selecione um restaurante</h2>
                    <p className="mt-2 max-w-md text-sm text-slate-400">
                      Digite o slug do restaurante no topo da pagina ou acesse via link direto{' '}
                      <code className="rounded bg-slate-800 px-1.5 py-0.5 text-emerald-300">
                        ?restaurant=seu-restaurante
                      </code>{' '}
                      para iniciar sua conversa.
                    </p>
                  </div>
                </div>
              )}

              {restaurant && !conversation && (
                <div className="flex flex-1 flex-col justify-center p-6 sm:p-10">
                  <div className="mx-auto w-full max-w-md space-y-5">
                    <div>
                      <h2 className="text-xl font-semibold text-white">
                        Iniciar conversa com {restaurant.name}
                      </h2>
                      <p className="mt-1 text-sm text-slate-400">
                        Nenhum cadastro ou senha e necessario. Preencha seus dados opcionais abaixo
                        apenas para facilitar a identificacao do seu pedido.
                      </p>
                    </div>

                    {chatError && (
                      <div className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-3 text-sm text-rose-200">
                        {chatError}
                      </div>
                    )}

                    <form onSubmit={handleStartConversation} className="space-y-4">
                      <div>
                        <label
                          htmlFor="customer-name"
                          className="block text-xs font-medium text-slate-300"
                        >
                          Seu nome (opcional)
                        </label>
                        <input
                          id="customer-name"
                          type="text"
                          maxLength={150}
                          value={customerName}
                          onChange={(e) => setCustomerName(e.target.value)}
                          placeholder="Ex: Gabriel"
                          className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-white placeholder-slate-500 focus:border-emerald-500 focus:outline-none"
                        />
                      </div>

                      <div>
                        <label
                          htmlFor="customer-phone"
                          className="block text-xs font-medium text-slate-300"
                        >
                          WhatsApp / Telefone (opcional)
                        </label>
                        <input
                          id="customer-phone"
                          type="tel"
                          maxLength={30}
                          value={customerPhone}
                          onChange={(e) => setCustomerPhone(e.target.value)}
                          placeholder="Ex: (11) 99999-0000"
                          className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-white placeholder-slate-500 focus:border-emerald-500 focus:outline-none"
                        />
                      </div>

                      <button
                        type="submit"
                        disabled={startingChat}
                        className="w-full rounded-xl bg-emerald-500 px-4 py-3 text-sm font-semibold text-slate-950 transition hover:bg-emerald-400 disabled:cursor-not-allowed disabled:opacity-50"
                      >
                        {startingChat ? 'Iniciando atendimento...' : 'Comecar atendimento agora'}
                      </button>
                    </form>
                  </div>
                </div>
              )}

              {restaurant && conversation && statusMeta && (
                <>
                  <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-800 px-5 py-3.5">
                    <div className="flex flex-wrap items-center gap-2.5">
                      <span
                        className={`rounded-full border px-2.5 py-0.5 text-xs font-medium ${statusMeta.badgeClass}`}
                      >
                        {statusMeta.label}
                      </span>

                      <span className="flex items-center gap-1.5 text-xs text-slate-400">
                        <span
                          className={`inline-block h-2 w-2 rounded-full ${
                            socketState === 'connected'
                              ? 'bg-emerald-400'
                              : socketState === 'connecting'
                                ? 'bg-amber-400'
                                : 'bg-rose-400'
                          }`}
                        />
                        {socketState === 'connected'
                          ? 'Tempo real ativo'
                          : socketState === 'connecting'
                            ? 'Conectando tempo real...'
                            : 'Tempo real desconectado'}
                      </span>
                    </div>

                    <div className="flex items-center gap-2">
                      {(conversation.status === 'AI_ACTIVE' || conversation.status === 'OPEN') && (
                        <button
                          type="button"
                          onClick={handleRequestHandoff}
                          disabled={requestingHandoff}
                          className="rounded-lg border border-amber-500/40 bg-amber-500/10 px-3 py-1.5 text-xs font-medium text-amber-200 transition hover:bg-amber-500/20 disabled:opacity-50"
                        >
                          {requestingHandoff ? 'Solicitando...' : 'Falar com atendente'}
                        </button>
                      )}

                      <button
                        type="button"
                        onClick={handleResetConversation}
                        className="rounded-lg border border-slate-700 bg-slate-800/80 px-3 py-1.5 text-xs font-medium text-slate-300 transition hover:bg-slate-800 hover:text-white"
                      >
                        Nova conversa
                      </button>
                    </div>
                  </div>

                  <div className="flex-1 space-y-3 overflow-y-auto p-5">
                    {messages.map((msg) => {
                      if (msg.sender === 'SYSTEM') {
                        return (
                          <div key={msg.id} className="flex justify-center">
                            <div className="max-w-lg rounded-xl border border-slate-700/80 bg-slate-800/70 px-4 py-2 text-center text-xs text-slate-200">
                              {msg.content}
                            </div>
                          </div>
                        );
                      }

                      const isCustomer = msg.sender === 'CUSTOMER';
                      const isAi = msg.sender === 'AI';

                      return (
                        <div
                          key={msg.id}
                          className={`flex ${isCustomer ? 'justify-end' : 'justify-start'}`}
                        >
                          <div
                            className={`max-w-[82%] rounded-2xl px-4 py-2.5 text-sm shadow-sm ${
                              isCustomer
                                ? 'bg-emerald-500 text-slate-950'
                                : isAi
                                  ? 'border border-indigo-500/30 bg-slate-950/90 text-slate-100'
                                  : 'border border-sky-500/30 bg-sky-950/50 text-slate-100'
                            }`}
                          >
                            <div className="mb-1 flex items-center justify-between gap-3 text-[11px]">
                              <span
                                className={`font-semibold ${
                                  isCustomer
                                    ? 'text-slate-900'
                                    : isAi
                                      ? 'text-indigo-300'
                                      : 'text-sky-300'
                                }`}
                              >
                                {isCustomer
                                  ? conversation.customer.name || 'Voce'
                                  : isAi
                                    ? 'Assistente IA'
                                    : 'Atendente do Restaurante'}
                              </span>
                              <span className={isCustomer ? 'text-slate-800' : 'text-slate-400'}>
                                {formatTime(msg.createdAt)}
                              </span>
                            </div>
                            <p className="whitespace-pre-wrap leading-relaxed">{msg.content}</p>
                          </div>
                        </div>
                      );
                    })}

                    {waitingAiReply && conversation.status === 'AI_ACTIVE' && (
                      <div className="flex justify-start">
                        <div className="rounded-2xl border border-indigo-500/20 bg-slate-950/70 px-4 py-2 text-xs text-indigo-300">
                          Assistente IA esta processando sua mensagem...
                        </div>
                      </div>
                    )}

                    <div ref={messagesEndRef} />
                  </div>

                  {chatError && (
                    <div className="mx-5 mb-2 rounded-lg border border-rose-500/30 bg-rose-500/10 px-3 py-2 text-xs text-rose-200">
                      {chatError}
                    </div>
                  )}

                  <form
                    onSubmit={handleSendMessage}
                    className="border-t border-slate-800 bg-slate-950/50 p-4"
                  >
                    {conversation.status === 'CLOSED' ? (
                      <p className="text-center text-xs text-slate-400">
                        Esta conversa foi encerrada. Clique em &quot;Nova conversa&quot; caso
                        precise de um novo atendimento.
                      </p>
                    ) : (
                      <div className="flex gap-2">
                        <input
                          type="text"
                          value={draftMessage}
                          onChange={(e) => setDraftMessage(e.target.value)}
                          placeholder="Digite sua mensagem ou pedido..."
                          aria-label="Mensagem"
                          className="flex-1 rounded-xl border border-slate-700 bg-slate-900 px-4 py-2.5 text-sm text-white placeholder-slate-500 focus:border-emerald-500 focus:outline-none"
                        />
                        <button
                          type="submit"
                          disabled={sendingMessage || !draftMessage.trim()}
                          className="rounded-xl bg-emerald-500 px-5 py-2.5 text-sm font-semibold text-slate-950 transition hover:bg-emerald-400 disabled:cursor-not-allowed disabled:opacity-50"
                        >
                          {sendingMessage ? 'Enviando...' : 'Enviar'}
                        </button>
                      </div>
                    )}
                  </form>
                </>
              )}
            </section>
          </main>
        </>
      )}

      <HealthStatusFooter />
    </div>
  );
}
