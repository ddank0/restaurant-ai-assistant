import { useCallback, useEffect, useState } from 'react';
import type { CurrentUser, Restaurant } from '@restaurant-ai/contracts';
import {
  getCurrentUser,
  listNotifications,
  listRestaurants,
  logoutAdmin,
  readStoredAdminAuth,
  readStoredTenantId,
  writeStoredTenantId,
} from '../api/adminApi';
import { AdminAuthScreen } from './AdminAuthScreen';
import { AiConfigTab } from './AiConfigTab';
import { CatalogTab } from './CatalogTab';
import { ConversationsTab } from './ConversationsTab';
import { NotificationsTab } from './NotificationsTab';
import { OrdersTab } from './OrdersTab';
import { OverviewTab } from './OverviewTab';

type AdminTab = 'overview' | 'catalog' | 'orders' | 'conversations' | 'ai' | 'notifications';

const NAV_ITEMS: Array<{ id: AdminTab; label: string }> = [
  { id: 'overview', label: 'Resumo' },
  { id: 'catalog', label: 'Cardapio' },
  { id: 'orders', label: 'Pedidos' },
  { id: 'conversations', label: 'Conversas' },
  { id: 'ai', label: 'IA' },
  { id: 'notifications', label: 'Notificacoes' },
];

export function AdminDashboard() {
  const [user, setUser] = useState<CurrentUser | null>(null);
  const [restaurants, setRestaurants] = useState<Restaurant[]>([]);
  const [activeRestaurantId, setActiveRestaurantId] = useState<string | null>(() =>
    readStoredTenantId(),
  );
  const [activeTab, setActiveTab] = useState<AdminTab>('overview');
  const [unreadCount, setUnreadCount] = useState<number>(0);
  const [bootstrapping, setBootstrapping] = useState<boolean>(true);

  const loadSession = useCallback(async () => {
    const stored = readStoredAdminAuth();
    if (!stored) {
      setUser(null);
      setRestaurants([]);
      setBootstrapping(false);
      return;
    }

    setBootstrapping(true);
    try {
      const [me, restaurantList] = await Promise.all([getCurrentUser(), listRestaurants()]);
      setUser(me);
      setRestaurants(restaurantList);

      const savedTenant = readStoredTenantId();
      const matched =
        restaurantList.find((r) => r.id === savedTenant)?.id ?? restaurantList[0]?.id ?? null;
      setActiveRestaurantId(matched);
      if (matched) {
        writeStoredTenantId(matched);
      }
    } catch {
      setUser(null);
      setRestaurants([]);
    } finally {
      setBootstrapping(false);
    }
  }, []);

  useEffect(() => {
    void loadSession();
  }, [loadSession]);

  useEffect(() => {
    if (!activeRestaurantId) {
      setUnreadCount(0);
      return;
    }
    const controller = new AbortController();
    listNotifications(activeRestaurantId, 'UNREAD', controller.signal)
      .then((items) => setUnreadCount(items.length))
      .catch(() => setUnreadCount(0));
    return () => controller.abort();
  }, [activeRestaurantId, activeTab]);

  const handleSelectRestaurant = (restaurantId: string) => {
    setActiveRestaurantId(restaurantId);
    writeStoredTenantId(restaurantId);
  };

  const handleLogout = async () => {
    await logoutAdmin();
    setUser(null);
    setRestaurants([]);
    setActiveRestaurantId(null);
    setUnreadCount(0);
  };

  const handleRestaurantCreated = async (created: Restaurant) => {
    writeStoredTenantId(created.id);
    setActiveRestaurantId(created.id);
    await loadSession();
  };

  if (bootstrapping) {
    return (
      <div className="my-12 rounded-2xl border border-slate-800 bg-slate-900/60 p-8 text-center text-sm text-slate-400">
        Verificando sessao administrativa...
      </div>
    );
  }

  if (!user) {
    return (
      <AdminAuthScreen
        mode="auth"
        onAuthenticated={loadSession}
        onRestaurantCreated={handleRestaurantCreated}
      />
    );
  }

  const activeRestaurant = restaurants.find((r) => r.id === activeRestaurantId) ?? null;

  if (!activeRestaurant) {
    return (
      <AdminAuthScreen
        mode="create-restaurant"
        userName={user.name}
        onAuthenticated={loadSession}
        onRestaurantCreated={handleRestaurantCreated}
        onLogout={handleLogout}
      />
    );
  }

  return (
    <div className="grid flex-1 gap-6 lg:grid-cols-12">
      <aside className="flex flex-col justify-between rounded-2xl border border-slate-800 bg-slate-900/70 p-4 lg:col-span-3">
        <div className="space-y-4">
          <div>
            <p className="text-xs font-medium text-slate-400">Restaurante ativo</p>
            <select
              aria-label="Restaurante ativo"
              value={activeRestaurant.id}
              onChange={(e) => handleSelectRestaurant(e.target.value)}
              className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-sm font-medium text-white focus:border-emerald-500 focus:outline-none"
            >
              {restaurants.map((rest) => (
                <option key={rest.id} value={rest.id}>
                  {rest.name} ({rest.role})
                </option>
              ))}
            </select>
          </div>

          <nav className="space-y-1">
            {NAV_ITEMS.map((item) => {
              const isActive = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setActiveTab(item.id)}
                  className={`flex w-full items-center justify-between rounded-xl px-3.5 py-2.5 text-left text-sm font-medium transition ${
                    isActive
                      ? 'bg-emerald-500 text-slate-950'
                      : 'text-slate-300 hover:bg-slate-800 hover:text-white'
                  }`}
                >
                  <span>{item.label}</span>
                  {item.id === 'notifications' && unreadCount > 0 && (
                    <span
                      className={`rounded-full px-2 py-0.5 text-xs font-bold ${
                        isActive ? 'bg-slate-950 text-emerald-300' : 'bg-sky-500 text-slate-950'
                      }`}
                    >
                      {unreadCount}
                    </span>
                  )}
                </button>
              );
            })}
          </nav>
        </div>

        <div className="mt-6 border-t border-slate-800 pt-4">
          <p className="text-xs font-semibold text-white">{user.name}</p>
          <p className="truncate text-xs text-slate-400">{user.email}</p>
          <button
            type="button"
            onClick={() => void handleLogout()}
            className="mt-3 w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs font-medium text-slate-300 transition hover:bg-slate-800 hover:text-white"
          >
            Sair da conta
          </button>
        </div>
      </aside>

      <section className="lg:col-span-9">
        {activeTab === 'overview' && (
          <OverviewTab
            tenantId={activeRestaurant.id}
            restaurantName={activeRestaurant.name}
            restaurantSlug={activeRestaurant.slug}
            onNavigateTab={(tab) => setActiveTab(tab)}
          />
        )}
        {activeTab === 'catalog' && <CatalogTab tenantId={activeRestaurant.id} />}
        {activeTab === 'orders' && <OrdersTab tenantId={activeRestaurant.id} />}
        {activeTab === 'conversations' && <ConversationsTab tenantId={activeRestaurant.id} />}
        {activeTab === 'ai' && <AiConfigTab tenantId={activeRestaurant.id} />}
        {activeTab === 'notifications' && (
          <NotificationsTab tenantId={activeRestaurant.id} onUnreadCountChange={setUnreadCount} />
        )}
      </section>
    </div>
  );
}
