import { useCallback, useEffect, useState, type FormEvent } from 'react';
import type { AiConfiguration, AiToolDefinition, AiUsage } from '@restaurant-ai/contracts';
import {
  getAiConfiguration,
  getAiUsage,
  listAiTools,
  updateAiConfiguration,
} from '../api/adminApi';

interface AiConfigTabProps {
  tenantId: string;
}

export function AiConfigTab({ tenantId }: AiConfigTabProps) {
  const [config, setConfig] = useState<AiConfiguration | null>(null);
  const [usage, setUsage] = useState<AiUsage | null>(null);
  const [tools, setTools] = useState<AiToolDefinition[]>([]);

  const [provider, setProvider] = useState('mock');
  const [model, setModel] = useState('gpt-4o-mini');
  const [enabled, setEnabled] = useState(true);
  const [maxTokens, setMaxTokens] = useState(1024);
  const [dailyTokenBudget, setDailyTokenBudget] = useState(100000);
  const [systemPrompt, setSystemPrompt] = useState('');

  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [cfg, usageData, toolList] = await Promise.all([
        getAiConfiguration(tenantId),
        getAiUsage(tenantId),
        listAiTools(tenantId),
      ]);
      setConfig(cfg);
      setUsage(usageData);
      setTools(toolList);

      setProvider(cfg.provider);
      setModel(cfg.model);
      setEnabled(cfg.enabled);
      setMaxTokens(cfg.maxTokens);
      setDailyTokenBudget(cfg.dailyTokenBudget);
      setSystemPrompt(cfg.activePrompt?.systemPrompt ?? '');
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Falha ao carregar configuracoes de IA.');
    } finally {
      setLoading(false);
    }
  }, [tenantId]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setSaving(true);
    setError(null);
    setSuccess(null);
    try {
      const updated = await updateAiConfiguration(tenantId, {
        provider: provider.trim(),
        model: model.trim(),
        enabled,
        maxTokens: Number(maxTokens),
        dailyTokenBudget: Number(dailyTokenBudget),
        systemPrompt: systemPrompt.trim().length >= 10 ? systemPrompt.trim() : undefined,
      });
      setConfig(updated);
      setSuccess(`Configuracao salva com sucesso (prompt v${updated.activePrompt?.version ?? 1}).`);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Falha ao atualizar configuracao da IA.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-xl font-semibold text-white">Assistente de IA</h2>
        <p className="text-sm text-slate-400">
          Configure provedor, modelo, orcamento diario de tokens, prompt do sistema e acompanhe
          ferramentas e consumo.
        </p>
      </div>

      {error && (
        <div className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">
          {error}
        </div>
      )}

      {success && (
        <div className="rounded-xl border border-emerald-500/30 bg-emerald-500/10 p-4 text-sm text-emerald-200">
          {success}
        </div>
      )}

      {loading ? (
        <div className="rounded-2xl border border-slate-800 bg-slate-900/60 p-6 text-sm text-slate-400">
          Carregando configuracao de IA...
        </div>
      ) : (
        <div className="grid gap-6 lg:grid-cols-12">
          <form
            onSubmit={handleSubmit}
            className="space-y-4 rounded-2xl border border-slate-800 bg-slate-900/70 p-5 lg:col-span-7"
          >
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-semibold text-white">Parametros do modelo</h3>
              <span className="rounded-full border border-indigo-500/40 bg-indigo-500/10 px-2.5 py-0.5 text-xs text-indigo-300">
                Prompt v{config?.activePrompt?.version ?? 1}
              </span>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <div>
                <label htmlFor="ai-provider" className="block text-xs font-medium text-slate-300">
                  Provedor
                </label>
                <select
                  id="ai-provider"
                  value={provider}
                  onChange={(e) => setProvider(e.target.value)}
                  className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white focus:border-emerald-500 focus:outline-none"
                >
                  <option value="mock">mock (local)</option>
                  <option value="openai">openai</option>
                  <option value="anthropic">anthropic</option>
                </select>
              </div>

              <div>
                <label htmlFor="ai-model" className="block text-xs font-medium text-slate-300">
                  Modelo
                </label>
                <input
                  id="ai-model"
                  type="text"
                  required
                  value={model}
                  onChange={(e) => setModel(e.target.value)}
                  className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white focus:border-emerald-500 focus:outline-none"
                />
              </div>

              <div>
                <label htmlFor="ai-max-tokens" className="block text-xs font-medium text-slate-300">
                  Max tokens por resposta
                </label>
                <input
                  id="ai-max-tokens"
                  type="number"
                  min={64}
                  max={8192}
                  required
                  value={maxTokens}
                  onChange={(e) => setMaxTokens(Number(e.target.value))}
                  className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white focus:border-emerald-500 focus:outline-none"
                />
              </div>

              <div>
                <label htmlFor="ai-budget" className="block text-xs font-medium text-slate-300">
                  Orcamento diario de tokens
                </label>
                <input
                  id="ai-budget"
                  type="number"
                  min={1000}
                  max={10000000}
                  required
                  value={dailyTokenBudget}
                  onChange={(e) => setDailyTokenBudget(Number(e.target.value))}
                  className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white focus:border-emerald-500 focus:outline-none"
                />
              </div>
            </div>

            <label className="flex items-center gap-2 text-sm text-slate-200">
              <input
                type="checkbox"
                checked={enabled}
                onChange={(e) => setEnabled(e.target.checked)}
                className="h-4 w-4 rounded border-slate-600 bg-slate-950 text-emerald-500"
              />
              IA habilitada para responder automaticamente no Web Chat
            </label>

            <div>
              <label htmlFor="ai-prompt" className="block text-xs font-medium text-slate-300">
                System Prompt (cria nova versao quando alterado)
              </label>
              <textarea
                id="ai-prompt"
                rows={5}
                value={systemPrompt}
                onChange={(e) => setSystemPrompt(e.target.value)}
                className="mt-1 w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white focus:border-emerald-500 focus:outline-none"
              />
            </div>

            <button
              type="submit"
              disabled={saving}
              className="rounded-xl bg-emerald-500 px-5 py-2.5 text-sm font-semibold text-slate-950 transition hover:bg-emerald-400 disabled:opacity-50"
            >
              {saving ? 'Salvando...' : 'Salvar configuracao'}
            </button>
          </form>

          <div className="space-y-4 lg:col-span-5">
            <div className="rounded-2xl border border-slate-800 bg-slate-900/70 p-5">
              <h3 className="text-sm font-semibold text-white">
                Ferramentas disponiveis ({tools.length})
              </h3>
              <ul className="mt-3 space-y-2">
                {tools.map((tool) => (
                  <li
                    key={tool.name}
                    className="rounded-xl border border-slate-800 bg-slate-950/70 p-3 text-xs"
                  >
                    <p className="font-mono font-semibold text-emerald-300">{tool.name}</p>
                    <p className="mt-1 text-slate-400">{tool.description}</p>
                  </li>
                ))}
              </ul>
            </div>
          </div>

          <div className="rounded-2xl border border-slate-800 bg-slate-900/70 p-5 lg:col-span-12">
            <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
              <h3 className="text-sm font-semibold text-white">Consumo e execucoes recentes</h3>
              {usage && (
                <span className="text-xs text-slate-400">
                  Interacoes: {usage.totalInteractions} - Input: {usage.totalInputTokens} - Output:{' '}
                  {usage.totalOutputTokens} - Custo estimado: US${' '}
                  {Number(usage.totalEstimatedCost).toFixed(4)}
                </span>
              )}
            </div>

            {!usage || usage.recentUsage.length === 0 ? (
              <p className="text-sm text-slate-400">Nenhuma execucao de IA registrada ainda.</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-800 text-slate-400">
                    <tr>
                      <th className="py-2 pr-4">Conversa</th>
                      <th className="py-2 pr-4">Status</th>
                      <th className="py-2 pr-4">Input</th>
                      <th className="py-2 pr-4">Output</th>
                      <th className="py-2 pr-4">Custo (US$)</th>
                      <th className="py-2">Data</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800/70 text-slate-200">
                    {usage.recentUsage.map((entry) => (
                      <tr key={entry.id}>
                        <td className="py-2 pr-4 font-mono">{entry.conversationId.slice(0, 8)}</td>
                        <td className="py-2 pr-4">{entry.evaluationStatus}</td>
                        <td className="py-2 pr-4">{entry.inputTokens}</td>
                        <td className="py-2 pr-4">{entry.outputTokens}</td>
                        <td className="py-2 pr-4">{Number(entry.estimatedCost).toFixed(5)}</td>
                        <td className="py-2">
                          {new Date(entry.createdAt).toLocaleString('pt-BR')}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
