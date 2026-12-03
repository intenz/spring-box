"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { apiFetch, UserProfile } from "@/lib/api";

export default function ProfilePage() {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [fullName, setFullName] = useState("");
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    apiFetch<UserProfile>("/users/me")
      .then((u) => {
        setUser(u);
        setFullName(u.fullName ?? "");
      })
      .catch((e) => setError(e instanceof Error ? e.message : "Необхідна авторизація"));
  }, []);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setMessage(null);
    setError(null);
    try {
      const updated = await apiFetch<UserProfile>("/users/me", {
        method: "PATCH",
        body: JSON.stringify({ fullName }),
      });
      setUser(updated);
      setMessage("Профіль оновлено");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Помилка оновлення");
    }
  };

  return (
    <div className="max-w-2xl mx-auto p-6">
      <Link href="/" className="text-sm text-[#00a046] hover:underline">
        ← На головну
      </Link>
      <div className="mt-4 bg-white rounded-xl border border-gray-200 p-6">
        <h1 className="text-xl font-bold mb-4">Мій профіль</h1>
        {error && <p className="text-sm text-red-600 mb-3">{error}</p>}
        {message && <p className="text-sm text-[#00a046] mb-3">{message}</p>}
        {user && (
          <form onSubmit={handleSave} className="space-y-4">
            <div className="text-sm text-gray-600">
              Email: <strong>{user.email}</strong> · Роль:{" "}
              <strong className="text-[#00a046]">{user.role}</strong>
            </div>
            <div>
              <label className="block text-sm font-medium mb-1">Повне ім&apos;я</label>
              <input
                type="text"
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm"
              />
            </div>
            <button
              type="submit"
              className="px-4 py-2 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white text-sm font-medium"
            >
              Зберегти
            </button>
          </form>
        )}
      </div>
    </div>
  );
}
