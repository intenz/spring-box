"use client";

import { useMutation } from "@tanstack/react-query";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { authApi, setStoredTokens } from "@/lib/api";

export default function LoginPage() {
  const router = useRouter();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");

  const loginMutation = useMutation({
    mutationFn: authApi.login,
    onSuccess: (tokens) => {
      setStoredTokens(tokens);
      router.push("/profile");
    },
  });

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    loginMutation.mutate({ email, password });
  };

  return (
    <div className="min-h-screen flex items-center justify-center p-4">
      <div className="w-full max-w-md bg-white rounded-xl border border-gray-200 p-6 shadow-sm">
        <h1 className="text-xl font-bold mb-1">Вхід у Spring Box</h1>
        <p className="text-sm text-gray-500 mb-6">Введіть email та пароль</p>

        {loginMutation.error && (
          <div className="mb-4 p-3 rounded bg-red-50 text-red-700 text-sm border border-red-200">
            {loginMutation.error.message}
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-sm font-medium mb-1">Email</label>
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm"
            />
          </div>
          <div>
            <label className="block text-sm font-medium mb-1">Пароль</label>
            <input
              type="password"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm"
            />
          </div>
          <button
            type="submit"
            disabled={loginMutation.isPending}
            className="w-full py-2.5 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white font-medium text-sm disabled:opacity-50"
          >
            {loginMutation.isPending ? "Вхід..." : "Увійти"}
          </button>
        </form>

        <div className="flex items-center justify-between text-sm text-gray-600 mt-4">
          <Link href="/forgot-password" className="text-[#00a046] hover:underline">
            Забули пароль?
          </Link>
          <Link href="/register" className="text-[#00a046] font-medium hover:underline">
            Зареєструватися
          </Link>
        </div>
      </div>
    </div>
  );
}
