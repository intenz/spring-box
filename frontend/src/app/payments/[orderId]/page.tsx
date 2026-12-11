"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { ShieldCheck } from "lucide-react";
import { ordersApi, paymentsApi, PaymentStatus } from "@/lib/api";

const PAYMENT_STATUS_META: Record<
  PaymentStatus,
  { label: string; classes: string }
> = {
  PENDING: {
    label: "PENDING · Очікує підтвердження",
    classes: "bg-amber-100 text-amber-800 border-amber-200",
  },
  SUCCEEDED: {
    label: "SUCCEEDED · Оплачено",
    classes: "bg-emerald-50 text-emerald-700 border-emerald-200",
  },
  FAILED: {
    label: "FAILED · Відхилено",
    classes: "bg-red-50 text-red-700 border-red-200",
  },
  REFUNDED: {
    label: "REFUNDED · Повернуто",
    classes: "bg-gray-100 text-gray-700 border-gray-200",
  },
};

export default function PaymentPage() {
  const params = useParams<{ orderId: string }>();
  const orderId = params.orderId;
  const router = useRouter();
  const queryClient = useQueryClient();

  const paymentQuery = useQuery({
    queryKey: ["payment", orderId],
    queryFn: () => paymentsApi.getByOrderId(orderId),
    enabled: Boolean(orderId),
  });

  const orderQuery = useQuery({
    queryKey: ["orders", orderId],
    queryFn: () => ordersApi.getById(orderId),
    enabled: Boolean(orderId),
  });

  const confirmMutation = useMutation({
    mutationFn: (paymentId: string) => paymentsApi.confirm(paymentId),
    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ["orders"] }),
        queryClient.invalidateQueries({ queryKey: ["payment", orderId] }),
      ]);
      router.push("/orders");
    },
  });

  const failMutation = useMutation({
    mutationFn: (paymentId: string) => paymentsApi.fail(paymentId),
    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ["orders"] }),
        queryClient.invalidateQueries({ queryKey: ["payment", orderId] }),
      ]);
      router.push("/orders");
    },
  });

  const payment = paymentQuery.data;
  const order = orderQuery.data;
  const isMutating = confirmMutation.isPending || failMutation.isPending;
  const mutationError = confirmMutation.error || failMutation.error;

  const statusMeta = payment
    ? PAYMENT_STATUS_META[payment.status] ?? {
        label: payment.status,
        classes: "bg-gray-100 text-gray-700 border-gray-200",
      }
    : null;

  const displayOrderNumber = order?.orderNumber ?? orderId.slice(0, 8);
  const displayAmount = payment?.amount ?? order?.totalAmount;
  const displayCurrency = payment?.currency ?? order?.currency ?? "UAH";

  return (
    <div className="min-h-screen bg-[#f5f5f5]">
      <header className="bg-[#221f1f] text-white px-4 py-3">
        <div className="max-w-3xl mx-auto flex items-center justify-between">
          <Link href="/" className="font-bold text-lg text-[#00a046]">
            BOX <span className="text-white">Spring Box</span>
          </Link>
          <Link href="/orders" className="text-sm text-gray-300 hover:text-white">
            ← До замовлень
          </Link>
        </div>
      </header>

      <main className="max-w-3xl mx-auto p-4 md:p-6 space-y-6">
        <h1 className="text-2xl font-bold text-gray-900">
          Внутрішня оплата замовлення
        </h1>

        {paymentQuery.isLoading && (
          <div className="bg-white rounded-xl border border-gray-200 p-8 text-center text-gray-500 text-sm">
            Завантаження платіжної інформації...
          </div>
        )}

        {paymentQuery.error && (
          <div className="bg-red-50 border border-red-200 text-red-700 rounded-xl p-4 text-sm space-y-3">
            <p>Не вдалося завантажити платіж: {paymentQuery.error.message}</p>
            <Link
              href="/orders"
              className="inline-block text-xs font-medium underline"
            >
              Повернутися до моїх замовлень
            </Link>
          </div>
        )}

        {payment && statusMeta && (
          <div className="bg-white rounded-xl border border-gray-200 p-6 space-y-6">
            <div className="flex flex-wrap items-center justify-between gap-3 pb-4 border-b border-gray-100">
              <div>
                <p className="text-xs text-gray-500">Замовлення</p>
                <p className="text-lg font-semibold text-gray-900">
                  #{displayOrderNumber}
                </p>
              </div>
              <span
                className={`text-xs px-3 py-1 rounded-full border font-medium ${statusMeta.classes}`}
              >
                {statusMeta.label}
              </span>
            </div>

            <div className="flex items-center justify-between bg-gray-50 rounded-lg p-4">
              <span className="text-sm text-gray-600">Сума до оплати:</span>
              <span className="text-2xl font-bold text-gray-900">
                {displayAmount !== undefined
                  ? `${displayAmount.toLocaleString("uk-UA")} ${
                      displayCurrency === "UAH" ? "₴" : displayCurrency
                    }`
                  : "—"}
              </span>
            </div>

            <div className="flex items-start gap-3 rounded-lg border border-blue-200 bg-blue-50 p-4 text-xs text-blue-800">
              <ShieldCheck className="w-5 h-5 text-blue-600 shrink-0 mt-0.5" />
              <p>
                Це внутрішня черга підтвердження оплати Spring Box (без
                зовнішнього Stripe API). Підтвердіть або відхиліть платіж для
                тестування життєвого циклу замовлення.
              </p>
            </div>

            {mutationError && (
              <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-red-700 text-sm">
                Помилка обробки платежу: {mutationError.message}
              </div>
            )}

            {payment.status === "PENDING" ? (
              <div className="flex flex-col sm:flex-row gap-3 pt-2">
                <button
                  type="button"
                  disabled={isMutating}
                  onClick={() => confirmMutation.mutate(payment.id)}
                  className="flex-1 py-3 px-4 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white font-medium text-sm disabled:opacity-50"
                >
                  {confirmMutation.isPending
                    ? "Підтвердження..."
                    : "Підтвердити оплату"}
                </button>
                <button
                  type="button"
                  disabled={isMutating}
                  onClick={() => failMutation.mutate(payment.id)}
                  className="flex-1 py-3 px-4 rounded-lg border border-red-200 text-red-600 hover:bg-red-50 font-medium text-sm disabled:opacity-50"
                >
                  {failMutation.isPending
                    ? "Відхилення..."
                    : "Відхилити оплату"}
                </button>
              </div>
            ) : (
              <div className="pt-2">
                <Link
                  href="/orders"
                  className="inline-block w-full text-center py-3 px-4 rounded-lg bg-gray-900 hover:bg-gray-800 text-white font-medium text-sm"
                >
                  Повернутися до замовлень
                </Link>
              </div>
            )}
          </div>
        )}
      </main>
    </div>
  );
}
