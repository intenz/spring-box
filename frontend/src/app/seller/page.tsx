"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { apiFetch } from "@/lib/api";

export default function SellerPage() {
  const [data, setData] = useState<{ status: string; message: string } | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    apiFetch<{ status: string; message: string }>("/seller/dashboard")
      .then(setData)
      .catch((e) => setError(e instanceof Error ? e.message : "Доступ заборонено"));
  }, []);

  return (
    <div className="max-w-3xl mx-auto p-6">
      <Link href="/" className="text-sm text-[#00a046] hover:underline">
        ← На головну
      </Link>
      <div className="mt-4 bg-white rounded-xl border border-gray-200 p-6">
        <h1 className="text-xl font-bold mb-2">Кабінет продавця</h1>
        {error && <p className="text-sm text-red-600">{error}</p>}
        {data && (
          <p className="text-sm text-gray-700">
            Статус: <strong className="text-[#00a046]">{data.status}</strong> — {data.message}
          </p>
        )}
      </div>
    </div>
  );
}
