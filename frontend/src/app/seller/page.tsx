"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { sellerApi } from "@/lib/api";

export default function SellerPage() {
  const dashboardQuery = useQuery({
    queryKey: ["seller", "dashboard"],
    queryFn: sellerApi.getDashboard,
  });

  return (
    <div className="max-w-3xl mx-auto p-6">
      <Link href="/" className="text-sm text-[#00a046] hover:underline">
        ← На головну
      </Link>
      <div className="mt-4 bg-white rounded-xl border border-gray-200 p-6">
        <h1 className="text-xl font-bold mb-2">Кабінет продавця</h1>
        {dashboardQuery.isLoading && <p className="text-sm text-gray-500">Завантаження...</p>}
        {dashboardQuery.error && (
          <p className="text-sm text-red-600">{dashboardQuery.error.message}</p>
        )}
        {dashboardQuery.data && (
          <p className="text-sm text-gray-700">
            Статус: <strong className="text-[#00a046]">{dashboardQuery.data.status}</strong> —{" "}
            {dashboardQuery.data.message}
          </p>
        )}
      </div>
    </div>
  );
}
