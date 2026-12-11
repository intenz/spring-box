"use client";

import { useEffect, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { Package } from "lucide-react";
import { API_BASE, ordersApi, OrderStatus } from "@/lib/api";

const STATUS_META: Record<OrderStatus, { label: string; classes: string }> = {
  NEW: { label: "Нове", classes: "bg-blue-50 text-blue-700 border-blue-200" },
  PENDING_PAYMENT: {
    label: "Очікує оплати",
    classes: "bg-amber-100 text-amber-800 border-amber-200",
  },
  PAID: { label: "Оплачено", classes: "bg-emerald-50 text-emerald-700 border-emerald-200" },
  PROCESSING: { label: "В обробці", classes: "bg-amber-50 text-amber-700 border-amber-200" },
  SHIPPED: { label: "Відправлено", classes: "bg-purple-50 text-purple-700 border-purple-200" },
  DELIVERED: { label: "Доставлено", classes: "bg-green-50 text-[#00a046] border-green-200" },
  CANCELLED: { label: "Скасовано", classes: "bg-red-50 text-red-700 border-red-200" },
};

const CANCELLABLE_STATUSES = new Set<OrderStatus>([
  "NEW",
  "PENDING_PAYMENT",
  "PAID",
  "PROCESSING",
]);

export default function OrdersPage() {
  const queryClient = useQueryClient();
  const [isLive, setIsLive] = useState(false);

  const ordersQuery = useQuery({
    queryKey: ["orders", "my"],
    queryFn: ordersApi.listMy,
  });

  useEffect(() => {
    const eventSource = new EventSource(`${API_BASE}/orders/stream`, {
      withCredentials: true,
    });

    eventSource.onopen = () => {
      setIsLive(true);
    };

    const handleOrderUpdated = () => {
      queryClient.invalidateQueries({ queryKey: ["orders", "my"] });
    };

    eventSource.addEventListener("order-updated", handleOrderUpdated);

    eventSource.onerror = () => {
      setIsLive(false);
    };

    return () => {
      eventSource.removeEventListener("order-updated", handleOrderUpdated);
      eventSource.close();
      setIsLive(false);
    };
  }, [queryClient]);

  const cancelMutation = useMutation({
    mutationFn: (id: string) => ordersApi.cancel(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["orders", "my"] });
    },
  });

  const orders = ordersQuery.data ?? [];

  return (
    <div className="min-h-screen bg-[#f5f5f5]">
      <header className="bg-[#221f1f] text-white px-4 py-3">
        <div className="max-w-5xl mx-auto flex items-center justify-between">
          <Link href="/" className="font-bold text-lg text-[#00a046]">
            BOX <span className="text-white">Spring Box</span>
          </Link>
          <div className="flex items-center gap-4 text-sm">
            <Link href="/cart" className="text-gray-300 hover:text-white">
              Кошик
            </Link>
            <Link href="/" className="text-gray-300 hover:text-white">
              ← До каталогу
            </Link>
          </div>
        </div>
      </header>

      <main className="max-w-5xl mx-auto p-4 md:p-6 space-y-6">
        <div className="flex items-center gap-3">
          <h1 className="text-2xl font-bold text-gray-900">Мої замовлення</h1>
          {isLive && (
            <span className="inline-flex items-center gap-1.5 text-xs font-medium px-2.5 py-0.5 rounded-full bg-emerald-50 text-emerald-700 border border-emerald-200">
              <span className="w-1.5 h-1.5 rounded-full bg-emerald-500 animate-pulse" />
              Live
            </span>
          )}
        </div>

        {ordersQuery.isLoading && (
          <div className="bg-white rounded-xl border border-gray-200 p-8 text-center text-gray-500 text-sm">
            Завантаження замовлень...
          </div>
        )}

        {ordersQuery.error && (
          <div className="bg-red-50 border border-red-200 text-red-700 rounded-xl p-4 text-sm">
            Не вдалося завантажити замовлення: {ordersQuery.error.message}
          </div>
        )}

        {cancelMutation.error && (
          <div className="bg-red-50 border border-red-200 text-red-700 rounded-xl p-4 text-sm">
            Помилка скасування: {cancelMutation.error.message}
          </div>
        )}

        {!ordersQuery.isLoading && !ordersQuery.error && orders.length === 0 && (
          <div className="bg-white rounded-xl border border-gray-200 p-10 text-center space-y-4">
            <Package className="w-12 h-12 text-gray-300 mx-auto" />
            <p className="text-gray-600 text-sm">У вас ще немає замовлень.</p>
            <Link
              href="/"
              className="inline-block px-5 py-2.5 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white text-sm font-medium"
            >
              Перейти до каталогу
            </Link>
          </div>
        )}

        <div className="space-y-4">
          {orders.map((order) => {
            const badge = STATUS_META[order.status] ?? {
              label: order.status,
              classes: "bg-gray-100 text-gray-700 border-gray-200",
            };
            const canCancel = CANCELLABLE_STATUSES.has(order.status);

            return (
              <div
                key={order.id}
                className="bg-white rounded-xl border border-gray-200 p-5 space-y-4"
              >
                <div className="flex flex-wrap items-center justify-between gap-3 pb-3 border-b border-gray-100">
                  <div>
                    <div className="flex items-center gap-2.5">
                      <span className="font-semibold text-gray-900">
                        Замовлення #{order.orderNumber ?? order.id.slice(0, 8)}
                      </span>
                      <span
                        className={`text-xs px-2.5 py-0.5 rounded-full border font-medium ${badge.classes}`}
                      >
                        {badge.label}
                      </span>
                    </div>
                    <p className="text-xs text-gray-500 mt-1">
                      {new Date(order.createdAt).toLocaleString("uk-UA")} ·{" "}
                      {order.paymentMethod === "ONLINE_TEST"
                        ? "Онлайн оплата (тест)"
                        : "Готівкою при отриманні"}
                    </p>
                  </div>

                  <div className="flex items-center gap-3">
                    <span className="text-lg font-bold text-gray-900">
                      {order.totalAmount.toLocaleString("uk-UA")}{" "}
                      {order.currency === "UAH" ? "₴" : order.currency}
                    </span>
                    {order.status === "PENDING_PAYMENT" && (
                      <Link
                        href={`/payments/${order.id}`}
                        className="px-3 py-1.5 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white text-xs font-medium"
                      >
                        Оплатити
                      </Link>
                    )}
                    {canCancel && (
                      <button
                        type="button"
                        disabled={
                          cancelMutation.isPending &&
                          cancelMutation.variables === order.id
                        }
                        onClick={() => cancelMutation.mutate(order.id)}
                        className="px-3 py-1.5 rounded-lg border border-red-200 text-red-600 hover:bg-red-50 text-xs font-medium disabled:opacity-50"
                      >
                        {cancelMutation.isPending &&
                        cancelMutation.variables === order.id
                          ? "Скасування..."
                          : "Скасувати"}
                      </button>
                    )}
                  </div>
                </div>

                <div className="text-xs text-gray-600 space-y-1">
                  <p>
                    <span className="font-medium text-gray-800">Отримувач:</span>{" "}
                    {order.recipientName} ({order.recipientPhone})
                  </p>
                  <p>
                    <span className="font-medium text-gray-800">Доставка:</span>{" "}
                    {order.shippingAddress}
                  </p>
                </div>

                <div className="divide-y divide-gray-100 text-sm">
                  {order.items.map((item, idx) => (
                    <div
                      key={item.id ?? `${item.productId}-${idx}`}
                      className="py-2 flex items-center justify-between gap-4"
                    >
                      <Link
                        href={`/products/${item.productId}`}
                        className="text-gray-800 hover:text-[#00a046]"
                      >
                        {item.titleSnapshot}{" "}
                        <span className="text-xs text-gray-500">
                          × {item.quantity}
                        </span>
                      </Link>
                      <span className="font-medium text-gray-900 whitespace-nowrap">
                        {item.lineTotal.toLocaleString("uk-UA")} ₴
                      </span>
                    </div>
                  ))}
                </div>
              </div>
            );
          })}
        </div>
      </main>
    </div>
  );
}
