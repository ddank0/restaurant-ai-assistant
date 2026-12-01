import { useCallback, useEffect, useState, type FormEvent } from 'react';
import type { Category, DeliveryZone, Product } from '@restaurant-ai/contracts';
import {
  addProductOption,
  createCategory,
  createDeliveryZone,
  createProduct,
  deleteCategory,
  deleteProduct,
  listCategories,
  listDeliveryZones,
  listProducts,
  updateCategory,
  updateProductAvailability,
} from '../api/adminApi';

interface CatalogTabProps {
  tenantId: string;
}

export function CatalogTab({ tenantId }: CatalogTabProps) {
  const [categories, setCategories] = useState<Category[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [zones, setZones] = useState<DeliveryZone[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [catName, setCatName] = useState('');
  const [catDescription, setCatDescription] = useState('');

  const [prodCategoryId, setProdCategoryId] = useState('');
  const [prodName, setProdName] = useState('');
  const [prodDescription, setProdDescription] = useState('');
  const [prodPrice, setProdPrice] = useState('');

  const [optionProductId, setOptionProductId] = useState('');
  const [optionName, setOptionName] = useState('');
  const [optionRequired, setOptionRequired] = useState(false);
  const [optionItemName, setOptionItemName] = useState('');
  const [optionItemPrice, setOptionItemPrice] = useState('0');

  const [zoneName, setZoneName] = useState('');
  const [zoneFee, setZoneFee] = useState('');

  const [busy, setBusy] = useState(false);

  const loadCatalog = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [catList, prodList, zoneList] = await Promise.all([
        listCategories(tenantId),
        listProducts(tenantId),
        listDeliveryZones(tenantId),
      ]);
      setCategories(catList);
      setProducts(prodList);
      setZones(zoneList);
      setProdCategoryId((prev) =>
        prev && catList.some((c) => c.id === prev) ? prev : (catList[0]?.id ?? ''),
      );
      setOptionProductId((prev) =>
        prev && prodList.some((p) => p.id === prev) ? prev : (prodList[0]?.id ?? ''),
      );
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Falha ao carregar cardapio.');
    } finally {
      setLoading(false);
    }
  }, [tenantId]);

  useEffect(() => {
    void loadCatalog();
  }, [loadCatalog]);

  const handleCreateCategory = async (event: FormEvent) => {
    event.preventDefault();
    if (!catName.trim()) return;
    setBusy(true);
    setError(null);
    try {
      await createCategory(tenantId, {
        name: catName.trim(),
        description: catDescription.trim() || undefined,
        sortOrder: categories.length + 1,
      });
      setCatName('');
      setCatDescription('');
      await loadCatalog();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao criar categoria.');
    } finally {
      setBusy(false);
    }
  };

  const handleToggleCategory = async (category: Category) => {
    setBusy(true);
    setError(null);
    try {
      await updateCategory(tenantId, category.id, { active: !category.active });
      await loadCatalog();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao atualizar categoria.');
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteCategory = async (categoryId: string) => {
    setBusy(true);
    setError(null);
    try {
      await deleteCategory(tenantId, categoryId);
      await loadCatalog();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao excluir categoria.');
    } finally {
      setBusy(false);
    }
  };

  const handleCreateProduct = async (event: FormEvent) => {
    event.preventDefault();
    if (!prodCategoryId || !prodName.trim() || !prodPrice) return;
    setBusy(true);
    setError(null);
    try {
      await createProduct(tenantId, {
        categoryId: prodCategoryId,
        name: prodName.trim(),
        description: prodDescription.trim() || undefined,
        price: Number(prodPrice),
        available: true,
      });
      setProdName('');
      setProdDescription('');
      setProdPrice('');
      await loadCatalog();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao criar produto.');
    } finally {
      setBusy(false);
    }
  };

  const handleToggleProduct = async (product: Product) => {
    setBusy(true);
    setError(null);
    try {
      await updateProductAvailability(tenantId, product.id, !product.available);
      await loadCatalog();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao alterar disponibilidade.');
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteProduct = async (productId: string) => {
    setBusy(true);
    setError(null);
    try {
      await deleteProduct(tenantId, productId);
      await loadCatalog();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao excluir produto.');
    } finally {
      setBusy(false);
    }
  };

  const handleAddOption = async (event: FormEvent) => {
    event.preventDefault();
    if (!optionProductId || !optionName.trim() || !optionItemName.trim()) return;
    setBusy(true);
    setError(null);
    try {
      await addProductOption(tenantId, optionProductId, {
        name: optionName.trim(),
        required: optionRequired,
        minSelections: optionRequired ? 1 : 0,
        maxSelections: 1,
        items: [
          {
            name: optionItemName.trim(),
            priceDelta: Number(optionItemPrice || 0),
            available: true,
          },
        ],
      });
      setOptionName('');
      setOptionItemName('');
      setOptionItemPrice('0');
      await loadCatalog();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao adicionar opcional.');
    } finally {
      setBusy(false);
    }
  };

  const handleCreateZone = async (event: FormEvent) => {
    event.preventDefault();
    if (!zoneName.trim() || zoneFee === '') return;
    setBusy(true);
    setError(null);
    try {
      await createDeliveryZone(tenantId, {
        name: zoneName.trim(),
        fee: Number(zoneFee),
        active: true,
      });
      setZoneName('');
      setZoneFee('');
      await loadCatalog();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao criar zona de entrega.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-xl font-semibold text-white">Gestao do Cardapio</h2>
        <p className="text-sm text-slate-400">
          Gerencie categorias, produtos, adicionais/opcoes e zonas de entrega do restaurante.
        </p>
      </div>

      {error && (
        <div className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">
          {error}
        </div>
      )}

      {loading ? (
        <div className="rounded-2xl border border-slate-800 bg-slate-900/60 p-6 text-sm text-slate-400">
          Carregando cardapio...
        </div>
      ) : (
        <div className="grid gap-6 lg:grid-cols-2">
          {/* Categorias */}
          <section className="space-y-4 rounded-2xl border border-slate-800 bg-slate-900/70 p-5">
            <h3 className="text-sm font-semibold text-white">Categorias ({categories.length})</h3>
            <form onSubmit={handleCreateCategory} className="grid gap-2 sm:grid-cols-12">
              <input
                type="text"
                required
                minLength={2}
                value={catName}
                onChange={(e) => setCatName(e.target.value)}
                placeholder="Nome da categoria"
                className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white sm:col-span-5"
              />
              <input
                type="text"
                value={catDescription}
                onChange={(e) => setCatDescription(e.target.value)}
                placeholder="Descricao (opcional)"
                className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white sm:col-span-4"
              />
              <button
                type="submit"
                disabled={busy}
                className="rounded-xl bg-emerald-500 px-3 py-2 text-xs font-semibold text-slate-950 hover:bg-emerald-400 disabled:opacity-50 sm:col-span-3"
              >
                Adicionar
              </button>
            </form>

            <ul className="space-y-2">
              {categories.map((cat) => (
                <li
                  key={cat.id}
                  className="flex items-center justify-between gap-2 rounded-xl border border-slate-800 bg-slate-950/60 px-3 py-2 text-xs"
                >
                  <div>
                    <span className="font-semibold text-white">{cat.name}</span>
                    <span
                      className={`ml-2 rounded-full px-2 py-0.5 text-[10px] ${
                        cat.active
                          ? 'bg-emerald-500/20 text-emerald-300'
                          : 'bg-slate-800 text-slate-400'
                      }`}
                    >
                      {cat.active ? 'Ativa' : 'Inativa'}
                    </span>
                  </div>
                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void handleToggleCategory(cat)}
                      className="rounded-lg border border-slate-700 px-2 py-1 text-[11px] text-slate-200 hover:bg-slate-800"
                    >
                      {cat.active ? 'Desativar' : 'Ativar'}
                    </button>
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void handleDeleteCategory(cat.id)}
                      className="rounded-lg border border-rose-500/30 px-2 py-1 text-[11px] text-rose-300 hover:bg-rose-500/10"
                    >
                      Excluir
                    </button>
                  </div>
                </li>
              ))}
            </ul>
          </section>

          {/* Zonas de entrega */}
          <section className="space-y-4 rounded-2xl border border-slate-800 bg-slate-900/70 p-5">
            <h3 className="text-sm font-semibold text-white">Zonas de entrega ({zones.length})</h3>
            <form onSubmit={handleCreateZone} className="grid gap-2 sm:grid-cols-12">
              <input
                type="text"
                required
                minLength={2}
                value={zoneName}
                onChange={(e) => setZoneName(e.target.value)}
                placeholder="Bairro ou regiao"
                className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white sm:col-span-6"
              />
              <input
                type="number"
                step="0.01"
                min="0"
                required
                value={zoneFee}
                onChange={(e) => setZoneFee(e.target.value)}
                placeholder="Taxa (R$)"
                className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white sm:col-span-3"
              />
              <button
                type="submit"
                disabled={busy}
                className="rounded-xl bg-emerald-500 px-3 py-2 text-xs font-semibold text-slate-950 hover:bg-emerald-400 disabled:opacity-50 sm:col-span-3"
              >
                Criar zona
              </button>
            </form>

            <ul className="space-y-2">
              {zones.map((zone) => (
                <li
                  key={zone.id}
                  className="flex items-center justify-between rounded-xl border border-slate-800 bg-slate-950/60 px-3 py-2 text-xs"
                >
                  <span className="font-medium text-white">{zone.name}</span>
                  <span className="text-emerald-300">R$ {Number(zone.fee).toFixed(2)}</span>
                </li>
              ))}
            </ul>
          </section>

          {/* Produtos */}
          <section className="space-y-4 rounded-2xl border border-slate-800 bg-slate-900/70 p-5 lg:col-span-2">
            <h3 className="text-sm font-semibold text-white">Produtos ({products.length})</h3>

            <form onSubmit={handleCreateProduct} className="grid gap-2 sm:grid-cols-12">
              <select
                required
                value={prodCategoryId}
                onChange={(e) => setProdCategoryId(e.target.value)}
                className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white sm:col-span-3"
              >
                <option value="">Selecione a categoria</option>
                {categories.map((cat) => (
                  <option key={cat.id} value={cat.id}>
                    {cat.name}
                  </option>
                ))}
              </select>
              <input
                type="text"
                required
                minLength={2}
                value={prodName}
                onChange={(e) => setProdName(e.target.value)}
                placeholder="Nome do produto"
                className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white sm:col-span-3"
              />
              <input
                type="text"
                value={prodDescription}
                onChange={(e) => setProdDescription(e.target.value)}
                placeholder="Descricao"
                className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white sm:col-span-3"
              />
              <input
                type="number"
                step="0.01"
                min="0"
                required
                value={prodPrice}
                onChange={(e) => setProdPrice(e.target.value)}
                placeholder="Preco (R$)"
                className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white sm:col-span-2"
              />
              <button
                type="submit"
                disabled={busy || categories.length === 0}
                className="rounded-xl bg-emerald-500 px-3 py-2 text-xs font-semibold text-slate-950 hover:bg-emerald-400 disabled:opacity-50 sm:col-span-1"
              >
                Criar
              </button>
            </form>

            <div className="grid gap-3 md:grid-cols-2">
              {products.map((prod) => (
                <div
                  key={prod.id}
                  className="rounded-xl border border-slate-800 bg-slate-950/60 p-3.5 text-xs"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="font-semibold text-white">{prod.name}</p>
                      <p className="text-[11px] text-slate-400">
                        {prod.categoryName} - R$ {Number(prod.price).toFixed(2)}
                      </p>
                      {prod.description && (
                        <p className="mt-1 text-slate-400">{prod.description}</p>
                      )}
                      {prod.options.length > 0 && (
                        <p className="mt-1 text-[11px] text-indigo-300">
                          Opcoes: {prod.options.map((opt) => opt.name).join(', ')}
                        </p>
                      )}
                    </div>
                    <div className="flex shrink-0 items-center gap-1.5">
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => void handleToggleProduct(prod)}
                        className={`rounded-lg px-2 py-1 text-[11px] font-medium ${
                          prod.available
                            ? 'border border-emerald-500/40 bg-emerald-500/10 text-emerald-300'
                            : 'border border-amber-500/40 bg-amber-500/10 text-amber-300'
                        }`}
                      >
                        {prod.available ? 'Disponivel' : 'Indisponivel'}
                      </button>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => void handleDeleteProduct(prod.id)}
                        className="rounded-lg border border-rose-500/30 px-2 py-1 text-[11px] text-rose-300 hover:bg-rose-500/10"
                      >
                        Excluir
                      </button>
                    </div>
                  </div>
                </div>
              ))}
            </div>
          </section>

          {/* Opcoes / Adicionais */}
          <section className="space-y-4 rounded-2xl border border-slate-800 bg-slate-900/70 p-5 lg:col-span-2">
            <h3 className="text-sm font-semibold text-white">Adicionar opcao / adicional</h3>
            <form onSubmit={handleAddOption} className="grid gap-2 sm:grid-cols-12">
              <select
                required
                value={optionProductId}
                onChange={(e) => setOptionProductId(e.target.value)}
                className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white sm:col-span-3"
              >
                <option value="">Selecione o produto</option>
                {products.map((prod) => (
                  <option key={prod.id} value={prod.id}>
                    {prod.name}
                  </option>
                ))}
              </select>
              <input
                type="text"
                required
                minLength={2}
                value={optionName}
                onChange={(e) => setOptionName(e.target.value)}
                placeholder="Grupo (ex: Borda)"
                className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white sm:col-span-3"
              />
              <input
                type="text"
                required
                value={optionItemName}
                onChange={(e) => setOptionItemName(e.target.value)}
                placeholder="Item (ex: Catupiry)"
                className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white sm:col-span-2"
              />
              <input
                type="number"
                step="0.01"
                min="0"
                required
                value={optionItemPrice}
                onChange={(e) => setOptionItemPrice(e.target.value)}
                placeholder="Adicional R$"
                className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white sm:col-span-2"
              />
              <label className="flex items-center gap-1.5 text-xs text-slate-300 sm:col-span-1">
                <input
                  type="checkbox"
                  checked={optionRequired}
                  onChange={(e) => setOptionRequired(e.target.checked)}
                />
                Obrig.
              </label>
              <button
                type="submit"
                disabled={busy || products.length === 0}
                className="rounded-xl bg-indigo-500 px-3 py-2 text-xs font-semibold text-white hover:bg-indigo-400 disabled:opacity-50 sm:col-span-1"
              >
                Salvar
              </button>
            </form>
          </section>
        </div>
      )}
    </div>
  );
}
