import { useEffect, useState } from 'react';
import type { HealthCheckResponse } from '@restaurant-ai/contracts';
import { API_BASE_URL, fetchGatewayHealth } from '../services/chatApi';

export function HealthStatusFooter() {
  const [expanded, setExpanded] = useState(false);
  const [health, setHealth] = useState<HealthCheckResponse | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!expanded) return;
    const controller = new AbortController();

    fetchGatewayHealth(controller.signal)
      .then((data) => {
        setHealth(data);
        setError(null);
      })
      .catch((err: unknown) => {
        if (err instanceof Error && err.name === 'AbortError') return;
        setError(err instanceof Error ? err.message : 'Indisponivel');
      });

    return () => controller.abort();
  }, [expanded]);

  return (
    <footer className="mt-8 border-t border-slate-800/80 pt-4 text-xs text-slate-400">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span>Restaurant AI Assistant - Web Chat Multi-tenant</span>
        <button
          type="button"
          onClick={() => setExpanded((prev) => !prev)}
          className="rounded-lg border border-slate-800 bg-slate-900 px-3 py-1 text-xs text-slate-300 transition hover:border-slate-700 hover:text-white"
        >
          {expanded ? 'Ocultar status dos microsservicos' : 'Status dos microsservicos'}
        </button>
      </div>

      {expanded && (
        <div className="mt-3 rounded-xl border border-slate-800 bg-slate-900/60 p-4">
          <div className="mb-2 flex items-center justify-between">
            <span className="font-medium text-slate-200">API Gateway & Servicos</span>
            <code className="text-[11px] text-slate-400">{API_BASE_URL}</code>
          </div>

          {error && <p className="text-amber-300">Gateway indisponivel: {error}</p>}

          {health?.dependencies && (
            <ul className="grid gap-2 sm:grid-cols-3">
              {Object.entries(health.dependencies).map(([name, info]) => (
                <li
                  key={name}
                  className="flex items-center justify-between rounded-lg border border-slate-800 bg-slate-950/60 px-3 py-2"
                >
                  <span className="font-mono text-slate-300">{name}</span>
                  <span
                    className={
                      info.status === 'up'
                        ? 'rounded bg-emerald-500/15 px-2 py-0.5 text-[11px] font-medium text-emerald-300'
                        : 'rounded bg-rose-500/15 px-2 py-0.5 text-[11px] font-medium text-rose-300'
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
    </footer>
  );
}
