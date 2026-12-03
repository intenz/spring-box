"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useEffect, useState } from "react";
import { usersApi } from "@/lib/api";

export default function ProfilePage() {
  const queryClient = useQueryClient();
  const [fullName, setFullName] = useState("");

  const profileQuery = useQuery({
    queryKey: ["users", "me"],
    queryFn: usersApi.getMe,
  });

  useEffect(() => {
    if (profileQuery.data) {
      setFullName(profileQuery.data.fullName ?? "");
    }
  }, [profileQuery.data]);

  const updateMutation = useMutation({
    mutationFn: usersApi.updateMe,
    onSuccess: (updated) => {
      queryClient.setQueryData(["users", "me"], updated);
    },
  });

  const handleSave = (e: React.FormEvent) => {
    e.preventDefault();
    updateMutation.mutate(fullName);
  };

  return (
    <div className="max-w-2xl mx-auto p-6">
      <Link href="/" className="text-sm text-[#00a046] hover:underline">
        ← На головну
      </Link>
      <div className="mt-4 bg-white rounded-xl border border-gray-200 p-6">
        <h1 className="text-xl font-bold mb-4">Мій профіль</h1>
        {profileQuery.isLoading && <p className="text-sm text-gray-500">Завантаження...</p>}
        {profileQuery.error && (
          <p className="text-sm text-red-600 mb-3">{profileQuery.error.message}</p>
        )}
        {updateMutation.error && (
          <p className="text-sm text-red-600 mb-3">{updateMutation.error.message}</p>
        )}
        {updateMutation.isSuccess && (
          <p className="text-sm text-[#00a046] mb-3">Профіль оновлено</p>
        )}
        {profileQuery.data && (
          <form onSubmit={handleSave} className="space-y-4">
            <div className="text-sm text-gray-600">
              Email: <strong>{profileQuery.data.email}</strong> · Роль:{" "}
              <strong className="text-[#00a046]">{profileQuery.data.role}</strong>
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
              disabled={updateMutation.isPending}
              className="px-4 py-2 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white text-sm font-medium disabled:opacity-50"
            >
              {updateMutation.isPending ? "Збереження..." : "Зберегти"}
            </button>
          </form>
        )}
      </div>
    </div>
  );
}
