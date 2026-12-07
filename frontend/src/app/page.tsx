"use client";

import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Search, ShoppingCart, User, Shield, Store, LogOut, Package, Loader2, Check } from "lucide-react";
import { authApi, cartApi, catalogApi, ProductSort, usersApi } from "@/lib/api";

export default function HomePage() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const [selectedCategoryId, setSelectedCategoryId] = useState<string | undefined>();
  const [searchInput, setSearchInput] = useState("");
  const [searchQuery, setSearchQuery] = useState<string | undefined>();
  const [minPriceInput, setMinPriceInput] = useState("");
  const [maxPriceInput, setMaxPriceInput] = useState("");
  const [inStockOnly, setInStockOnly] = useState(false);
  const [sort, setSort] = useState<ProductSort>("newest");
  const [recentlyAddedId, setRecentlyAddedId] = useState<string | null>(null);
  const [cartToast, setCartToast] = useState<{ text: string; isError?: boolean } | null>(null);

  useEffect(() => {
    const timer = setTimeout(() => {
      const trimmed = searchInput.trim() || undefined;
      setSearchQuery(trimmed);
      if (!trimmed) {
        setSort((prev) => (prev === "relevance" ? "newest" : prev));
      }
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput]);

  const parsedMinPrice =
    minPriceInput.trim() !== "" && !Number.isNaN(Number(minPriceInput))
      ? Number(minPriceInput)
      : undefined;
  const parsedMaxPrice =
    maxPriceInput.trim() !== "" && !Number.isNaN(Number(maxPriceInput))
      ? Number(maxPriceInput)
      : undefined;

  const userQuery = useQuery({
    queryKey: ["users", "me"],
    queryFn: usersApi.getMe,
    retry: false,
  });

  const segmentsQuery = useQuery({
    queryKey: ["catalog", "segments"],
    queryFn: () => catalogApi.listSegments(),
    staleTime: 5 * 60 * 1000,
  });

  const productsQuery = useInfiniteQuery({
    queryKey: [
      "catalog",
      "products",
      selectedCategoryId,
      searchQuery,
      parsedMinPrice,
      parsedMaxPrice,
      inStockOnly,
      sort,
    ],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam }) =>
      catalogApi.listProducts({
        categoryId: selectedCategoryId,
        q: searchQuery,
        minPrice: parsedMinPrice,
        maxPrice: parsedMaxPrice,
        inStock: inStockOnly ? true : undefined,
        sort,
        cursor: pageParam,
      }),
    getNextPageParam: (lastPage) =>
      lastPage.hasNext ? lastPage.nextCursor ?? undefined : undefined,
    staleTime: 60 * 1000,
  });

  const products = productsQuery.data?.pages.flatMap((p) => p.items) ?? [];

  const user = userQuery.data ?? null;

  const cartQuery = useQuery({
    queryKey: ["cart"],
    queryFn: cartApi.getCart,
    enabled: Boolean(user),
    retry: false,
  });

  const cartCount =
    cartQuery.data?.totalItems ??
    cartQuery.data?.items.reduce((sum, item) => sum + item.quantity, 0) ??
    0;

  const addToCartMutation = useMutation({
    mutationFn: (productId: string) => cartApi.setItem(productId, 1),
    onSuccess: (_data, productId) => {
      queryClient.invalidateQueries({ queryKey: ["cart"] });
      setRecentlyAddedId(productId);
      setCartToast({ text: "Товар додано в кошик" });
      setTimeout(() => {
        setRecentlyAddedId((prev) => (prev === productId ? null : prev));
      }, 1500);
      setTimeout(() => {
        setCartToast(null);
      }, 3000);
    },
    onError: (err) => {
      setCartToast({
        text: err instanceof Error ? err.message : "Не вдалося додати товар",
        isError: true,
      });
      setTimeout(() => setCartToast(null), 3500);
    },
  });

  const handleAddToCart = (productId: string) => {
    if (!user) {
      router.push("/login");
      return;
    }
    addToCartMutation.mutate(productId);
  };

  const handleLogout = async () => {
    await authApi.logout();
    window.location.reload();
  };

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = searchInput.trim() || undefined;
    setSearchQuery(trimmed);
    if (!trimmed && sort === "relevance") {
      setSort("newest");
    }
  };

  return (
    <div className="min-h-screen flex flex-col">
      {/* Rozetka-inspired Top Header */}
      <header className="bg-[#221f1f] text-white sticky top-0 z-20">
        <div className="max-w-7xl mx-auto px-4 h-16 flex items-center gap-4">
          <Link href="/" className="text-xl font-bold tracking-tight flex items-center gap-2">
            <span className="bg-[#00a046] px-2.5 py-1 rounded text-white">BOX</span>
            <span>Spring Box</span>
          </Link>

          <form onSubmit={handleSearch} className="flex-1 max-w-2xl mx-2 sm:mx-4 flex">
            <input
              type="text"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Я шукаю..."
              className="w-full px-4 py-2 rounded-l bg-white text-gray-900 text-sm focus:outline-none"
            />
            <button
              type="submit"
              className="bg-[#00a046] hover:bg-[#008a3c] px-5 py-2 rounded-r text-sm font-medium flex items-center gap-1.5"
            >
              <Search className="w-4 h-4" />
              Знайти
            </button>
          </form>

          <nav className="ml-auto flex items-center gap-3 text-sm">
            {user ? (
              <>
                {(user.role === "SELLER" || user.role === "ADMIN") && (
                  <Link
                    href="/seller"
                    className="flex items-center gap-1.5 px-3 py-1.5 rounded bg-white/10 hover:bg-white/20"
                  >
                    <Store className="w-4 h-4" />
                    Кабінет продавця
                  </Link>
                )}
                {user.role === "ADMIN" && (
                  <Link
                    href="/admin"
                    className="flex items-center gap-1.5 px-3 py-1.5 rounded bg-amber-500/20 text-amber-300 hover:bg-amber-500/30"
                  >
                    <Shield className="w-4 h-4" />
                    Адмін
                  </Link>
                )}
                <Link
                  href="/orders"
                  className="flex items-center gap-1.5 px-3 py-1.5 rounded hover:bg-white/10"
                >
                  <Package className="w-4 h-4" />
                  Мої замовлення
                </Link>
                <Link
                  href="/profile"
                  className="flex items-center gap-1.5 px-3 py-1.5 rounded hover:bg-white/10"
                >
                  <User className="w-4 h-4" />
                  {user.fullName || user.email}
                </Link>
                <button
                  onClick={handleLogout}
                  className="p-2 rounded hover:bg-white/10 text-gray-300"
                  title="Вийти"
                >
                  <LogOut className="w-4 h-4" />
                </button>
              </>
            ) : (
              <>
                <Link href="/login" className="px-3 py-1.5 rounded hover:bg-white/10">
                  Увійти
                </Link>
                <Link
                  href="/register"
                  className="px-3 py-1.5 rounded bg-[#00a046] hover:bg-[#008a3c] font-medium"
                >
                  Реєстрація
                </Link>
              </>
            )}
            <Link
              href="/cart"
              className="relative p-2 rounded hover:bg-white/10"
              title="Кошик"
            >
              <ShoppingCart className="w-5 h-5" />
              {user && cartCount > 0 && (
                <span className="absolute -top-1 -right-1 min-w-[18px] h-[18px] px-1 rounded-full bg-[#00a046] text-white text-[11px] font-bold flex items-center justify-center">
                  {cartCount}
                </span>
              )}
            </Link>
          </nav>
        </div>
      </header>

      {/* Main Layout */}
      <main className="max-w-7xl w-full mx-auto px-4 py-6 grid grid-cols-1 md:grid-cols-4 gap-6 flex-1">
        <aside className="bg-white rounded-lg border border-gray-200 p-4 h-fit space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="font-semibold text-gray-800">Каталог товарів</h2>
            {selectedCategoryId && (
              <button
                onClick={() => setSelectedCategoryId(undefined)}
                className="text-xs text-[#00a046] hover:underline"
              >
                Усі
              </button>
            )}
          </div>

          {segmentsQuery.isLoading && (
            <p className="text-xs text-gray-400">Завантаження категорій...</p>
          )}

          {(segmentsQuery.data ?? []).map((seg) => (
            <div key={seg.id} className="space-y-1">
              <div className="text-xs font-semibold uppercase tracking-wide text-gray-400 px-2">
                {seg.name}
              </div>
              <ul className="space-y-1 text-sm text-gray-700">
                {seg.categories.map((cat) => (
                  <li key={cat.id}>
                    <button
                      type="button"
                      onClick={() => setSelectedCategoryId(cat.id)}
                      className={`w-full text-left px-2 py-1.5 rounded transition-colors ${
                        selectedCategoryId === cat.id
                          ? "bg-green-50 text-[#00a046] font-medium"
                          : "hover:bg-green-50 hover:text-[#00a046]"
                      }`}
                    >
                      {cat.name}
                    </button>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </aside>

        <section className="md:col-span-3 space-y-6">
          <div className="bg-gradient-to-r from-[#00a046] to-emerald-600 text-white rounded-xl p-6 shadow-sm">
            <h1 className="text-2xl font-bold mb-1">Spring Box Маркетплейс</h1>
            <p className="text-emerald-50 text-sm">
              Етап 3 активний: Пошук, фільтрація, сортування та cursor-пагінація каталогу.
            </p>
          </div>

          <div className="bg-white rounded-lg border border-gray-200 p-4 flex flex-wrap items-center gap-4">
            <div className="flex items-center gap-2 text-sm">
              <span className="text-gray-600">Ціна, ₴:</span>
              <input
                type="number"
                min={0}
                value={minPriceInput}
                onChange={(e) => setMinPriceInput(e.target.value)}
                placeholder="Від"
                aria-label="Мінімальна ціна"
                className="w-24 px-2.5 py-1.5 border border-gray-300 rounded text-sm focus:outline-none focus:border-[#00a046]"
              />
              <span className="text-gray-400">—</span>
              <input
                type="number"
                min={0}
                value={maxPriceInput}
                onChange={(e) => setMaxPriceInput(e.target.value)}
                placeholder="До"
                aria-label="Максимальна ціна"
                className="w-24 px-2.5 py-1.5 border border-gray-300 rounded text-sm focus:outline-none focus:border-[#00a046]"
              />
            </div>

            <label className="flex items-center gap-2 text-sm text-gray-700 cursor-pointer select-none">
              <input
                type="checkbox"
                checked={inStockOnly}
                onChange={(e) => setInStockOnly(e.target.checked)}
                className="rounded border-gray-300 text-[#00a046] focus:ring-[#00a046]"
              />
              Тільки в наявності
            </label>

            <div className="ml-auto flex items-center gap-2 text-sm">
              <label htmlFor="catalog-sort" className="text-gray-600">
                Сортування:
              </label>
              <select
                id="catalog-sort"
                value={sort}
                onChange={(e) => setSort(e.target.value as ProductSort)}
                className="px-3 py-1.5 border border-gray-300 rounded bg-white text-sm text-gray-800 focus:outline-none focus:border-[#00a046]"
              >
                <option value="newest">За новизною</option>
                <option value="price_asc">Від дешевих до дорогих</option>
                <option value="price_desc">Від дорогих до дешевих</option>
                {searchQuery && <option value="relevance">За релевантністю</option>}
              </select>
            </div>
          </div>

          {productsQuery.isLoading && (
            <div className="bg-white rounded-lg border border-gray-200 p-8 text-center text-gray-500 text-sm">
              Завантаження товарів...
            </div>
          )}

          {productsQuery.error && (
            <div className="bg-red-50 border border-red-200 text-red-700 rounded-lg p-4 text-sm">
              Не вдалося завантажити каталог: {productsQuery.error.message}
            </div>
          )}

          {!productsQuery.isLoading && !productsQuery.error && products.length === 0 && (
            <div className="bg-white rounded-lg border border-gray-200 p-8 text-center text-gray-500 text-sm">
              Товарів за вашим запитом не знайдено.
            </div>
          )}

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            {products.map((product) => {
              const mainPhoto =
                product.media.find((m) => m.isMain) ?? product.media[0];
              return (
                <div
                  key={product.id}
                  className="bg-white rounded-xl border border-gray-200 overflow-hidden hover:shadow-md transition-shadow flex flex-col"
                >
                  <Link
                    href={`/products/${product.id}`}
                    className="aspect-[4/3] bg-gray-50 flex items-center justify-center overflow-hidden"
                  >
                    {mainPhoto ? (
                      <img
                        src={mainPhoto.url}
                        alt={product.title}
                        className="w-full h-full object-cover"
                      />
                    ) : (
                      <span className="text-xs text-gray-400">Без фото</span>
                    )}
                  </Link>
                  <div className="p-4 flex flex-col flex-1 justify-between gap-2">
                    <div>
                      <Link
                        href={`/products/${product.id}`}
                        className="text-sm font-medium text-gray-900 hover:text-[#00a046] line-clamp-2"
                      >
                        {product.title}
                      </Link>
                      {product.media.length > 1 && (
                        <span className="text-xs text-gray-400">
                          {product.media.length} фото/відео
                        </span>
                      )}
                    </div>
                    <div className="flex items-center justify-between pt-2 gap-2">
                      <div>
                        <span className="text-lg font-bold text-gray-900 block">
                          {product.price.toLocaleString("uk-UA")} ₴
                        </span>
                        <span className="text-xs text-[#00a046]">
                          {product.stockQuantity > 0 ? "Є в наявності" : "Немає"}
                        </span>
                      </div>
                      <button
                        type="button"
                        disabled={
                          product.stockQuantity <= 0 ||
                          (addToCartMutation.isPending &&
                            addToCartMutation.variables === product.id)
                        }
                        onClick={() => handleAddToCart(product.id)}
                        className={`px-3 py-1.5 rounded-lg text-white text-xs font-medium flex items-center gap-1.5 disabled:opacity-50 transition-colors ${
                          recentlyAddedId === product.id
                            ? "bg-emerald-700"
                            : "bg-[#00a046] hover:bg-[#008a3c]"
                        }`}
                      >
                        {addToCartMutation.isPending &&
                        addToCartMutation.variables === product.id ? (
                          <>
                            <Loader2 className="w-3.5 h-3.5 animate-spin" />
                            Додаємо...
                          </>
                        ) : recentlyAddedId === product.id ? (
                          <>
                            <Check className="w-3.5 h-3.5" />
                            Додано
                          </>
                        ) : (
                          <>
                            <ShoppingCart className="w-3.5 h-3.5" />
                            Купити
                          </>
                        )}
                      </button>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>

          {productsQuery.hasNextPage && (
            <div className="flex justify-center pt-2">
              <button
                type="button"
                onClick={() => productsQuery.fetchNextPage()}
                disabled={productsQuery.isFetchingNextPage}
                className="px-6 py-2.5 rounded-lg bg-white border border-gray-300 text-sm font-medium text-gray-800 hover:bg-gray-50 disabled:opacity-50"
              >
                {productsQuery.isFetchingNextPage ? "Завантаження..." : "Показати ще"}
              </button>
            </div>
          )}
        </section>
      </main>

      {cartToast && (
        <div
          role="status"
          className={`fixed bottom-5 right-5 z-50 px-4 py-3 rounded-xl shadow-lg border text-sm flex items-center gap-3 ${
            cartToast.isError
              ? "bg-red-50 border-red-200 text-red-800"
              : "bg-[#221f1f] border-gray-700 text-white"
          }`}
        >
          <span>{cartToast.text}</span>
          {!cartToast.isError && (
            <Link
              href="/cart"
              className="text-[#00a046] font-semibold hover:underline"
            >
              Перейти в кошик →
            </Link>
          )}
        </div>
      )}
    </div>
  );
}
