import type { PublicCatalog, PublicRestaurant } from '@restaurant-ai/contracts';

interface CatalogSidebarProps {
  restaurant: PublicRestaurant | null;
  catalog: PublicCatalog | null;
  loading: boolean;
  canQuickAsk: boolean;
  onQuickAsk: (productName: string) => void;
}

const brlFormatter = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
});

export function CatalogSidebar({
  restaurant,
  catalog,
  loading,
  canQuickAsk,
  onQuickAsk,
}: CatalogSidebarProps) {
  if (!restaurant) {
    return (
      <aside className="rounded-2xl border border-slate-800 bg-slate-900/70 p-5">
        <h2 className="text-base font-semibold text-white">Cardapio Digital</h2>
        <p className="mt-2 text-sm text-slate-400">
          Informe o identificador (slug) de um restaurante ativo para consultar os itens disponiveis
          e iniciar seu atendimento.
        </p>
      </aside>
    );
  }

  return (
    <aside className="flex max-h-[75vh] flex-col rounded-2xl border border-slate-800 bg-slate-900/70 p-5">
      <div className="border-b border-slate-800 pb-4">
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-base font-semibold text-white">{restaurant.name}</h2>
          <span className="rounded-full border border-emerald-500/30 bg-emerald-500/10 px-2.5 py-0.5 text-xs font-medium text-emerald-300">
            Ativo
          </span>
        </div>
        <p className="mt-1 font-mono text-xs text-slate-400">/{restaurant.slug}</p>
      </div>

      <div className="mt-4 flex-1 space-y-5 overflow-y-auto pr-1">
        {loading && <p className="text-sm text-slate-400">Carregando cardapio...</p>}

        {!loading && (!catalog || catalog.categories.length === 0) && (
          <p className="text-sm text-slate-400">
            Nenhum item publicado no cardapio deste restaurante ate o momento.
          </p>
        )}

        {!loading &&
          catalog?.categories.map((category) => (
            <div key={category.id} className="space-y-2.5">
              <div>
                <h3 className="text-xs font-semibold tracking-wider text-emerald-300 uppercase">
                  {category.name}
                </h3>
                {category.description && (
                  <p className="text-xs text-slate-400">{category.description}</p>
                )}
              </div>

              <ul className="space-y-2">
                {category.products.map((product) => (
                  <li
                    key={product.id}
                    className="rounded-xl border border-slate-800/90 bg-slate-950/60 p-3"
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div>
                        <p className="text-sm font-medium text-slate-100">{product.name}</p>
                        {product.description && (
                          <p className="mt-0.5 text-xs text-slate-400">{product.description}</p>
                        )}
                      </div>
                      <span className="shrink-0 text-sm font-semibold text-emerald-300">
                        {brlFormatter.format(Number(product.price))}
                      </span>
                    </div>

                    {product.options.length > 0 && (
                      <div className="mt-2 flex flex-wrap gap-1">
                        {product.options.map((opt) => (
                          <span
                            key={opt.id}
                            className="rounded bg-slate-800 px-2 py-0.5 text-[11px] text-slate-300"
                          >
                            {opt.name}
                            {opt.required ? ' (obrigatorio)' : ''}
                          </span>
                        ))}
                      </div>
                    )}

                    {canQuickAsk && (
                      <button
                        type="button"
                        onClick={() => onQuickAsk(product.name)}
                        className="mt-2.5 text-xs font-medium text-emerald-400 transition hover:text-emerald-300"
                      >
                        + Perguntar sobre este item no chat
                      </button>
                    )}
                  </li>
                ))}
              </ul>
            </div>
          ))}

        {!loading && catalog && catalog.deliveryZones.length > 0 && (
          <div className="border-t border-slate-800 pt-4">
            <h3 className="text-xs font-semibold tracking-wider text-slate-300 uppercase">
              Taxas de entrega
            </h3>
            <ul className="mt-2 space-y-1 text-xs text-slate-400">
              {catalog.deliveryZones.map((zone) => (
                <li key={zone.id} className="flex items-center justify-between">
                  <span>{zone.name}</span>
                  <span className="font-medium text-slate-200">
                    {brlFormatter.format(Number(zone.fee))}
                  </span>
                </li>
              ))}
            </ul>
          </div>
        )}
      </div>
    </aside>
  );
}
