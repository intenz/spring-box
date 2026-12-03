"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Search, ShoppingCart, User, Shield, Store, LogOut } from "lucide-react";
import { apiFetch, clearStoredTokens, getStoredToken, UserProfile } from "@/lib/api";

const DEMO_CATEGORIES = [
  "Ноутбуки та комп'ютери",
  "Смартфони, ТВ і електроніка",
  "Товари для геймерів",
  "Побутова техніка",
  "Товари для дому",
];

export default function HomePage() {
  const [user, setUser] = useState<UserProfile | null>(null);

  useEffect(() => {
    if (!getStoredToken()) return;
    apiFetch<UserProfile>("/users/me")
      .then(setUser)
      .catch(() => clearStoredTokens());
  }, []);

  const handleLogout = () => {
    clearStoredTokens();
    setUser(null);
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

          <div className="flex-1 max-w-2xl mx-4 hidden sm:flex">
            <input
              type="text"
              placeholder="Я шукаю..."
              className="w-full px-4 py-2 rounded-l bg-white text-gray-900 text-sm focus:outline-none"
            />
            <button className="bg-[#00a046] hover:bg-[#008a3c] px-5 py-2 rounded-r text-sm font-medium flex items-center gap-1.5">
              <Search className="w-4 h-4" />
              Знайти
            </button>
          </div>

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
        <aside className="bg-white rounded-lg border border-gray-200 p-4 h-fit">
          <h2 className="font-semibold text-gray-800 mb-3">Каталог (Етап 2)</h2>
          <ul className="space-y-2 text-sm text-gray-600">
            {DEMO_CATEGORIES.map((cat) => (
              <li
                key={cat}
                className="px-2 py-1.5 rounded hover:bg-green-50 hover:text-[#00a046] cursor-pointer"
              >
                {cat}
              </li>
            ))}
          </ul>
        </aside>

        <section className="md:col-span-3 space-y-6">
          <div className="bg-gradient-to-r from-[#00a046] to-emerald-600 text-white rounded-xl p-6 shadow-sm">
            <h1 className="text-2xl font-bold mb-2">Ласкаво просимо до Spring Box</h1>
            <p className="text-emerald-50 text-sm">
              Етап 1 активний: API Gateway (:8080), Auth Service (:8081), RBAC (BUYER / SELLER / ADMIN) та Next.js.
            </p>
          </div>

          <div className="bg-white rounded-lg border border-gray-200 p-6">
            <h3 className="font-semibold text-gray-800 mb-2">Статус сесії</h3>
            {user ? (
              <p className="text-sm text-gray-600">
                Ви увійшли як <strong>{user.email}</strong> з роллю{" "}
                <span className="inline-block px-2 py-0.5 rounded bg-green-100 text-[#00a046] font-semibold">
                  {user.role}
                </span>
                .
              </p>
            ) : (
              <p className="text-sm text-gray-600">
                Ви не авторизовані. Увійдіть або зареєструйтесь як покупець чи продавець, щоб протестувати RBAC.
              </p>
            )}
          </div>
        </section>
      </main>
    </div>
  );
}
