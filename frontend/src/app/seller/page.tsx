"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useMemo, useState } from "react";
import { Search, Trash2, Upload } from "lucide-react";
import { catalogApi, MediaType, OrderStatus, sellerApi, sellerCatalogApi, sellerOrdersApi } from "@/lib/api";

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
  PAID: "bg-emerald-50 text-emerald-700 border-emerald-200",
  PROCESSING: "bg-amber-50 text-amber-700 border-amber-200",
  SHIPPED: "bg-purple-50 text-purple-700 border-purple-200",
  DELIVERED: "bg-green-50 text-[#00a046] border-green-200",
  CANCELLED: "bg-red-50 text-red-700 border-red-200",
};

export default function SellerPage() {
  const queryClient = useQueryClient();
  const [activeTab, setActiveTab] = useState<"products" | "orders">("products");

  const sellerOrdersQuery = useQuery({
    queryKey: ["seller", "orders"],
    queryFn: sellerOrdersApi.listOrders,
    enabled: activeTab === "orders",
  });

  const updateOrderStatusMutation = useMutation({
    mutationFn: ({ id, status }: { id: string; status: OrderStatus }) =>
      sellerOrdersApi.updateStatus(id, status),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["seller", "orders"] });
    },
  });

  const segmentsQuery = useQuery({
    queryKey: ["catalog", "segments", "all"],
    queryFn: () => catalogApi.listSegments({ includeEmpty: true }),
  });

  const myProductsQuery = useQuery({
    queryKey: ["seller", "products"],
    queryFn: sellerCatalogApi.listMyProducts,
  });

  const segments = segmentsQuery.data ?? [];
  const allCategories = useMemo(
    () =>
      segments.flatMap((s) =>
        s.categories.map((c) => ({ ...c, segmentName: s.name }))
      ),
    [segments]
  );

  const [categorySearch, setCategorySearch] = useState("");
  const filteredCategories = useMemo(() => {
    const q = categorySearch.trim().toLowerCase();
    if (!q) return allCategories;
    return allCategories.filter(
      (c) =>
        c.name.toLowerCase().includes(q) ||
        c.segmentName.toLowerCase().includes(q)
    );
  }, [allCategories, categorySearch]);

  const [categoryId, setCategoryId] = useState("");
  const [title, setTitle] = useState("");
  const [price, setPrice] = useState("19999");
  const [stockQuantity, setStockQuantity] = useState("5");
  const [description, setDescription] = useState("");
  const [files, setFiles] = useState<File[]>([]);
  const [uploadStatus, setUploadStatus] = useState<string | null>(null);

  const [showSuggestForm, setShowSuggestForm] = useState(false);
  const [suggestSegmentId, setSuggestSegmentId] = useState("");
  const [suggestName, setSuggestName] = useState("");
  const [suggestSuccess, setSuggestSuccess] = useState<string | null>(null);

  const effectiveCategoryId = filteredCategories.some((c) => c.id === categoryId)
    ? categoryId
    : filteredCategories[0]?.id ?? "";

  const effectiveSuggestSegmentId =
    suggestSegmentId || segments[0]?.id || "";

  const suggestMutation = useMutation({
    mutationFn: () => {
      const trimmedName = suggestName.trim();
      if (!effectiveSuggestSegmentId) {
        throw new Error("Оберіть сегмент для нової категорії");
      }
      if (!trimmedName) {
        throw new Error("Введіть назву нової категорії");
      }
      return sellerApi.suggestCategory({
        segmentId: effectiveSuggestSegmentId,
        name: trimmedName,
      });
    },
    onMutate: () => {
      setSuggestSuccess(null);
    },
    onSuccess: (created) => {
      setSuggestName("");
      setSuggestSuccess(
        `Пропозицію категорії «${created.name}» (${created.status}) надіслано адміністратору на схвалення.`
      );
      queryClient.invalidateQueries({ queryKey: ["catalog", "segments"] });
    },
  });

  const createMutation = useMutation({
    mutationFn: async () => {
      const selectedCategory = effectiveCategoryId;
      if (!selectedCategory) {
        throw new Error("Оберіть категорію");
      }
      const created = await sellerCatalogApi.createProduct({
        categoryId: selectedCategory,
        title,
        description,
        price: Number(price),
        stockQuantity: Number(stockQuantity),
      });

      for (let i = 0; i < files.length; i++) {
        const file = files[i];
        const mediaType: MediaType = file.type.startsWith("video/") ? "VIDEO" : "IMAGE";
        setUploadStatus(`Завантаження ${i + 1}/${files.length}: ${file.name}...`);
        const presign = await sellerCatalogApi.presignMedia(
          file.name,
          file.type || "application/octet-stream",
          mediaType
        );
        if (!presign.uploadUrl.includes("local-s3-stub.springbox.dev")) {
          const uploadRes = await fetch(presign.uploadUrl, {
            method: "PUT",
            headers: { "Content-Type": file.type || "application/octet-stream" },
            body: file,
          });
          if (!uploadRes.ok) {
            throw new Error(`Помилка завантаження в S3 (${uploadRes.status})`);
          }
        }
        await sellerCatalogApi.attachMedia(created.id, {
          s3Key: presign.s3Key,
          url: presign.publicUrl,
          mediaType,
          isMain: i === 0,
          sortOrder: i,
        });
      }
      setUploadStatus(null);
      return created;
    },
    onSuccess: () => {
      setTitle("");
      setDescription("");
      setFiles([]);
      queryClient.invalidateQueries({ queryKey: ["seller", "products"] });
      queryClient.invalidateQueries({ queryKey: ["catalog", "products"] });
    },
    onError: () => setUploadStatus(null),
  });

  const deleteMutation = useMutation({
    mutationFn: sellerCatalogApi.deleteProduct,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["seller", "products"] });
      queryClient.invalidateQueries({ queryKey: ["catalog", "products"] });
    },
  });

  return (
    <div className="max-w-5xl mx-auto p-6 space-y-6">
      <div className="flex items-center justify-between">
        <Link href="/" className="text-sm text-[#00a046] hover:underline">
          ← На головну вітрину
        </Link>
        <h1 className="text-xl font-bold">Кабінет продавця</h1>
      </div>

      <div className="flex items-center gap-2 border-b border-gray-200">
        <button
          type="button"
          onClick={() => setActiveTab("products")}
          className={`px-4 py-2 text-sm font-medium border-b-2 transition-colors ${
            activeTab === "products"
              ? "border-[#00a046] text-[#00a046]"
              : "border-transparent text-gray-500 hover:text-gray-800"
          }`}
        >
          Товари
        </button>
        <button
          type="button"
          onClick={() => setActiveTab("orders")}
          className={`px-4 py-2 text-sm font-medium border-b-2 transition-colors ${
            activeTab === "orders"
              ? "border-[#00a046] text-[#00a046]"
              : "border-transparent text-gray-500 hover:text-gray-800"
          }`}
        >
          Замовлення
        </button>
      </div>

      {activeTab === "orders" ? (
        <div className="bg-white rounded-xl border border-gray-200 p-6 space-y-4">
          <h2 className="text-lg font-semibold">Замовлення покупців</h2>
          {sellerOrdersQuery.isLoading && (
            <p className="text-sm text-gray-500">Завантаження замовлень...</p>
          )}
          {sellerOrdersQuery.error && (
            <p className="text-sm text-red-600">
              {sellerOrdersQuery.error.message}
            </p>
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
              <p className="text-sm text-gray-500">
                Поки що немає замовлень.
              </p>
            )}
          </div>
        </div>
      ) : (
        <>

      {/* Add Product Form */}
      <div className="bg-white rounded-xl border border-gray-200 p-6">
        <h2 className="text-lg font-semibold mb-4">Додати новий товар</h2>
        {createMutation.error && (
          <div className="mb-4 p-3 rounded bg-red-50 text-red-700 text-sm border border-red-200">
            {createMutation.error.message}
          </div>
        )}
        {uploadStatus && (
          <div className="mb-4 p-3 rounded bg-green-50 text-[#00a046] text-sm border border-green-200">
            {uploadStatus}
          </div>
        )}

        <form
          onSubmit={(e) => {
            e.preventDefault();
            createMutation.mutate();
          }}
          className="grid grid-cols-1 md:grid-cols-2 gap-4"
        >
          <div className="md:col-span-2">
            <label className="block text-sm font-medium mb-1">Назва товару</label>
            <input
              type="text"
              required
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="Наприклад: Ноутбук ASUS Zenbook 14"
              className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm"
            />
          </div>

          <div>
            <label className="block text-sm font-medium mb-1">Категорія</label>
            <div className="relative mb-2">
              <Search className="w-4 h-4 text-gray-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="text"
                value={categorySearch}
                onChange={(e) => setCategorySearch(e.target.value)}
                placeholder="Пошук категорії..."
                className="w-full pl-9 pr-3 py-1.5 border border-gray-300 rounded-lg text-sm"
              />
            </div>
            <select
              value={effectiveCategoryId}
              onChange={(e) => setCategoryId(e.target.value)}
              className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm bg-white"
            >
              {filteredCategories.length === 0 ? (
                <option value="" disabled>
                  Категорій не знайдено
                </option>
              ) : (
                filteredCategories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.segmentName} → {c.name}
                  </option>
                ))
              )}
            </select>

            <div className="mt-2">
              <button
                type="button"
                onClick={() => {
                  setShowSuggestForm((prev) => !prev);
                  setSuggestSuccess(null);
                  suggestMutation.reset();
                }}
                className="text-xs text-[#00a046] hover:underline font-medium"
              >
                {showSuggestForm
                  ? "Сховати форму пропозиції"
                  : "Не знайшли категорію? Запропонувати нову"}
              </button>

              {showSuggestForm && (
                <div className="mt-2 p-3 rounded-lg border border-gray-200 bg-gray-50 space-y-2.5">
                  {suggestSuccess && (
                    <div className="p-2 rounded bg-green-50 text-[#00a046] text-xs border border-green-200">
                      {suggestSuccess}
                    </div>
                  )}
                  {suggestMutation.error && (
                    <div className="p-2 rounded bg-red-50 text-red-700 text-xs border border-red-200">
                      {suggestMutation.error.message}
                    </div>
                  )}
                  <div>
                    <label className="block text-xs font-medium text-gray-700 mb-1">
                      Сегмент
                    </label>
                    <select
                      value={effectiveSuggestSegmentId}
                      onChange={(e) => setSuggestSegmentId(e.target.value)}
                      className="w-full px-2.5 py-1.5 border border-gray-300 rounded text-xs bg-white"
                    >
                      {segments.map((s) => (
                        <option key={s.id} value={s.id}>
                          {s.name}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-gray-700 mb-1">
                      Назва запропонованої категорії
                    </label>
                    <input
                      type="text"
                      value={suggestName}
                      onChange={(e) => setSuggestName(e.target.value)}
                      placeholder="Наприклад: Графічні планшети"
                      className="w-full px-2.5 py-1.5 border border-gray-300 rounded text-xs bg-white"
                    />
                  </div>
                  <button
                    type="button"
                    disabled={suggestMutation.isPending}
                    onClick={() => suggestMutation.mutate()}
                    className="px-3 py-1.5 rounded bg-[#00a046] hover:bg-[#008a3c] text-white text-xs font-medium disabled:opacity-50"
                  >
                    {suggestMutation.isPending
                      ? "Надсилання..."
                      : "Надіслати пропозицію"}
                  </button>
                </div>
              )}
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-sm font-medium mb-1">Ціна (UAH)</label>
              <input
                type="number"
                min="0"
                step="0.01"
                required
                value={price}
                onChange={(e) => setPrice(e.target.value)}
                className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm"
              />
            </div>
            <div>
              <label className="block text-sm font-medium mb-1">Залишок (шт.)</label>
              <input
                type="number"
                min="0"
                required
                value={stockQuantity}
                onChange={(e) => setStockQuantity(e.target.value)}
                className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm"
              />
            </div>
          </div>

          <div className="md:col-span-2">
            <label className="block text-sm font-medium mb-1">Опис</label>
            <textarea
              rows={3}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm"
            />
          </div>

          <div className="md:col-span-2">
            <label className="block text-sm font-medium mb-1">
              Фото та відео галереї (можна обрати декілька, S3 Pre-signed Upload)
            </label>
            <label className="flex items-center gap-2 px-4 py-3 border-2 border-dashed border-gray-300 rounded-lg cursor-pointer hover:border-[#00a046] text-sm text-gray-600">
              <Upload className="w-4 h-4 text-[#00a046]" />
              <span>
                {files.length > 0
                  ? `Обрано файлів: ${files.length} (перший буде головним фото)`
                  : "Оберіть фото або відео..."}
              </span>
              <input
                type="file"
                multiple
                accept="image/*,video/*"
                onChange={(e) => setFiles(Array.from(e.target.files ?? []))}
                className="hidden"
              />
            </label>
          </div>

          <div className="md:col-span-2">
            <button
              type="submit"
              disabled={createMutation.isPending}
              className="px-5 py-2.5 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white text-sm font-medium disabled:opacity-50"
            >
              {createMutation.isPending ? "Збереження..." : "Опублікувати товар"}
            </button>
          </div>
        </form>
      </div>

      {/* Seller Products List */}
      <div className="bg-white rounded-xl border border-gray-200 p-6">
        <h2 className="text-lg font-semibold mb-4">Мої товари</h2>
        {myProductsQuery.isLoading && (
          <p className="text-sm text-gray-500">Завантаження...</p>
        )}
        {myProductsQuery.error && (
          <p className="text-sm text-red-600">{myProductsQuery.error.message}</p>
        )}
        <div className="divide-y divide-gray-100">
          {(myProductsQuery.data ?? []).map((p) => (
            <div key={p.id} className="py-3 flex items-center justify-between gap-4">
              <div>
                <Link
                  href={`/products/${p.id}`}
                  className="font-medium text-sm text-gray-900 hover:text-[#00a046]"
                >
                  {p.title}
                </Link>
                <p className="text-xs text-gray-500">
                  {p.price.toLocaleString("uk-UA")} ₴ · {p.stockQuantity} шт. · Медіа:{" "}
                  {p.media.length}
                </p>
              </div>
              <button
                type="button"
                onClick={() => deleteMutation.mutate(p.id)}
                className="p-2 text-gray-400 hover:text-red-600"
                title="Видалити"
              >
                <Trash2 className="w-4 h-4" />
              </button>
            </div>
          ))}
          {myProductsQuery.data?.length === 0 && (
            <p className="text-sm text-gray-500">У вас ще немає доданих товарів.</p>
          )}
        </div>
      </div>
        </>
      )}
    </div>
  );
}
