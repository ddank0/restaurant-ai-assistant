import { useCallback, useEffect, useState, type FormEvent } from 'react';
import type { ChatMessage, Conversation, ConversationStatus } from '@restaurant-ai/contracts';
import {
  assignConversation,
  listAdminConversationMessages,
  listConversations,
  sendStaffMessage,
  updateConversationStatus,
} from '../api/adminApi';

interface ConversationsTabProps {
  tenantId: string;
}

const CONVERSATION_STATUSES: ConversationStatus[] = [
  'OPEN',
  'AI_ACTIVE',
  'WAITING_HUMAN',
  'HUMAN_ACTIVE',
  'CLOSED',
];

export function ConversationsTab({ tenantId }: ConversationsTabProps) {
  const [statusFilter, setStatusFilter] = useState<'ALL' | ConversationStatus>('ALL');
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [draft, setDraft] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadConversations = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const list = await listConversations(
        tenantId,
        statusFilter === 'ALL' ? undefined : statusFilter,
      );
      setConversations(list);
      if (list.length > 0 && (!selectedId || !list.some((c) => c.id === selectedId))) {
        setSelectedId(list[0].id);
      } else if (list.length === 0) {
        setSelectedId(null);
        setMessages([]);
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Falha ao carregar conversas.');
    } finally {
      setLoading(false);
    }
  }, [tenantId, statusFilter, selectedId]);

  const loadMessages = useCallback(async () => {
    if (!selectedId) return;
    try {
      const data = await listAdminConversationMessages(tenantId, selectedId);
      setMessages(data);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Falha ao carregar mensagens.');
    }
  }, [tenantId, selectedId]);

  useEffect(() => {
    void loadConversations();
  }, [loadConversations]);

  useEffect(() => {
    void loadMessages();
  }, [loadMessages]);

  const selected = conversations.find((c) => c.id === selectedId) ?? null;

  const handleAssign = async () => {
    if (!selected) return;
    setBusy(true);
    setError(null);
    try {
      await assignConversation(tenantId, selected.id);
      await loadConversations();
      await loadMessages();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Nao foi possivel assumir o atendimento.');
    } finally {
      setBusy(false);
    }
  };

  const handleStatusChange = async (status: ConversationStatus) => {
    if (!selected) return;
    setBusy(true);
    setError(null);
    try {
      await updateConversationStatus(tenantId, selected.id, status);
      await loadConversations();
      await loadMessages();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Nao foi possivel atualizar o status.');
    } finally {
      setBusy(false);
    }
  };

  const handleSendStaffMessage = async (event: FormEvent) => {
    event.preventDefault();
    if (!selected || !draft.trim()) return;
    setBusy(true);
    setError(null);
    try {
      await sendStaffMessage(tenantId, selected.id, draft.trim());
      setDraft('');
      await loadMessages();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Nao foi possivel enviar a mensagem.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-semibold text-white">Central de Conversas</h2>
          <p className="text-sm text-slate-400">
            Monitore atendimentos da IA, assuma handoffs humanos e responda clientes diretamente.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value as 'ALL' | ConversationStatus)}
            className="rounded-xl border border-slate-700 bg-slate-900 px-3 py-1.5 text-xs text-white"
          >
            <option value="ALL">Todos os status</option>
            {CONVERSATION_STATUSES.map((st) => (
              <option key={st} value={st}>
                {st}
              </option>
            ))}
          </select>
          <button
            type="button"
            onClick={() => void loadConversations()}
            className="rounded-xl border border-slate-700 bg-slate-900 px-3 py-1.5 text-xs text-slate-300 hover:bg-slate-800"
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
        <div className="space-y-2 lg:col-span-4">
          {loading ? (
            <div className="rounded-2xl border border-slate-800 bg-slate-900/60 p-5 text-sm text-slate-400">
              Carregando conversas...
            </div>
          ) : conversations.length === 0 ? (
            <div className="rounded-2xl border border-slate-800 bg-slate-900/60 p-5 text-sm text-slate-400">
              Nenhuma conversa encontrada.
            </div>
          ) : (
            conversations.map((conv) => (
              <button
                key={conv.id}
                type="button"
                onClick={() => setSelectedId(conv.id)}
                className={`w-full rounded-2xl border p-3.5 text-left transition ${
                  selected?.id === conv.id
                    ? 'border-emerald-500/60 bg-emerald-500/10'
                    : 'border-slate-800 bg-slate-900/60 hover:border-slate-700'
                }`}
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="text-sm font-semibold text-white">
                    {conv.customer?.name || 'Cliente Web'}
                  </span>
                  <span className="rounded-full bg-slate-800 px-2 py-0.5 text-[10px] text-slate-300">
                    {conv.status}
                  </span>
                </div>
                <p className="mt-1 text-xs text-slate-400">
                  {conv.customer?.phone || conv.channel} -{' '}
                  {new Date(conv.createdAt).toLocaleString('pt-BR')}
                </p>
              </button>
            ))
          )}
        </div>

        <div className="flex min-h-[480px] flex-col rounded-2xl border border-slate-800 bg-slate-900/70 lg:col-span-8">
          {!selected ? (
            <div className="flex flex-1 items-center justify-center p-6 text-sm text-slate-400">
              Selecione uma conversa para visualizar mensagens e interagir.
            </div>
          ) : (
            <>
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-800 px-5 py-3.5">
                <div>
                  <h3 className="text-sm font-semibold text-white">
                    {selected.customer?.name || 'Cliente Web'} ({selected.status})
                  </h3>
                  <p className="text-xs text-slate-400">ID: {selected.id}</p>
                </div>

                <div className="flex flex-wrap items-center gap-2">
                  {selected.status !== 'HUMAN_ACTIVE' && selected.status !== 'CLOSED' && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void handleAssign()}
                      className="rounded-lg bg-sky-500 px-3 py-1.5 text-xs font-semibold text-slate-950 hover:bg-sky-400 disabled:opacity-50"
                    >
                      Assumir atendimento
                    </button>
                  )}
                  {selected.status !== 'AI_ACTIVE' && selected.status !== 'CLOSED' && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void handleStatusChange('AI_ACTIVE')}
                      className="rounded-lg border border-indigo-500/40 bg-indigo-500/10 px-3 py-1.5 text-xs font-medium text-indigo-200 hover:bg-indigo-500/20 disabled:opacity-50"
                    >
                      Devolver para IA
                    </button>
                  )}
                  {selected.status !== 'CLOSED' && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void handleStatusChange('CLOSED')}
                      className="rounded-lg border border-rose-500/40 bg-rose-500/10 px-3 py-1.5 text-xs font-medium text-rose-200 hover:bg-rose-500/20 disabled:opacity-50"
                    >
                      Encerrar
                    </button>
                  )}
                </div>
              </div>

              <div className="flex-1 space-y-3 overflow-y-auto p-5">
                {messages.map((msg) => (
                  <div
                    key={msg.id}
                    className={`flex ${msg.sender === 'STAFF' ? 'justify-end' : 'justify-start'}`}
                  >
                    <div
                      className={`max-w-[80%] rounded-2xl px-4 py-2.5 text-xs ${
                        msg.sender === 'STAFF'
                          ? 'bg-sky-500 text-slate-950'
                          : msg.sender === 'AI'
                            ? 'border border-indigo-500/30 bg-slate-950 text-slate-100'
                            : msg.sender === 'SYSTEM'
                              ? 'border border-slate-700 bg-slate-800/80 text-slate-300'
                              : 'border border-emerald-500/30 bg-emerald-950/40 text-slate-100'
                      }`}
                    >
                      <p className="mb-1 text-[10px] font-semibold opacity-80">{msg.sender}</p>
                      <p className="whitespace-pre-wrap leading-relaxed">{msg.content}</p>
                    </div>
                  </div>
                ))}
              </div>

              {selected.status !== 'CLOSED' && (
                <form
                  onSubmit={handleSendStaffMessage}
                  className="flex gap-2 border-t border-slate-800 p-4"
                >
                  <input
                    type="text"
                    value={draft}
                    onChange={(e) => setDraft(e.target.value)}
                    placeholder="Responder cliente como atendente (STAFF)..."
                    className="flex-1 rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2 text-sm text-white placeholder-slate-500 focus:border-sky-500 focus:outline-none"
                  />
                  <button
                    type="submit"
                    disabled={busy || !draft.trim()}
                    className="rounded-xl bg-sky-500 px-4 py-2 text-sm font-semibold text-slate-950 hover:bg-sky-400 disabled:opacity-50"
                  >
                    Enviar
                  </button>
                </form>
              )}
            </>
          )}
        </div>
      </div>
    </div>
  );
}
