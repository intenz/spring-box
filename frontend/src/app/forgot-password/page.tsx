"use client";

import { useMutation } from "@tanstack/react-query";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { authApi } from "@/lib/api";

export default function ForgotPasswordPage() {
  const router = useRouter();
  const [step, setStep] = useState<"request" | "reset">("request");
  const [email, setEmail] = useState("");
  const [code, setCode] = useState("");
  const [newPassword, setNewPassword] = useState("");

  const forgotMutation = useMutation({
    mutationFn: authApi.forgotPassword,
    onSuccess: () => {
      setStep("reset");
    },
  });

  const resetMutation = useMutation({
    mutationFn: authApi.resetPassword,
    onSuccess: () => {
      router.push("/login");
    },
  });

  const errorMessage = forgotMutation.error?.message || resetMutation.error?.message;

  return (
    <div className="min-h-screen flex items-center justify-center p-4">
      <div className="w-full max-w-md bg-white rounded-xl border border-gray-200 p-6 shadow-sm">
        <h1 className="text-xl font-bold mb-1">Відновлення пароля</h1>
        <p className="text-sm text-gray-500 mb-6">
          {step === "request"
            ? "Введіть ваш email — ми надішлемо код підтвердження"
            : "Введіть код із пошти та новий пароль"}
        </p>

        {errorMessage && (
          <div className="mb-4 p-3 rounded bg-red-50 text-red-700 text-sm border border-red-200">
            {errorMessage}
          </div>
        )}

        {step === "request" ? (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              forgotMutation.mutate(email);
            }}
            className="space-y-4"
          >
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
            <button
              type="submit"
              disabled={forgotMutation.isPending}
              className="w-full py-2.5 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white font-medium text-sm disabled:opacity-50"
            >
              {forgotMutation.isPending ? "Надсилання..." : "Надіслати код"}
            </button>
          </form>
        ) : (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              resetMutation.mutate({ email, code, newPassword });
            }}
            className="space-y-4"
          >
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
            <div>
              <label className="block text-sm font-medium mb-1">Новий пароль (мін. 8 символів)</label>
              <input
                type="password"
                required
                minLength={8}
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm"
              />
            </div>
            <button
              type="submit"
              disabled={resetMutation.isPending}
              className="w-full py-2.5 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white font-medium text-sm disabled:opacity-50"
            >
              {resetMutation.isPending ? "Збереження..." : "Змінити пароль"}
            </button>
          </form>
        )}

        <p className="text-sm text-gray-600 mt-4 text-center">
          <Link href="/login" className="text-[#00a046] font-medium hover:underline">
            Повернутися до входу
          </Link>
        </p>
      </div>
    </div>
  );
}
