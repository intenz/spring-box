"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { useParams } from "next/navigation";
import { ProductGallery } from "@/components/ProductGallery";
import { catalogApi } from "@/lib/api";

export default function ProductDetailPage() {
  const params = useParams<{ id: string }>();

  const productQuery = useQuery({
    queryKey: ["catalog", "product", params.id],
    queryFn: () => catalogApi.getProduct(params.id),
    enabled: Boolean(params.id),
  });

  return (
    <div className="min-h-screen bg-[#f5f5f5]">
      <header className="bg-[#221f1f] text-white px-4 py-3">
        <div className="max-w-6xl mx-auto flex items-center justify-between">
          <Link href="/" className="font-bold text-lg text-[#00a046]">
            BOX <span className="text-white">Spring Box</span>
          </Link>
          <Link href="/" className="text-sm text-gray-300 hover:text-white">
            ← До каталогу
          </Link>
        </div>
      </header>

      <main className="max-w-6xl mx-auto p-4 md:p-6">
        {productQuery.isLoading && (
          <div className="bg-white rounded-xl p-8 text-center text-gray-500">
            Завантаження товару...
          </div>
        )}
        {productQuery.error && (
          <div className="bg-red-50 border border-red-200 text-red-700 rounded-xl p-4">
            {productQuery.error.message}
          </div>
        )}
        {productQuery.data && (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-8 bg-white rounded-xl border border-gray-200 p-6">
            <ProductGallery
              title={productQuery.data.title}
              media={productQuery.data.media}
            />

            <div className="space-y-5">
              <div>
                <span className="inline-block text-xs px-2.5 py-1 rounded-full bg-green-50 text-[#00a046] font-medium mb-2">
                  {productQuery.data.stockQuantity > 0
                    ? `В наявності (${productQuery.data.stockQuantity} шт.)`
                    : "Немає в наявності"}
                </span>
                <h1 className="text-2xl font-bold text-gray-900">
                  {productQuery.data.title}
                </h1>
              </div>

              <div className="text-3xl font-bold text-gray-900">
                {productQuery.data.price.toLocaleString("uk-UA")}{" "}
                <span className="text-lg font-normal text-gray-500">
                  {productQuery.data.currency}
                </span>
              </div>

              {productQuery.data.description && (
                <p className="text-sm text-gray-700 leading-relaxed">
                  {productQuery.data.description}
                </p>
              )}

              {Object.keys(productQuery.data.attributes || {}).length > 0 && (
                <div>
                  <h2 className="text-sm font-semibold text-gray-900 mb-2">
                    Характеристики
                  </h2>
                  <dl className="divide-y divide-gray-100 border border-gray-200 rounded-lg text-sm">
                    {Object.entries(productQuery.data.attributes).map(([k, v]) => (
                      <div key={k} className="grid grid-cols-2 px-3 py-2">
                        <dt className="text-gray-500">{k}</dt>
                        <dd className="font-medium text-gray-900">{v}</dd>
                      </div>
                    ))}
                  </dl>
                </div>
              )}
            </div>
          </div>
        )}
      </main>
    </div>
  );
}
