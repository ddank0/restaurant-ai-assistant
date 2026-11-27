import { useEffect, useState } from 'react';
import type { HealthCheckResponse } from '@restaurant-ai/contracts';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:3000/api/v1';

export function App() {
  const [gatewayStatus, setGatewayStatus] = useState<HealthCheckResponse | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const controller = new AbortController();

    fetch(`${API_BASE_URL}/health/services`, { signal: controller.signal })
      .then(async (res) => {
        if (!res.ok) {
          throw new Error(`HTTP ${res.status}`);
        }
        return (await res.json()) as HealthCheckResponse;
      })
      .then((data) => {
        setGatewayStatus(data);
        setError(null);
      })
      .catch((err: unknown) => {
        if (err instanceof Error && err.name === 'AbortError') return;
        setError(err instanceof Error ? err.message : 'Nao foi possivel conectar ao API Gateway');
      });

    return () => controller.abort();
  }, []);

  return (
    <main className="mx-auto flex min-h-screen max-w-4xl flex-col justify-center gap-8 px-6 py-12">
      <header className="space-y-2">
        <span className="inline-block rounded-full border border-emerald-500/30 bg-emerald-500/10 px-3 py-1 text-xs font-medium text-emerald-300">
          Sprint 1 - Bootstrap
        </span>
        <h1 className="text-3xl font-bold tracking-tight text-white">Restaurant AI Assistant</h1>
        <p className="text-slate-400">
          Plataforma SaaS multi-tenant para restaurantes com atendimento inteligente por IA,
          cardapio, pedidos e conversas em tempo real.
        </p>
      </header>

      <section className="rounded-xl border border-slate-800 bg-slate-900/70 p-6">
        <div className="mb-4 flex items-center justify-between">
          <h2 className="text-lg font-semibold text-white">Status do API Gateway e Servicos</h2>
          <code className="text-xs text-slate-400">{API_BASE_URL}</code>
        </div>

        {error && (
          <div className="rounded-lg border border-amber-500/30 bg-amber-500/10 p-4 text-sm text-amber-200">
            API Gateway indisponivel no momento ({error}). Inicie o backend com{' '}
            <code className="font-mono">npm run dev</code>.
          </div>
        )}

        {gatewayStatus && (
          <div className="space-y-4">
            <div className="flex items-center gap-2 text-sm">
              <span className="text-slate-400">Status geral:</span>
              <span className="font-semibold uppercase text-emerald-400">
                {gatewayStatus.status}
              </span>
            </div>

            {gatewayStatus.dependencies && (
              <ul className="grid gap-3 sm:grid-cols-2">
                {Object.entries(gatewayStatus.dependencies).map(([name, info]) => (
                  <li
                    key={name}
                    className="flex items-center justify-between rounded-lg border border-slate-800 bg-slate-950/60 px-4 py-3 text-sm"
                  >
                    <span className="font-mono text-slate-200">{name}</span>
                    <span
                      className={
                        info.status === 'up'
                          ? 'rounded bg-emerald-500/15 px-2 py-0.5 text-xs font-medium text-emerald-300'
                          : 'rounded bg-rose-500/15 px-2 py-0.5 text-xs font-medium text-rose-300'
                      }
                    >
                      {info.status}
                      {typeof info.latencyMs === 'number' ? ` (${info.latencyMs}ms)` : ''}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}
      </section>
    </main>
  );
}
