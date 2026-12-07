"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { useState } from "react";
import { Package, ShoppingCart, Loader2 } from "lucide-react";
import { ProductGallery } from "@/components/ProductGallery";
import { cartApi, catalogApi, usersApi } from "@/lib/api";

export default function ProductDetailPage() {
  const params = useParams<{ id: string }>();
  const router = useRouter();
  const queryClient = useQueryClient();
  const [addedToCart, setAddedToCart] = useState(false);

  const userQuery = useQuery({
    queryKey: ["users", "me"],
    queryFn: usersApi.getMe,
    retry: false,
  });
  const user = userQuery.data ?? null;

  const cartQuery = useQuery({
    queryKey: ["cart"],
    queryFn: cartApi.getCart,
    enabled: Boolean(user),
    retry: false,
  });

  const cartCount =
    cartQuery.data?.totalItems ??
    cartQuery.data?.items.reduce((sum, item) => sum + item.quantity, 0) ??
    0;

  const productQuery = useQuery({
    queryKey: ["catalog", "product", params.id],
    queryFn: () => catalogApi.getProduct(params.id),
    enabled: Boolean(params.id),
  });

  const addToCartMutation = useMutation({
    mutationFn: (productId: string) => cartApi.setItem(productId, 1),
    onSuccess: () => {
      setAddedToCart(true);
      queryClient.invalidateQueries({ queryKey: ["cart"] });
    },
  });

  const handleAddToCart = () => {
    if (!user) {
      router.push("/login");
      return;
    }
    if (productQuery.data) {
      addToCartMutation.mutate(productQuery.data.id);
    }
  };

  return (
    <div className="min-h-screen bg-[#f5f5f5]">
      <header className="bg-[#221f1f] text-white px-4 py-3">
        <div className="max-w-6xl mx-auto flex items-center justify-between gap-4">
          <Link href="/" className="font-bold text-lg text-[#00a046]">
            BOX <span className="text-white">Spring Box</span>
          </Link>
          <div className="flex items-center gap-4 text-sm">
            {user && (
              <Link
                href="/orders"
                className="flex items-center gap-1.5 text-gray-300 hover:text-white"
              >
                <Package className="w-4 h-4" />
                Мої замовлення
              </Link>
            )}
            <Link
              href="/cart"
              className="relative p-1.5 rounded hover:bg-white/10"
              title="Кошик"
            >
              <ShoppingCart className="w-5 h-5" />
              {user && cartCount > 0 && (
                <span className="absolute -top-1 -right-1 min-w-[18px] h-[18px] px-1 rounded-full bg-[#00a046] text-white text-[11px] font-bold flex items-center justify-center">
                  {cartCount}
                </span>
              )}
            </Link>
            <Link href="/" className="text-gray-300 hover:text-white">
              ← До каталогу
            </Link>
          </div>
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

              <div className="flex flex-wrap items-center gap-3">
                <button
                  type="button"
                  disabled={
                    productQuery.data.stockQuantity <= 0 ||
                    addToCartMutation.isPending
                  }
                  onClick={handleAddToCart}
                  className="px-6 py-3 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white font-medium text-sm flex items-center gap-2 disabled:opacity-50"
                >
                  {addToCartMutation.isPending ? (
                    <Loader2 className="w-4 h-4 animate-spin" />
                  ) : (
                    <ShoppingCart className="w-4 h-4" />
                  )}
                  {addToCartMutation.isPending ? "Додавання..." : "В кошик"}
                </button>
                {addedToCart && (
                  <Link
                    href="/cart"
                    className="text-sm font-medium text-[#00a046] hover:underline"
                  >
                    Додано! Перейти до кошика →
                  </Link>
                )}
              </div>
              {addToCartMutation.error && (
                <p className="text-sm text-red-600">
                  {addToCartMutation.error.message}
                </p>
              )}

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
