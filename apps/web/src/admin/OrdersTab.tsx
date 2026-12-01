import { useCallback, useEffect, useState } from 'react';
import type { Order, OrderStatus } from '@restaurant-ai/contracts';
import { cancelOrder, listOrders, updateOrderStatus } from '../api/adminApi';

interface OrdersTabProps {
  tenantId: string;
}

const ALL_ORDER_STATUSES: OrderStatus[] = [
  'PENDING_CONFIRMATION',
  'PLACED',
  'ACCEPTED',
  'PREPARING',
  'READY',
  'OUT_FOR_DELIVERY',
  'DELIVERED',
  'CANCELLED',
];

const VALID_TRANSITIONS: Record<OrderStatus, OrderStatus[]> = {
  PENDING_CONFIRMATION: ['PLACED', 'ACCEPTED', 'CANCELLED'],
  PLACED: ['ACCEPTED', 'CANCELLED'],
  ACCEPTED: ['PREPARING', 'CANCELLED'],
  PREPARING: ['READY', 'CANCELLED'],
  READY: ['OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED'],
  OUT_FOR_DELIVERY: ['DELIVERED', 'CANCELLED'],
  DELIVERED: [],
  CANCELLED: [],
};

const STATUS_LABELS: Record<OrderStatus, string> = {
  PENDING_CONFIRMATION: 'Aguardando confirmacao',
  PLACED: 'Recebido',
  ACCEPTED: 'Aceito',
  PREPARING: 'Em preparo',
  READY: 'Pronto',
  OUT_FOR_DELIVERY: 'Saiu para entrega',
  DELIVERED: 'Entregue',
  CANCELLED: 'Cancelado',
};

