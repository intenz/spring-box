"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import { Search, ShoppingCart, User, Shield, Store, LogOut } from "lucide-react";
import {
  catalogApi,
  clearStoredTokens,
  getStoredToken,
  usersApi,
} from "@/lib/api";

export default function HomePage() {
  const [selectedCategoryId, setSelectedCategoryId] = useState<string | undefined>();
  const [searchInput, setSearchInput] = useState("");
  const [searchQuery, setSearchQuery] = useState<string | undefined>();

  const hasToken = Boolean(getStoredToken());

  const userQuery = useQuery({
    queryKey: ["users", "me"],
    queryFn: usersApi.getMe,
    enabled: hasToken,
    retry: false,
  });

  const segmentsQuery = useQuery({
    queryKey: ["catalog", "segments"],
    queryFn: catalogApi.listSegments,
  });

  const productsQuery = useQuery({
    queryKey: ["catalog", "products", selectedCategoryId, searchQuery],
    queryFn: () =>
      catalogApi.listProducts({
        categoryId: selectedCategoryId,
        q: searchQuery,
      }),
  });

  const user = userQuery.data ?? null;

  const handleLogout = () => {
    clearStoredTokens();
    window.location.reload();
  };

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault();
    setSearchQuery(searchInput.trim() || undefined);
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

          <form onSubmit={handleSearch} className="flex-1 max-w-2xl mx-4 hidden sm:flex">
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
            <button className="p-2 rounded hover:bg-white/10" title="Кошик (Етап 5)">
              <ShoppingCart className="w-5 h-5" />
            </button>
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
              Етап 2 активний: Catalog Service (:8082), галерея фото/відео (AWS S3 Pre-signed URLs) та Next.js.
            </p>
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

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            {(productsQuery.data?.content ?? []).map((product) => {
              const mainPhoto =
                product.media.find((m) => m.isMain) ?? product.media[0];
              return (
                <Link
                  key={product.id}
                  href={`/products/${product.id}`}
                  className="bg-white rounded-xl border border-gray-200 overflow-hidden hover:shadow-md transition-shadow flex flex-col"
                >
                  <div className="aspect-[4/3] bg-gray-50 flex items-center justify-center overflow-hidden">
                    {mainPhoto ? (
                      <img
                        src={mainPhoto.url}
                        alt={product.title}
                        className="w-full h-full object-cover"
                      />
                    ) : (
                      <span className="text-xs text-gray-400">Без фото</span>
                    )}
                  </div>
                  <div className="p-4 flex flex-col flex-1 justify-between gap-2">
                    <div>
                      <h3 className="text-sm font-medium text-gray-900 line-clamp-2">
                        {product.title}
                      </h3>
                      {product.media.length > 1 && (
                        <span className="text-xs text-gray-400">
                          {product.media.length} фото/відео
                        </span>
                      )}
                    </div>
                    <div className="flex items-center justify-between pt-2">
                      <span className="text-lg font-bold text-gray-900">
                        {product.price.toLocaleString("uk-UA")} ₴
                      </span>
                      <span className="text-xs text-[#00a046]">
                        {product.stockQuantity > 0 ? "Є в наявності" : "Немає"}
                      </span>
                    </div>
                  </div>
                </Link>
              );
            })}
          </div>
        </section>
      </main>
    </div>
  );
}
