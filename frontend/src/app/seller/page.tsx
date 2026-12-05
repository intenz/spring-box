"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import { Trash2, Upload } from "lucide-react";
import { catalogApi, MediaType, sellerCatalogApi } from "@/lib/api";

export default function SellerPage() {
  const queryClient = useQueryClient();

  const segmentsQuery = useQuery({
    queryKey: ["catalog", "segments"],
    queryFn: catalogApi.listSegments,
  });

  const myProductsQuery = useQuery({
    queryKey: ["seller", "products"],
    queryFn: sellerCatalogApi.listMyProducts,
  });

  const allCategories = (segmentsQuery.data ?? []).flatMap((s) =>
    s.categories.map((c) => ({ ...c, segmentName: s.name }))
  );

  const [categoryId, setCategoryId] = useState("");
  const [title, setTitle] = useState("");
  const [price, setPrice] = useState("19999");
  const [stockQuantity, setStockQuantity] = useState("5");
  const [description, setDescription] = useState("");
  const [files, setFiles] = useState<File[]>([]);
  const [uploadStatus, setUploadStatus] = useState<string | null>(null);

  const createMutation = useMutation({
    mutationFn: async () => {
      const selectedCategory = categoryId || allCategories[0]?.id;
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
            <select
              value={categoryId || allCategories[0]?.id || ""}
              onChange={(e) => setCategoryId(e.target.value)}
              className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm bg-white"
            >
              {allCategories.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.segmentName} → {c.name}
                </option>
              ))}
            </select>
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
    </div>
  );
}
