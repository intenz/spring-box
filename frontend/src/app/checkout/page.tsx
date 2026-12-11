"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { cartApi, ordersApi, paymentsApi, PaymentMethod } from "@/lib/api";

export default function CheckoutPage() {
  const router = useRouter();
  const queryClient = useQueryClient();

  const [recipientName, setRecipientName] = useState("");
  const [recipientPhone, setRecipientPhone] = useState("");
  const [shippingAddress, setShippingAddress] = useState("");
  const [paymentMethod, setPaymentMethod] =
    useState<PaymentMethod>("CASH_ON_DELIVERY");
  const [idempotencyKey] = useState(() => crypto.randomUUID());
  const [fieldErrors, setFieldErrors] = useState<{
    recipientName?: string;
    recipientPhone?: string;
    shippingAddress?: string;
  }>({});

  const validateCheckoutForm = () => {
    const errors: {
      recipientName?: string;
      recipientPhone?: string;
      shippingAddress?: string;
    } = {};

    if (recipientName.trim().length < 2) {
      errors.recipientName = "Введіть ім'я та прізвище (мінімум 2 символи)";
    }

    const normalizedPhone = recipientPhone.replace(/[\s()-]/g, "");
    if (!/^(\+380|380|0)\d{9}$/.test(normalizedPhone)) {
      errors.recipientPhone =
        "Введіть коректний номер телефону (наприклад, +380501234567 або 0501234567)";
    }

    if (shippingAddress.trim().length < 5) {
      errors.shippingAddress =
        "Вкажіть повну адресу доставки (мінімум 5 символів)";
    }

    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const cartQuery = useQuery({
    queryKey: ["cart"],
    queryFn: cartApi.getCart,
    retry: false,
  });

  const checkoutMutation = useMutation({
    mutationFn: () =>
      ordersApi.checkout(
        {
          recipientName: recipientName.trim(),
          recipientPhone: recipientPhone.trim(),
          shippingAddress: shippingAddress.trim(),
          paymentMethod,
        },
        idempotencyKey
      ),
    onSuccess: async (order) => {
      queryClient.invalidateQueries({ queryKey: ["cart"] });
      queryClient.invalidateQueries({ queryKey: ["orders"] });

      if (
        order.paymentMethod === "ONLINE_TEST" ||
        order.status === "PENDING_PAYMENT"
      ) {
        try {
          await paymentsApi.createIntent(
            {
              orderId: order.id,
              amount: order.totalAmount,
              currency: order.currency,
            },
            idempotencyKey
          );
          router.push(`/payments/${order.id}`);
        } catch {
          router.push("/orders");
        }
        return;
      }

      router.push("/orders");
    },
  });

  const items = cartQuery.data?.items ?? [];
  const totalAmount =
    cartQuery.data?.totalAmount ??
    items.reduce((sum, item) => sum + item.lineTotal, 0);

  return (
    <div className="min-h-screen bg-[#f5f5f5]">
      <header className="bg-[#221f1f] text-white px-4 py-3">
        <div className="max-w-5xl mx-auto flex items-center justify-between">
          <Link href="/" className="font-bold text-lg text-[#00a046]">
            BOX <span className="text-white">Spring Box</span>
          </Link>
          <Link href="/cart" className="text-sm text-gray-300 hover:text-white">
            ← Назад до кошика
          </Link>
        </div>
      </header>

      <main className="max-w-5xl mx-auto p-4 md:p-6 space-y-6">
        <h1 className="text-2xl font-bold text-gray-900">
          Оформлення замовлення
        </h1>

        {cartQuery.isLoading && (
          <div className="bg-white rounded-xl border border-gray-200 p-8 text-center text-gray-500 text-sm">
            Завантаження кошика...
          </div>
        )}

        {!cartQuery.isLoading && items.length === 0 && (
          <div className="bg-white rounded-xl border border-gray-200 p-8 text-center space-y-3">
            <p className="text-gray-600 text-sm">
              Кошик порожній. Додайте товари перед оформленням замовлення.
            </p>
            <Link
              href="/"
              className="inline-block px-5 py-2.5 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white text-sm font-medium"
            >
              До каталогу
            </Link>
          </div>
        )}

        {items.length > 0 && (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <form
              noValidate
              onSubmit={(e) => {
                e.preventDefault();
                if (!validateCheckoutForm()) {
                  return;
                }
                checkoutMutation.mutate();
              }}
              className="lg:col-span-2 bg-white rounded-xl border border-gray-200 p-6 space-y-4"
            >
              <h2 className="text-lg font-semibold text-gray-900">
                Дані отримувача та доставки
              </h2>

              {checkoutMutation.error && (
                <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-red-700 text-sm">
                  {checkoutMutation.error.message}
                </div>
              )}

              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">
                  Ім&apos;я та прізвище отримувача
                </label>
                <input
                  type="text"
                  required
                  value={recipientName}
                  onChange={(e) => {
                    setRecipientName(e.target.value);
                    if (fieldErrors.recipientName) {
                      setFieldErrors((prev) => ({ ...prev, recipientName: undefined }));
                    }
                  }}
                  placeholder="Наприклад: Іван Петренко"
                  className={`w-full px-3 py-2 border rounded-lg text-sm focus:outline-none focus:border-[#00a046] ${
                    fieldErrors.recipientName ? "border-red-400" : "border-gray-300"
                  }`}
                />
                {fieldErrors.recipientName && (
                  <p className="text-xs text-red-600 mt-1">{fieldErrors.recipientName}</p>
                )}
              </div>

              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">
                  Номер телефону
                </label>
                <input
                  type="tel"
                  required
                  value={recipientPhone}
                  onChange={(e) => {
                    setRecipientPhone(e.target.value);
                    if (fieldErrors.recipientPhone) {
                      setFieldErrors((prev) => ({ ...prev, recipientPhone: undefined }));
                    }
                  }}
                  placeholder="+380671234567"
                  className={`w-full px-3 py-2 border rounded-lg text-sm focus:outline-none focus:border-[#00a046] ${
                    fieldErrors.recipientPhone ? "border-red-400" : "border-gray-300"
                  }`}
                />
                {fieldErrors.recipientPhone && (
                  <p className="text-xs text-red-600 mt-1">{fieldErrors.recipientPhone}</p>
                )}
              </div>

              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">
                  Адреса доставки
                </label>
                <textarea
                  required
                  rows={3}
                  value={shippingAddress}
                  onChange={(e) => {
                    setShippingAddress(e.target.value);
                    if (fieldErrors.shippingAddress) {
                      setFieldErrors((prev) => ({ ...prev, shippingAddress: undefined }));
                    }
                  }}
                  placeholder="Місто, відділення пошти або вулиця та будинок"
                  className={`w-full px-3 py-2 border rounded-lg text-sm focus:outline-none focus:border-[#00a046] ${
                    fieldErrors.shippingAddress ? "border-red-400" : "border-gray-300"
                  }`}
                />
                {fieldErrors.shippingAddress && (
                  <p className="text-xs text-red-600 mt-1">{fieldErrors.shippingAddress}</p>
                )}
              </div>

              <div>
                <label className="block text-sm font-medium text-gray-700 mb-2">
                  Спосіб оплати
                </label>
                <div className="space-y-2">
                  <label className="flex items-center gap-2.5 p-3 border border-gray-200 rounded-lg cursor-pointer hover:bg-gray-50">
                    <input
                      type="radio"
                      name="paymentMethod"
                      value="CASH_ON_DELIVERY"
                      checked={paymentMethod === "CASH_ON_DELIVERY"}
                      onChange={() => setPaymentMethod("CASH_ON_DELIVERY")}
                      className="text-[#00a046] focus:ring-[#00a046]"
                    />
                    <span className="text-sm text-gray-800">
                      Готівкою при отриманні (CASH_ON_DELIVERY)
                    </span>
                  </label>
                  <label className="flex items-center gap-2.5 p-3 border border-gray-200 rounded-lg cursor-pointer hover:bg-gray-50">
                    <input
                      type="radio"
                      name="paymentMethod"
                      value="ONLINE_TEST"
                      checked={paymentMethod === "ONLINE_TEST"}
                      onChange={() => setPaymentMethod("ONLINE_TEST")}
                      className="text-[#00a046] focus:ring-[#00a046]"
                    />
                    <span className="text-sm text-gray-800">
                      Онлайн оплата (тест) (ONLINE_TEST)
                    </span>
                  </label>
                </div>
              </div>

              <button
                type="submit"
                disabled={checkoutMutation.isPending}
                className="w-full py-3 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white font-medium text-sm disabled:opacity-50"
              >
                {checkoutMutation.isPending
                  ? "Оформлення..."
                  : "Підтвердити замовлення"}
              </button>
            </form>

            <div className="bg-white rounded-xl border border-gray-200 p-5 h-fit space-y-4">
              <h2 className="text-lg font-semibold text-gray-900">
                Ваше замовлення
              </h2>
              <div className="divide-y divide-gray-100 text-sm">
                {items.map((item) => (
                  <div
                    key={item.productId}
                    className="py-2.5 flex items-start justify-between gap-3"
                  >
                    <div>
                      <p className="font-medium text-gray-900">{item.title}</p>
                      <p className="text-xs text-gray-500">
                        {item.quantity} × {item.price.toLocaleString("uk-UA")} ₴
                      </p>
                    </div>
                    <span className="font-medium text-gray-900 whitespace-nowrap">
                      {item.lineTotal.toLocaleString("uk-UA")} ₴
                    </span>
                  </div>
                ))}
              </div>
              <div className="pt-3 border-t border-gray-100 flex items-center justify-between text-base font-bold text-gray-900">
                <span>Разом:</span>
                <span>{totalAmount.toLocaleString("uk-UA")} ₴</span>
              </div>
            </div>
          </div>
        )}
      </main>
    </div>
  );
}
