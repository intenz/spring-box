"use client";

import { useMutation } from "@tanstack/react-query";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { authApi } from "@/lib/api";

function ConfirmEmailForm() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const [email, setEmail] = useState(searchParams.get("email") ?? "");
  const [code, setCode] = useState("");

  const confirmMutation = useMutation({
    mutationFn: authApi.confirm,
    onSuccess: () => {
      router.push("/login");
    },
  });

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    confirmMutation.mutate({ email, code });
  };

  return (
    <div className="min-h-screen flex items-center justify-center p-4">
      <div className="w-full max-w-md bg-white rounded-xl border border-gray-200 p-6 shadow-sm">
        <h1 className="text-xl font-bold mb-1">Підтвердження Email</h1>
        <p className="text-sm text-gray-500 mb-6">
          Введіть 6-значний код підтвердження з AWS Cognito, надісланий на вашу пошту
        </p>

        {confirmMutation.error && (
          <div className="mb-4 p-3 rounded bg-red-50 text-red-700 text-sm border border-red-200">
            {confirmMutation.error.message}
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
            <label className="block text-sm font-medium mb-1">Код підтвердження</label>
            <input
              type="text"
              required
              value={code}
              onChange={(e) => setCode(e.target.value)}
              placeholder="123456"
              className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm"
            />
          </div>
          <button
            type="submit"
            disabled={confirmMutation.isPending}
            className="w-full py-2.5 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white font-medium text-sm disabled:opacity-50"
          >
            {confirmMutation.isPending ? "Перевірка..." : "Підтвердити"}
          </button>
        </form>

        <p className="text-sm text-gray-600 mt-4 text-center">
          <Link href="/login" className="text-[#00a046] font-medium hover:underline">
            Повернутися до входу
          </Link>
        </p>
      </div>
    </div>
  );
}

export default function ConfirmPage() {
  return (
    <Suspense fallback={<div className="p-6 text-center text-sm">Завантаження...</div>}>
      <ConfirmEmailForm />
    </Suspense>
  );
}
