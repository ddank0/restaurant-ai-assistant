import { useCallback, useEffect, useState } from 'react';
import type {
  NotificationItem,
  NotificationStatus,
  NotificationTemplate,
} from '@restaurant-ai/contracts';
import {
  listNotificationTemplates,
  listNotifications,
  markNotificationAsRead,
} from '../api/adminApi';

interface NotificationsTabProps {
  tenantId: string;
  onUnreadCountChange: (count: number) => void;
}

function formatDateTime(iso: string): string {
  try {
    return new Date(iso).toLocaleString('pt-BR');
  } catch {
    return iso;
  }
}

export function NotificationsTab({ tenantId, onUnreadCountChange }: NotificationsTabProps) {
  const [statusFilter, setStatusFilter] = useState<'ALL' | NotificationStatus>('ALL');
  const [notifications, setNotifications] = useState<NotificationItem[]>([]);
  const [templates, setTemplates] = useState<NotificationTemplate[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [allItems, filteredItems, templateList] = await Promise.all([
        listNotifications(tenantId, 'UNREAD'),
        listNotifications(tenantId, statusFilter === 'ALL' ? undefined : statusFilter),
        listNotificationTemplates(tenantId),
      ]);
      onUnreadCountChange(allItems.length);
      setNotifications(filteredItems);
      setTemplates(templateList);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Falha ao carregar notificacoes.');
    } finally {
      setLoading(false);
    }
  }, [tenantId, statusFilter, onUnreadCountChange]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const handleMarkRead = async (notificationId: string) => {
    setBusyId(notificationId);
    setError(null);
    try {
      await markNotificationAsRead(tenantId, notificationId);
      await loadData();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Nao foi possivel marcar como lida.');
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-semibold text-white">Notificacoes</h2>
          <p className="text-sm text-slate-400">
            Alertas de pedidos e atendimento gerados automaticamente pelo Notification Service.
          </p>
        </div>

        <div className="flex items-center gap-2">
          {(['ALL', 'UNREAD', 'READ'] as const).map((filter) => (
            <button
              key={filter}
              type="button"
              onClick={() => setStatusFilter(filter)}
              className={`rounded-lg px-3 py-1.5 text-xs font-medium transition ${
                statusFilter === filter
                  ? 'bg-emerald-500 text-slate-950'
                  : 'border border-slate-700 bg-slate-900 text-slate-300 hover:bg-slate-800'
              }`}
            >
              {filter === 'ALL' ? 'Todas' : filter === 'UNREAD' ? 'Nao lidas' : 'Lidas'}
            </button>
          ))}
          <button
            type="button"
            onClick={() => void loadData()}
            className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-1.5 text-xs text-slate-300 hover:bg-slate-800"
          >
            Atualizar
          </button>
        </div>
      </div>

      {error && (
        <div className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">
          {error}
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-12">
        <div className="space-y-3 lg:col-span-8">
          {loading ? (
            <div className="rounded-2xl border border-slate-800 bg-slate-900/60 p-6 text-sm text-slate-400">
              Carregando notificacoes...
            </div>
          ) : notifications.length === 0 ? (
            <div className="rounded-2xl border border-slate-800 bg-slate-900/60 p-6 text-sm text-slate-400">
              Nenhuma notificacao encontrada para o filtro selecionado.
            </div>
          ) : (
            notifications.map((item) => (
              <div
                key={item.id}
                className={`rounded-2xl border p-4 ${
                  item.status === 'UNREAD'
                    ? 'border-sky-500/40 bg-sky-500/5'
                    : 'border-slate-800 bg-slate-900/60'
                }`}
              >
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <div className="flex items-center gap-2">
                      <span
                        className={`rounded-full px-2 py-0.5 text-[11px] font-semibold ${
                          item.status === 'UNREAD'
                            ? 'bg-sky-500/20 text-sky-300'
                            : 'bg-slate-800 text-slate-400'
                        }`}
                      >
                        {item.status === 'UNREAD' ? 'Nao lida' : 'Lida'}
                      </span>
                      <span className="text-xs font-mono text-slate-400">{item.type}</span>
                    </div>
                    <h3 className="mt-1.5 text-sm font-semibold text-white">{item.title}</h3>
                    <p className="mt-1 text-sm text-slate-300">{item.message}</p>
                    <p className="mt-2 text-xs text-slate-500">
                      Criada em {formatDateTime(item.createdAt)}
                      {item.readAt ? ` - Lida em ${formatDateTime(item.readAt)}` : ''}
                    </p>
                  </div>

                  {item.status === 'UNREAD' && (
                    <button
                      type="button"
                      disabled={busyId === item.id}
                      onClick={() => void handleMarkRead(item.id)}
                      className="rounded-lg border border-emerald-500/40 bg-emerald-500/10 px-3 py-1.5 text-xs font-medium text-emerald-300 hover:bg-emerald-500/20 disabled:opacity-50"
                    >
                      {busyId === item.id ? 'Salvando...' : 'Marcar como lida'}
                    </button>
                  )}
                </div>
              </div>
            ))
          )}
        </div>

        <div className="rounded-2xl border border-slate-800 bg-slate-900/70 p-5 lg:col-span-4">
          <h3 className="text-sm font-semibold text-white">Templates configurados</h3>
          <p className="mt-1 text-xs text-slate-400">
            Modelos usados na formatacao de eventos recebidos.
          </p>
          <div className="mt-4 space-y-3">
            {templates.map((tpl) => (
              <div
                key={tpl.id}
                className="rounded-xl border border-slate-800 bg-slate-950/70 p-3 text-xs"
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="font-mono font-semibold text-emerald-300">{tpl.name}</span>
                  <span className="rounded bg-slate-800 px-1.5 py-0.5 text-[10px] text-slate-300">
                    {tpl.channel}
                  </span>
                </div>
                <p className="mt-1.5 text-slate-300">{tpl.content}</p>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