export function OrdersTab({ tenantId }: OrdersTabProps) {
  const [statusFilter, setStatusFilter] = useState<'ALL' | OrderStatus>('ALL');
  const [orders, setOrders] = useState<Order[]>([]);
  const [selectedOrderId, setSelectedOrderId] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [updating, setUpdating] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadOrders = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await listOrders(tenantId, statusFilter === 'ALL' ? undefined : statusFilter);
      setOrders(data);
      if (data.length > 0 && (!selectedOrderId || !data.some((o) => o.id === selectedOrderId))) {
        setSelectedOrderId(data[0].id);
      } else if (data.length === 0) {
        setSelectedOrderId(null);
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Falha ao carregar pedidos.');
    } finally {
      setLoading(false);
    }
  }, [tenantId, statusFilter, selectedOrderId]);

  useEffect(() => {
    void loadOrders();
  }, [loadOrders]);

  const selectedOrder = orders.find((order) => order.id === selectedOrderId) ?? null;

  const handleTransition = async (order: Order, nextStatus: OrderStatus) => {
    setUpdating(true);
    setError(null);
    try {
      if (nextStatus === 'CANCELLED') {
        await cancelOrder(tenantId, order.id, 'Cancelado pelo painel administrativo');
      } else {
        await updateOrderStatus(tenantId, order.id, nextStatus);
      }
      await loadOrders();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Nao foi possivel atualizar o status.');
    } finally {
      setUpdating(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-semibold text-white">Gestao de Pedidos</h2>
          <p className="text-sm text-slate-400">
            Acompanhe pedidos em andamento e avance a maquina de estados com seguranca.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value as 'ALL' | OrderStatus)}
            className="rounded-xl border border-slate-700 bg-slate-900 px-3 py-1.5 text-xs text-white"
          >
            <option value="ALL">Todos os status</option>
            {ALL_ORDER_STATUSES.map((st) => (
              <option key={st} value={st}>
                {STATUS_LABELS[st]}
              </option>
            ))}
          </select>
          <button
            type="button"
            onClick={() => void loadOrders()}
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
        <div className="space-y-2 lg:col-span-5">
          {loading ? (
            <div className="rounded-2xl border border-slate-800 bg-slate-900/60 p-5 text-sm text-slate-400">
              Carregando pedidos...
            </div>
          ) : orders.length === 0 ? (
            <div className="rounded-2xl border border-slate-800 bg-slate-900/60 p-5 text-sm text-slate-400">
              Nenhum pedido encontrado.
            </div>
          ) : (
            orders.map((order) => (
              <button
                key={order.id}
                type="button"
                onClick={() => setSelectedOrderId(order.id)}
                className={`w-full rounded-2xl border p-4 text-left transition ${
                  selectedOrder?.id === order.id
                    ? 'border-emerald-500/60 bg-emerald-500/10'
                    : 'border-slate-800 bg-slate-900/60 hover:border-slate-700'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-sm font-semibold text-white">
                    Pedido #{order.orderNumber}
                  </span>
                  <span className="rounded-full bg-slate-800 px-2 py-0.5 text-[11px] text-slate-200">
                    {STATUS_LABELS[order.status]}
                  </span>
                </div>
                <div className="mt-2 flex items-center justify-between text-xs text-slate-400">
                  <span>
                    {order.items.length} item(ns) - {order.deliveryType}
                  </span>
                  <span className="font-semibold text-emerald-300">
                    R$ {Number(order.total).toFixed(2)}
                  </span>
                </div>
              </button>
            ))
          )}
        </div>

        <div className="rounded-2xl border border-slate-800 bg-slate-900/70 p-5 lg:col-span-7">
          {!selectedOrder ? (
            <p className="text-sm text-slate-400">Selecione um pedido para visualizar detalhes.</p>
          ) : (
            <div className="space-y-5">
              <div className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-800 pb-4">
                <div>
                  <h3 className="text-lg font-semibold text-white">
                    Pedido #{selectedOrder.orderNumber}
                  </h3>
                  <p className="text-xs text-slate-400">
                    Status atual: {STATUS_LABELS[selectedOrder.status]} ({selectedOrder.status}) -{' '}
                    {selectedOrder.paymentMethod}
                  </p>
                </div>
                <div className="text-right text-xs">
                  <p className="text-slate-400">
                    Subtotal: R$ {Number(selectedOrder.subtotal).toFixed(2)} - Entrega: R${' '}
                    {Number(selectedOrder.deliveryFee).toFixed(2)}
                  </p>
                  <p className="mt-0.5 text-base font-bold text-emerald-300">
                    Total: R$ {Number(selectedOrder.total).toFixed(2)}
                  </p>
                </div>
              </div>

              {VALID_TRANSITIONS[selectedOrder.status].length > 0 && (
                <div>
                  <p className="mb-2 text-xs font-medium text-slate-300">Acoes disponiveis</p>
                  <div className="flex flex-wrap gap-2">
                    {VALID_TRANSITIONS[selectedOrder.status].map((nextStatus) => (
                      <button
                        key={nextStatus}
                        type="button"
                        disabled={updating}
                        onClick={() => void handleTransition(selectedOrder, nextStatus)}
                        className={`rounded-xl px-3.5 py-2 text-xs font-semibold transition disabled:opacity-50 ${
                          nextStatus === 'CANCELLED'
                            ? 'border border-rose-500/40 bg-rose-500/10 text-rose-200 hover:bg-rose-500/20'
                            : 'bg-emerald-500 text-slate-950 hover:bg-emerald-400'
                        }`}
                      >
                        Marcar como {STATUS_LABELS[nextStatus]}
                      </button>
                    ))}
                  </div>
                </div>
              )}

              <div>
                <h4 className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-400">
                  Itens do pedido
                </h4>
                <ul className="space-y-2">
                  {selectedOrder.items.map((item) => (
                    <li
                      key={item.id}
                      className="rounded-xl border border-slate-800 bg-slate-950/60 p-3 text-xs"
                    >
                      <div className="flex justify-between">
                        <span className="font-semibold text-white">
                          {item.quantity}x {item.productName}
                        </span>
                        <span className="text-emerald-300">
                          R$ {Number(item.subtotal).toFixed(2)}
                        </span>
                      </div>
                      {item.options.length > 0 && (
                        <p className="mt-1 text-slate-400">
                          Adicionais:{' '}
                          {item.options
                            .map(
                              (opt) =>
                                `${opt.optionName}: ${opt.itemName} (+R$ ${Number(opt.priceDelta).toFixed(2)})`,
                            )
                            .join(', ')}
                        </p>
                      )}
                      {item.notes && <p className="mt-1 text-amber-300">Obs: {item.notes}</p>}
                    </li>
                  ))}
                </ul>
              </div>

              {selectedOrder.deliveryAddressSnapshot && (
                <div>
                  <h4 className="mb-1 text-xs font-semibold uppercase tracking-wide text-slate-400">
                    Endereco de entrega
                  </h4>
                  <pre className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-950/60 p-3 text-xs text-slate-300">
                    {JSON.stringify(selectedOrder.deliveryAddressSnapshot, null, 2)}
                  </pre>
                </div>
              )}

              <div>
                <h4 className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-400">
                  Historico de status
                </h4>
                <ul className="space-y-1.5 text-xs text-slate-300">
                  {selectedOrder.statusHistory.map((entry) => (
                    <li
                      key={entry.id}
                      className="flex items-center justify-between rounded-lg border border-slate-800 bg-slate-950/40 px-3 py-1.5"
                    >
                      <span>
                        {entry.previousStatus ? `${entry.previousStatus} -> ` : ''}
                        <strong>{entry.newStatus}</strong>
                      </span>
                      <span className="text-slate-500">
                        {new Date(entry.createdAt).toLocaleString('pt-BR')}
                      </span>
                    </li>
                  ))}
                </ul>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
