import { useEffect, useState } from 'react';
import type { AiUsage, Conversation, NotificationItem, Order } from '@restaurant-ai/contracts';
import { getAiUsage, listConversations, listNotifications, listOrders } from '../api/adminApi';

interface OverviewTabProps {
  tenantId: string;
  restaurantName: string;
  restaurantSlug: string;
  onNavigateTab: (tab: 'orders' | 'conversations' | 'ai' | 'notifications') => void;
}

const ACTIVE_ORDER_STATUSES = new Set([
  'PENDING_CONFIRMATION',
  'PLACED',
  'ACCEPTED',
  'PREPARING',
  'READY',
  'OUT_FOR_DELIVERY',
]);

export function OverviewTab({
  tenantId,
  restaurantName,
  restaurantSlug,
  onNavigateTab,
}: OverviewTabProps) {
  const [orders, setOrders] = useState<Order[]>([]);
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [notifications, setNotifications] = useState<NotificationItem[]>([]);
  const [aiUsage, setAiUsage] = useState<AiUsage | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError(null);

    Promise.all([
      listOrders(tenantId, undefined, controller.signal).catch(() => [] as Order[]),
      listConversations(tenantId, undefined, controller.signal).catch(() => [] as Conversation[]),
      listNotifications(tenantId, 'UNREAD', controller.signal).catch(
        () => [] as NotificationItem[],
      ),
      getAiUsage(tenantId, controller.signal).catch(() => null),
    ])
      .then(([ordersData, conversationsData, unreadNotifications, usageData]) => {
        setOrders(ordersData);
        setConversations(conversationsData);
        setNotifications(unreadNotifications);
        setAiUsage(usageData);
      })
      .catch((err: unknown) => {
        if (err instanceof Error && err.name === 'AbortError') return;
        setError(err instanceof Error ? err.message : 'Falha ao carregar indicadores.');
      })
      .finally(() => setLoading(false));

    return () => controller.abort();
  }, [tenantId]);

  const activeOrdersCount = orders.filter((order) =>
    ACTIVE_ORDER_STATUSES.has(order.status),
  ).length;
  const waitingHumanCount = conversations.filter((c) => c.status === 'WAITING_HUMAN').length;
  const totalTokens = aiUsage ? aiUsage.totalInputTokens + aiUsage.totalOutputTokens : 0;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-semibold text-white">Resumo Operacional</h2>
          <p className="text-sm text-slate-400">
            Indicadores em tempo real de <span className="text-slate-200">{restaurantName}</span> (
            <code className="text-emerald-300">?restaurant={restaurantSlug}</code>).
          </p>
        </div>
      </div>

      {error && (
        <div className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">
          {error}
        </div>
      )}

      {loading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
          {[1, 2, 3, 4, 5].map((item) => (
            <div
              key={item}
              className="h-28 animate-pulse rounded-2xl border border-slate-800 bg-slate-900/60"
            />
          ))}
        </div>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
          <button
            type="button"
            onClick={() => onNavigateTab('orders')}
            className="rounded-2xl border border-slate-800 bg-slate-900/70 p-4 text-left transition hover:border-slate-700"
          >
            <p className="text-xs font-medium text-slate-400">Total de pedidos</p>
            <p className="mt-2 text-3xl font-bold text-white">{orders.length}</p>
            <p className="mt-1 text-xs text-slate-500">Historico completo</p>
          </button>

          <button
            type="button"
            onClick={() => onNavigateTab('orders')}
            className="rounded-2xl border border-emerald-500/30 bg-emerald-500/5 p-4 text-left transition hover:border-emerald-500/50"
          >
            <p className="text-xs font-medium text-emerald-300">Pedidos ativos</p>
            <p className="mt-2 text-3xl font-bold text-white">{activeOrdersCount}</p>
            <p className="mt-1 text-xs text-slate-400">Em fila ou preparo</p>
          </button>

          <button
            type="button"
            onClick={() => onNavigateTab('conversations')}
            className="rounded-2xl border border-amber-500/30 bg-amber-500/5 p-4 text-left transition hover:border-amber-500/50"
          >
            <p className="text-xs font-medium text-amber-300">Aguardando humano</p>
            <p className="mt-2 text-3xl font-bold text-white">{waitingHumanCount}</p>
            <p className="mt-1 text-xs text-slate-400">Conversas em handoff</p>
          </button>

          <button
            type="button"
            onClick={() => onNavigateTab('notifications')}
            className="rounded-2xl border border-sky-500/30 bg-sky-500/5 p-4 text-left transition hover:border-sky-500/50"
          >
            <p className="text-xs font-medium text-sky-300">Notificacoes nao lidas</p>
            <p className="mt-2 text-3xl font-bold text-white">{notifications.length}</p>
            <p className="mt-1 text-xs text-slate-400">Alertas pendentes</p>
          </button>

          <button
            type="button"
            onClick={() => onNavigateTab('ai')}
            className="rounded-2xl border border-indigo-500/30 bg-indigo-500/5 p-4 text-left transition hover:border-indigo-500/50"
          >
            <p className="text-xs font-medium text-indigo-300">Tokens IA consumidos</p>
            <p className="mt-2 text-3xl font-bold text-white">
              {totalTokens.toLocaleString('pt-BR')}
            </p>
            <p className="mt-1 text-xs text-slate-400">
              Hoje: {(aiUsage?.tokensUsedToday ?? 0).toLocaleString('pt-BR')} /{' '}
              {(aiUsage?.dailyTokenBudget ?? 0).toLocaleString('pt-BR')}
            </p>
          </button>
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-2">
        <div className="rounded-2xl border border-slate-800 bg-slate-900/70 p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="text-sm font-semibold text-white">Pedidos recentes</h3>
            <button
              type="button"
              onClick={() => onNavigateTab('orders')}
              className="text-xs font-medium text-emerald-400 hover:text-emerald-300"
            >
              Ver todos
            </button>
          </div>
          {orders.length === 0 ? (
            <p className="text-sm text-slate-400">Nenhum pedido registrado ainda.</p>
          ) : (
            <ul className="space-y-2">
              {orders.slice(0, 5).map((order) => (
                <li
                  key={order.id}
                  className="flex items-center justify-between rounded-xl border border-slate-800 bg-slate-950/60 px-3.5 py-2.5 text-sm"
                >
                  <div>
                    <span className="font-semibold text-white">Pedido #{order.orderNumber}</span>
                    <span className="ml-2 text-xs text-slate-400">{order.status}</span>
                  </div>
                  <span className="font-medium text-emerald-300">
                    R$ {Number(order.total).toFixed(2)}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="rounded-2xl border border-slate-800 bg-slate-900/70 p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="text-sm font-semibold text-white">Ultimas notificacoes nao lidas</h3>
            <button
              type="button"
              onClick={() => onNavigateTab('notifications')}
              className="text-xs font-medium text-sky-400 hover:text-sky-300"
            >
              Ver todas
            </button>
          </div>
          {notifications.length === 0 ? (
            <p className="text-sm text-slate-400">Nenhuma notificacao pendente.</p>
          ) : (
            <ul className="space-y-2">
              {notifications.slice(0, 5).map((notif) => (
                <li
                  key={notif.id}
                  className="rounded-xl border border-slate-800 bg-slate-950/60 px-3.5 py-2.5"
                >
                  <p className="text-sm font-medium text-white">{notif.title}</p>
                  <p className="mt-0.5 text-xs text-slate-400">{notif.message}</p>
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </div>
  );
}
