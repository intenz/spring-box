"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { Minus, Plus, ShoppingBag, Trash2 } from "lucide-react";
import { cartApi } from "@/lib/api";

export default function CartPage() {
  const queryClient = useQueryClient();

  const cartQuery = useQuery({
    queryKey: ["cart"],
    queryFn: cartApi.getCart,
    retry: false,
  });

  const setItemMutation = useMutation({
    mutationFn: ({ productId, quantity }: { productId: string; quantity: number }) =>
      cartApi.setItem(productId, quantity),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["cart"] });
    },
  });

  const removeItemMutation = useMutation({
    mutationFn: (productId: string) => cartApi.removeItem(productId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["cart"] });
    },
  });

  const clearCartMutation = useMutation({
    mutationFn: cartApi.clearCart,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["cart"] });
    },
  });

  const items = cartQuery.data?.items ?? [];
  const totalAmount =
    cartQuery.data?.totalAmount ??
    items.reduce((sum, item) => sum + item.lineTotal, 0);
  const currency = cartQuery.data?.currency ?? "UAH";
  const isMutating =
    setItemMutation.isPending ||
    removeItemMutation.isPending ||
    clearCartMutation.isPending;

  return (
    <div className="min-h-screen bg-[#f5f5f5]">
      <header className="bg-[#221f1f] text-white px-4 py-3">
        <div className="max-w-5xl mx-auto flex items-center justify-between">
          <Link href="/" className="font-bold text-lg text-[#00a046]">
            BOX <span className="text-white">Spring Box</span>
          </Link>
          <div className="flex items-center gap-4 text-sm">
            <Link href="/orders" className="text-gray-300 hover:text-white">
              Мої замовлення
            </Link>
            <Link href="/" className="text-gray-300 hover:text-white">
              ← До каталогу
            </Link>
          </div>
        </div>
      </header>

      <main className="max-w-5xl mx-auto p-4 md:p-6 space-y-6">
        <div className="flex items-center justify-between">
          <h1 className="text-2xl font-bold text-gray-900">Кошик</h1>
          {items.length > 0 && (
            <button
              type="button"
              disabled={isMutating}
              onClick={() => clearCartMutation.mutate()}
              className="text-sm text-gray-500 hover:text-red-600 disabled:opacity-50"
            >
              Очистити кошик
            </button>
          )}
        </div>

        {cartQuery.isLoading && (
          <div className="bg-white rounded-xl border border-gray-200 p-8 text-center text-gray-500 text-sm">
            Завантаження кошика...
          </div>
        )}

        {cartQuery.error && (
          <div className="bg-red-50 border border-red-200 text-red-700 rounded-xl p-4 text-sm">
            Не вдалося завантажити кошик: {cartQuery.error.message}.{" "}
            <Link href="/login" className="underline font-medium">
              Увійти в акаунт
            </Link>
          </div>
        )}

        {!cartQuery.isLoading && !cartQuery.error && items.length === 0 && (
          <div className="bg-white rounded-xl border border-gray-200 p-10 text-center space-y-4">
            <ShoppingBag className="w-12 h-12 text-gray-300 mx-auto" />
            <p className="text-gray-600 text-sm">Ваш кошик порожній.</p>
            <Link
              href="/"
              className="inline-block px-5 py-2.5 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white text-sm font-medium"
            >
              Перейти до каталогу
            </Link>
          </div>
        )}

        {items.length > 0 && (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <div className="lg:col-span-2 bg-white rounded-xl border border-gray-200 divide-y divide-gray-100">
              {items.map((item) => (
                <div
                  key={item.productId}
                  className="p-4 flex items-center gap-4"
                >
                  <Link
                    href={`/products/${item.productId}`}
                    className="w-20 h-20 rounded-lg bg-gray-50 border border-gray-100 flex-shrink-0 overflow-hidden flex items-center justify-center"
                  >
                    {item.imageUrl ? (
                      <img
                        src={item.imageUrl}
                        alt={item.title}
                        className="w-full h-full object-cover"
                      />
                    ) : (
                      <span className="text-[11px] text-gray-400">Без фото</span>
                    )}
                  </Link>

                  <div className="flex-1 min-w-0">
                    <Link
                      href={`/products/${item.productId}`}
                      className="text-sm font-medium text-gray-900 hover:text-[#00a046] line-clamp-2"
                    >
                      {item.title}
                    </Link>
                    <p className="text-xs text-gray-500 mt-1">
                      {item.price.toLocaleString("uk-UA")} ₴ за шт.
                    </p>
                  </div>

                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      disabled={isMutating}
                      onClick={() => {
                        if (item.quantity <= 1) {
                          removeItemMutation.mutate(item.productId);
                        } else {
                          setItemMutation.mutate({
                            productId: item.productId,
                            quantity: item.quantity - 1,
                          });
                        }
                      }}
                      className="w-8 h-8 rounded border border-gray-300 flex items-center justify-center text-gray-700 hover:bg-gray-50 disabled:opacity-50"
                      aria-label="Зменшити кількість"
                    >
                      <Minus className="w-3.5 h-3.5" />
                    </button>
                    <span className="w-8 text-center text-sm font-medium">
                      {item.quantity}
                    </span>
                    <button
                      type="button"
                      disabled={isMutating}
                      onClick={() =>
                        setItemMutation.mutate({
                          productId: item.productId,
                          quantity: item.quantity + 1,
                        })
                      }
                      className="w-8 h-8 rounded border border-gray-300 flex items-center justify-center text-gray-700 hover:bg-gray-50 disabled:opacity-50"
                      aria-label="Збільшити кількість"
                    >
                      <Plus className="w-3.5 h-3.5" />
                    </button>
                  </div>

                  <div className="text-right min-w-[90px]">
                    <div className="text-sm font-bold text-gray-900">
                      {item.lineTotal.toLocaleString("uk-UA")} ₴
                    </div>
                  </div>

                  <button
                    type="button"
                    disabled={isMutating}
                    onClick={() => removeItemMutation.mutate(item.productId)}
                    className="p-2 text-gray-400 hover:text-red-600 disabled:opacity-50"
                    title="Видалити"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              ))}
            </div>

            <div className="bg-white rounded-xl border border-gray-200 p-5 h-fit space-y-4">
              <h2 className="text-lg font-semibold text-gray-900">Разом</h2>
              <div className="flex items-center justify-between text-sm text-gray-600">
                <span>Товарів:</span>
                <span>{items.reduce((sum, i) => sum + i.quantity, 0)} шт.</span>
              </div>
              <div className="flex items-center justify-between text-lg font-bold text-gray-900 pt-2 border-t border-gray-100">
                <span>До сплати:</span>
                <span>
                  {totalAmount.toLocaleString("uk-UA")}{" "}
                  {currency === "UAH" ? "₴" : currency}
                </span>
              </div>
              <Link
                href="/checkout"
                className="block w-full text-center px-5 py-3 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white text-sm font-medium"
              >
                Оформити замовлення
              </Link>
            </div>
          </div>
        )}
      </main>
    </div>
  );
}
