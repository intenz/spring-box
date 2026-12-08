"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { adminApi, Role } from "@/lib/api";
import { CategoryManagementSection } from "@/components/admin/CategoryManagementSection";

export default function AdminPage() {
  const queryClient = useQueryClient();

  const usersQuery = useQuery({
    queryKey: ["admin", "users"],
    queryFn: adminApi.listUsers,
  });

  const roleMutation = useMutation({
    mutationFn: ({ id, role }: { id: string; role: Role }) =>
      adminApi.updateRole(id, role),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["admin", "users"] });
    },
  });

  const errorMessage = usersQuery.error?.message || roleMutation.error?.message;

  return (
    <div className="max-w-5xl mx-auto p-6 space-y-6">
      <Link href="/" className="text-sm text-[#00a046] hover:underline inline-block">
        ← На головну
      </Link>
      <div className="bg-white rounded-xl border border-gray-200 p-6">
        <h1 className="text-xl font-bold mb-4">Адмін-панель (RBAC)</h1>
        {usersQuery.isLoading && <p className="text-sm text-gray-500 mb-3">Завантаження...</p>}
        {errorMessage && <p className="text-sm text-red-600 mb-3">{errorMessage}</p>}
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
              {(usersQuery.data?.content ?? []).map((u) => (
                <tr key={u.id} className="border-b last:border-0">
                  <td className="py-2">{u.email}</td>
                  <td className="py-2">{u.fullName || "—"}</td>
                  <td className="py-2 font-medium">{u.role}</td>
                  <td className="py-2">
                    <select
                      value={u.role}
                      disabled={roleMutation.isPending}
                      onChange={(e) =>
                        roleMutation.mutate({ id: u.id, role: e.target.value as Role })
                      }
                      className="border border-gray-300 rounded px-2 py-1 text-xs bg-white disabled:opacity-50"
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

      <CategoryManagementSection />
    </div>
  );
}
