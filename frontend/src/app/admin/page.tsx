"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { apiFetch, Role, UserProfile } from "@/lib/api";

export default function AdminPage() {
  const [users, setUsers] = useState<UserProfile[]>([]);
  const [error, setError] = useState<string | null>(null);

  const loadUsers = () => {
    apiFetch<{ content: UserProfile[] }>("/admin/users")
      .then((res) => setUsers(res.content))
      .catch((e) => setError(e instanceof Error ? e.message : "Потрібна роль ADMIN"));
  };

  useEffect(() => {
    loadUsers();
  }, []);

  const changeRole = async (id: string, role: Role) => {
    try {
      await apiFetch(`/admin/users/${id}/role`, {
        method: "PATCH",
        body: JSON.stringify({ role }),
      });
      loadUsers();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Помилка зміни ролі");
    }
  };

  return (
    <div className="max-w-4xl mx-auto p-6">
      <Link href="/" className="text-sm text-[#00a046] hover:underline">
        ← На головну
      </Link>
      <div className="mt-4 bg-white rounded-xl border border-gray-200 p-6">
        <h1 className="text-xl font-bold mb-4">Адмін-панель (RBAC)</h1>
        {error && <p className="text-sm text-red-600 mb-3">{error}</p>}
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="border-b text-gray-500">
              <tr>
                <th className="py-2">Email</th>
                <th className="py-2">Ім&apos;я</th>
                <th className="py-2">Роль</th>
                <th className="py-2">Дія</th>
              </tr>
            </thead>
            <tbody>
              {users.map((u) => (
                <tr key={u.id} className="border-b last:border-0">
                  <td className="py-2">{u.email}</td>
                  <td className="py-2">{u.fullName || "—"}</td>
                  <td className="py-2 font-medium">{u.role}</td>
                  <td className="py-2">
                    <select
                      value={u.role}
                      onChange={(e) => changeRole(u.id, e.target.value as Role)}
                      className="border border-gray-300 rounded px-2 py-1 text-xs bg-white"
                    >
                      <option value="BUYER">BUYER</option>
                      <option value="SELLER">SELLER</option>
                      <option value="ADMIN">ADMIN</option>
                    </select>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
