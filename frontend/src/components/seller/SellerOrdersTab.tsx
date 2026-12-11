"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { OrderStatus, sellerOrdersApi } from "@/lib/api";

const NEXT_STATUS_ACTION: Partial<
  Record<OrderStatus, { next: OrderStatus; label: string }>
> = {
  NEW: { next: "PROCESSING", label: "Взяти в обробку" },
  PAID: { next: "PROCESSING", label: "Взяти в обробку" },
  PROCESSING: { next: "SHIPPED", label: "Відправити" },
  SHIPPED: { next: "DELIVERED", label: "Доставлено" },
};

const SELLER_STATUS_BADGE: Record<OrderStatus, string> = {
  NEW: "bg-blue-50 text-blue-700 border-blue-200",
  PENDING_PAYMENT: "bg-amber-100 text-amber-800 border-amber-200",
  PAID: "bg-emerald-50 text-emerald-700 border-emerald-200",
  PROCESSING: "bg-amber-50 text-amber-700 border-amber-200",
  SHIPPED: "bg-purple-50 text-purple-700 border-purple-200",
  DELIVERED: "bg-green-50 text-[#00a046] border-green-200",
  CANCELLED: "bg-red-50 text-red-700 border-red-200",
};

export function SellerOrdersTab() {
  const queryClient = useQueryClient();

  const sellerOrdersQuery = useQuery({
    queryKey: ["seller", "orders"],
    queryFn: sellerOrdersApi.listOrders,
  });

  const updateOrderStatusMutation = useMutation({
    mutationFn: ({ id, status }: { id: string; status: OrderStatus }) =>
      sellerOrdersApi.updateStatus(id, status),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["seller", "orders"] });
    },
  });

  return (
    <div className="bg-white rounded-xl border border-gray-200 p-6 space-y-4">
      <h2 className="text-lg font-semibold">Замовлення покупців</h2>
      {sellerOrdersQuery.isLoading && (
        <p className="text-sm text-gray-500">Завантаження замовлень...</p>
      )}
      {sellerOrdersQuery.error && (
        <p className="text-sm text-red-600">{sellerOrdersQuery.error.message}</p>
      )}
      {updateOrderStatusMutation.error && (
        <p className="text-sm text-red-600">
          {updateOrderStatusMutation.error.message}
        </p>
      )}
      <div className="divide-y divide-gray-100">
        {(sellerOrdersQuery.data ?? []).map((order) => {
          const action = NEXT_STATUS_ACTION[order.status];
          return (
            <div key={order.id} className="py-4 space-y-2">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-2.5">
                  <span className="font-semibold text-sm text-gray-900">
                    #{order.orderNumber ?? order.id.slice(0, 8)}
                  </span>
                  <span
                    className={`text-xs px-2.5 py-0.5 rounded-full border font-medium ${
                      SELLER_STATUS_BADGE[order.status] ??
                      "bg-gray-100 text-gray-700 border-gray-200"
                    }`}
                  >
                    {order.status}
                  </span>
                  <span className="text-xs text-gray-500">
                    {new Date(order.createdAt).toLocaleString("uk-UA")}
                  </span>
                </div>
                <div className="flex items-center gap-3">
                  <span className="text-sm font-bold text-gray-900">
                    {order.totalAmount.toLocaleString("uk-UA")} ₴
                  </span>
                  {action && (
                    <button
                      type="button"
                      disabled={
                        updateOrderStatusMutation.isPending &&
                        updateOrderStatusMutation.variables?.id === order.id
                      }
                      onClick={() =>
                        updateOrderStatusMutation.mutate({
                          id: order.id,
                          status: action.next,
                        })
                      }
                      className="px-3 py-1.5 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white text-xs font-medium disabled:opacity-50"
                    >
                      {action.label}
                    </button>
                  )}
                </div>
              </div>
              <p className="text-xs text-gray-600">
                Отримувач: {order.recipientName} ({order.recipientPhone}) ·{" "}
                {order.shippingAddress}
              </p>
              <div className="text-xs text-gray-700 space-y-0.5">
                {order.items.map((item, idx) => (
                  <div key={item.id ?? `${item.productId}-${idx}`}>
                    {item.titleSnapshot} × {item.quantity} —{" "}
                    {item.lineTotal.toLocaleString("uk-UA")} ₴
                  </div>
                ))}
              </div>
            </div>
          );
        })}
        {sellerOrdersQuery.data?.length === 0 && (
          <p className="text-sm text-gray-500">Поки що немає замовлень.</p>
        )}
      </div>
    </div>
  );
}
