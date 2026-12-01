import { useState, type FormEvent } from 'react';
import type { Restaurant } from '@restaurant-ai/contracts';
import { createRestaurant, loginAdmin, registerAdmin } from '../api/adminApi';

interface AdminAuthScreenProps {
  mode: 'auth' | 'create-restaurant';
  userName?: string;
  onAuthenticated: () => Promise<void>;
  onRestaurantCreated: (restaurant: Restaurant) => Promise<void>;
  onLogout?: () => Promise<void>;
}

function slugify(value: string): string {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 60);
}

export function AdminAuthScreen({
  mode,
  userName,
  onAuthenticated,
  onRestaurantCreated,
  onLogout,
}: AdminAuthScreenProps) {
  const [authTab, setAuthTab] = useState<'login' | 'register'>('login');
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');

  const [restaurantName, setRestaurantName] = useState('');
  const [restaurantSlug, setRestaurantSlug] = useState('');
  const [restaurantPhone, setRestaurantPhone] = useState('');

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleAuthSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      if (authTab === 'login') {
        await loginAdmin(email, password);
      } else {
        await registerAdmin(name, email, password);
      }
      await onAuthenticated();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Nao foi possivel concluir a autenticacao.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleCreateRestaurant = async (event: FormEvent) => {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      const created = await createRestaurant({
        name: restaurantName,
        slug: restaurantSlug || slugify(restaurantName),
        phone: restaurantPhone || undefined,
      });
      await onRestaurantCreated(created);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Nao foi possivel criar o restaurante.');
    } finally {
      setSubmitting(false);
    }
  };

  if (mode === 'create-restaurant') {
    return (
      <div className="mx-auto my-10 w-full max-w-lg rounded-2xl border border-slate-800 bg-slate-900/80 p-6 sm:p-8">
        <div className="flex items-start justify-between gap-4">
          <div>
            <span className="inline-block rounded-full border border-emerald-500/30 bg-emerald-500/10 px-3 py-0.5 text-xs font-medium text-emerald-300">
              Primeiro acesso
            </span>
            <h2 className="mt-2 text-xl font-semibold text-white">
              Cadastre seu primeiro restaurante
            </h2>
            <p className="mt-1 text-sm text-slate-400">
              Ola{userName ? `, ${userName}` : ''}! Crie um restaurante para liberar o cardapio,
              pedidos, conversas, IA e notificacoes.
            </p>
          </div>
          {onLogout && (
            <button
              type="button"
              onClick={() => void onLogout()}
              className="rounded-lg border border-slate-700 px-3 py-1.5 text-xs text-slate-300 hover:bg-slate-800"
            >
              Sair
            </button>
          )}
        </div>

        {error && (
          <div className="mt-4 rounded-xl border border-rose-500/30 bg-rose-500/10 p-3 text-sm text-rose-200">
            {error}
          </div>
        )}

        <form onSubmit={handleCreateRestaurant} className="mt-6 space-y-4">
          <div>
            <label htmlFor="rest-name" className="block text-xs font-medium text-slate-300">
              Nome do restaurante
            </label>
            <input
              id="rest-name"
              type="text"
              required
              minLength={2}
              value={restaurantName}
              onChange={(e) => {
                setRestaurantName(e.target.value);
                if (!restaurantSlug) {
                  setRestaurantSlug(slugify(e.target.value));
                }
              }}
              placeholder="Ex: Pizzaria Bella Napoli"
              className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-white placeholder-slate-500 focus:border-emerald-500 focus:outline-none"
            />
          </div>

          <div>
            <label htmlFor="rest-slug" className="block text-xs font-medium text-slate-300">
              Slug publico (usado no link do Web Chat)
            </label>
            <input
              id="rest-slug"
              type="text"
              required
              minLength={2}
              pattern="^[a-z0-9]+(?:-[a-z0-9]+)*$"
              value={restaurantSlug}
              onChange={(e) => setRestaurantSlug(e.target.value.toLowerCase())}
              placeholder="Ex: pizzaria-bella-napoli"
              className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-white placeholder-slate-500 focus:border-emerald-500 focus:outline-none"
            />
          </div>

          <div>
            <label htmlFor="rest-phone" className="block text-xs font-medium text-slate-300">
              Telefone (opcional)
            </label>
            <input
              id="rest-phone"
              type="tel"
              value={restaurantPhone}
              onChange={(e) => setRestaurantPhone(e.target.value)}
              placeholder="Ex: (11) 99999-0000"
              className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-white placeholder-slate-500 focus:border-emerald-500 focus:outline-none"
            />
          </div>

          <button
            type="submit"
            disabled={submitting}
            className="w-full rounded-xl bg-emerald-500 px-4 py-3 text-sm font-semibold text-slate-950 transition hover:bg-emerald-400 disabled:opacity-50"
          >
            {submitting ? 'Criando restaurante...' : 'Criar restaurante e abrir painel'}
          </button>
        </form>
      </div>
    );
  }

  return (
    <div className="mx-auto my-10 w-full max-w-md rounded-2xl border border-slate-800 bg-slate-900/80 p-6 sm:p-8">
      <div className="mb-6 text-center">
        <span className="inline-block rounded-full border border-indigo-500/30 bg-indigo-500/10 px-3 py-0.5 text-xs font-medium text-indigo-300">
          Painel Administrativo
        </span>
        <h2 className="mt-2 text-2xl font-bold text-white">Acesso da Equipe</h2>
        <p className="mt-1 text-sm text-slate-400">
          Gerencie cardapio, pedidos, atendimento humano, IA e notificacoes.
        </p>
      </div>

      <div className="mb-6 grid grid-cols-2 rounded-xl border border-slate-800 bg-slate-950 p-1">
        <button
          type="button"
          onClick={() => {
            setAuthTab('login');
            setError(null);
          }}
          className={`rounded-lg py-2 text-xs font-semibold transition ${
            authTab === 'login' ? 'bg-slate-800 text-white' : 'text-slate-400 hover:text-white'
          }`}
        >
          Entrar
        </button>
        <button
          type="button"
          onClick={() => {
            setAuthTab('register');
            setError(null);
          }}
          className={`rounded-lg py-2 text-xs font-semibold transition ${
            authTab === 'register' ? 'bg-slate-800 text-white' : 'text-slate-400 hover:text-white'
          }`}
        >
          Criar conta
        </button>
      </div>

      {error && (
        <div className="mb-4 rounded-xl border border-rose-500/30 bg-rose-500/10 p-3 text-sm text-rose-200">
          {error}
        </div>
      )}

      <form onSubmit={handleAuthSubmit} className="space-y-4">
        {authTab === 'register' && (
          <div>
            <label htmlFor="admin-name" className="block text-xs font-medium text-slate-300">
              Nome completo
            </label>
            <input
              id="admin-name"
              type="text"
              required
              minLength={2}
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Ex: Maria Silva"
              className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-white placeholder-slate-500 focus:border-emerald-500 focus:outline-none"
            />
          </div>
        )}

        <div>
          <label htmlFor="admin-email" className="block text-xs font-medium text-slate-300">
            E-mail
          </label>
          <input
            id="admin-email"
            type="email"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="admin@restaurante.com"
            className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-white placeholder-slate-500 focus:border-emerald-500 focus:outline-none"
          />
        </div>

        <div>
          <label htmlFor="admin-password" className="block text-xs font-medium text-slate-300">
            Senha
          </label>
          <input
            id="admin-password"
            type="password"
            required
            minLength={authTab === 'register' ? 8 : 1}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder={authTab === 'register' ? 'Minimo 8 caracteres' : 'Sua senha'}
            className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-white placeholder-slate-500 focus:border-emerald-500 focus:outline-none"
          />
        </div>

        <button
          type="submit"
          disabled={submitting}
          className="w-full rounded-xl bg-emerald-500 px-4 py-3 text-sm font-semibold text-slate-950 transition hover:bg-emerald-400 disabled:opacity-50"
        >
          {submitting
            ? 'Processando...'
            : authTab === 'login'
              ? 'Entrar no painel'
              : 'Cadastrar e continuar'}
        </button>
      </form>
    </div>
  );
}
