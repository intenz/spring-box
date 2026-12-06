"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import {
  adminApi,
  adminCatalogApi,
  catalogApi,
  CategoryStatus,
  Role,
} from "@/lib/api";

const CYRILLIC_MAP: Record<string, string> = {
  а: "a",
  б: "b",
  в: "v",
  г: "h",
  ґ: "g",
  д: "d",
  е: "e",
  є: "ye",
  ж: "zh",
  з: "z",
  и: "y",
  і: "i",
  ї: "yi",
  й: "y",
  к: "k",
  л: "l",
  м: "m",
  н: "n",
  о: "o",
  п: "p",
  р: "r",
  с: "s",
  т: "t",
  у: "u",
  ф: "f",
  х: "kh",
  ц: "ts",
  ч: "ch",
  ш: "sh",
  щ: "shch",
  ь: "",
  ю: "yu",
  я: "ya",
  ы: "y",
  э: "e",
  ё: "yo",
  ъ: "",
};

function slugify(value: string): string {
  return value
    .toLowerCase()
    .split("")
    .map((ch) => CYRILLIC_MAP[ch] ?? ch)
    .join("")
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");
}

const STATUS_BADGE_CLASSES: Record<CategoryStatus, string> = {
  ACTIVE: "bg-green-100 text-green-800 border-green-200",
  PENDING: "bg-amber-100 text-amber-800 border-amber-200",
  ARCHIVED: "bg-gray-100 text-gray-700 border-gray-200",
};

export default function AdminPage() {
  const queryClient = useQueryClient();

  const usersQuery = useQuery({
    queryKey: ["admin", "users"],
    queryFn: adminApi.listUsers,
  });

  const roleMutation = useMutation({
    mutationFn: ({ id, role }: { id: string; role: Role }) =>
      adminApi.updateRole(id, role),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["admin", "users"] });
    },
  });

  const segmentsQuery = useQuery({
    queryKey: ["catalog", "segments", "all"],
    queryFn: () => catalogApi.listSegments({ includeEmpty: true }),
  });

  const categoriesQuery = useQuery({
    queryKey: ["admin", "categories"],
    queryFn: adminCatalogApi.listCategories,
  });

  const [segmentName, setSegmentName] = useState("");
  const [segmentSlug, setSegmentSlug] = useState("");
  const [segmentSlugEdited, setSegmentSlugEdited] = useState(false);
  const [segmentSortOrder, setSegmentSortOrder] = useState("0");

  const [catSegmentId, setCatSegmentId] = useState("");
  const [catName, setCatName] = useState("");
  const [catSlug, setCatSlug] = useState("");
  const [catSlugEdited, setCatSlugEdited] = useState(false);
  const [catSortOrder, setCatSortOrder] = useState("0");

  const [editingCategoryId, setEditingCategoryId] = useState<string | null>(null);
  const [editingCategoryName, setEditingCategoryName] = useState("");
  const [categoryTab, setCategoryTab] = useState<"PENDING" | "EXISTING">("PENDING");
  const [collapsedSegments, setCollapsedSegments] = useState<Record<string, boolean>>({});

  const invalidateCatalog = () => {
    queryClient.invalidateQueries({ queryKey: ["admin", "categories"] });
    queryClient.invalidateQueries({ queryKey: ["catalog", "segments"] });
  };

  const createSegmentMutation = useMutation({
    mutationFn: () =>
      adminCatalogApi.createSegment({
        name: segmentName.trim(),
        slug: (segmentSlug.trim() || slugify(segmentName)).trim(),
        sortOrder: Number(segmentSortOrder) || 0,
      }),
    onSuccess: () => {
      setSegmentName("");
      setSegmentSlug("");
      setSegmentSlugEdited(false);
      setSegmentSortOrder("0");
      invalidateCatalog();
    },
  });

  const segments = segmentsQuery.data ?? [];
  const effectiveCatSegmentId = catSegmentId || segments[0]?.id || "";

  const createCategoryMutation = useMutation({
    mutationFn: () => {
      if (!effectiveCatSegmentId) {
        throw new Error("Оберіть сегмент");
      }
      return adminCatalogApi.createCategory({
        segmentId: effectiveCatSegmentId,
        name: catName.trim(),
        slug: (catSlug.trim() || slugify(catName)).trim(),
        sortOrder: Number(catSortOrder) || 0,
      });
    },
    onSuccess: () => {
      setCatName("");
      setCatSlug("");
      setCatSlugEdited(false);
      setCatSortOrder("0");
      invalidateCatalog();
    },
  });

  const updateCategoryMutation = useMutation({
    mutationFn: ({
      id,
      payload,
    }: {
      id: string;
      payload: {
        segmentId?: string;
        name?: string;
        slug?: string;
        sortOrder?: number;
        status?: CategoryStatus;
      };
    }) => adminCatalogApi.updateCategory(id, payload),
    onSuccess: () => {
      setEditingCategoryId(null);
      setEditingCategoryName("");
      invalidateCatalog();
    },
  });

  const deleteCategoryMutation = useMutation({
    mutationFn: adminCatalogApi.deleteCategory,
    onSuccess: invalidateCatalog,
  });

  const errorMessage = usersQuery.error?.message || roleMutation.error?.message;
  const catalogErrorMessage =
    categoriesQuery.error?.message ||
    segmentsQuery.error?.message ||
    createSegmentMutation.error?.message ||
    createCategoryMutation.error?.message ||
    updateCategoryMutation.error?.message ||
    deleteCategoryMutation.error?.message;

  return (
    <div className="max-w-5xl mx-auto p-6 space-y-6">
      <Link href="/" className="text-sm text-[#00a046] hover:underline inline-block">
        ← На головну
      </Link>
      <div className="bg-white rounded-xl border border-gray-200 p-6">
        <h1 className="text-xl font-bold mb-4">Адмін-панель (RBAC)</h1>
        {usersQuery.isLoading && <p className="text-sm text-gray-500 mb-3">Завантаження...</p>}
        {errorMessage && <p className="text-sm text-red-600 mb-3">{errorMessage}</p>}
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="border-b text-gray-500">
              <tr>
                <th className="py-2">Email</th>
                <th className="py-2">Ім&apos;я</th>
                <th className="py-2">Роль</th>
                <th className="py-2">Дія</th>
              </tr>
            </thead>
            <tbody>
              {(usersQuery.data?.content ?? []).map((u) => (
                <tr key={u.id} className="border-b last:border-0">
                  <td className="py-2">{u.email}</td>
                  <td className="py-2">{u.fullName || "—"}</td>
                  <td className="py-2 font-medium">{u.role}</td>
                  <td className="py-2">
                    <select
                      value={u.role}
                      disabled={roleMutation.isPending}
                      onChange={(e) =>
                        roleMutation.mutate({ id: u.id, role: e.target.value as Role })
                      }
                      className="border border-gray-300 rounded px-2 py-1 text-xs bg-white disabled:opacity-50"
                    >
                      <option value="BUYER">BUYER</option>
                      <option value="SELLER">SELLER</option>
                      <option value="ADMIN">ADMIN</option>
                    </select>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* Category & Segment Management */}
      <div className="bg-white rounded-xl border border-gray-200 p-6 space-y-6">
        <h2 className="text-xl font-bold">Керування категоріями та сегментами</h2>

        {catalogErrorMessage && (
          <div className="p-3 rounded-lg bg-red-50 text-red-700 text-sm border border-red-200">
            {catalogErrorMessage}
          </div>
        )}

        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          {/* Create Segment Form */}
          <form
            onSubmit={(e) => {
              e.preventDefault();
              createSegmentMutation.mutate();
            }}
            className="p-4 rounded-lg border border-gray-200 bg-gray-50 space-y-3"
          >
            <h3 className="text-sm font-semibold text-gray-900">
              Новий сегмент
            </h3>
            <div>
              <label className="block text-xs font-medium text-gray-700 mb-1">
                Назва сегмента
              </label>
              <input
                type="text"
                required
                value={segmentName}
                onChange={(e) => {
                  const val = e.target.value;
                  setSegmentName(val);
                  if (!segmentSlugEdited) {
                    setSegmentSlug(slugify(val));
                  }
                }}
                placeholder="Наприклад: Електроніка"
                className="w-full px-3 py-1.5 border border-gray-300 rounded text-sm bg-white"
              />
            </div>
            <div className="grid grid-cols-3 gap-2">
              <div className="col-span-2">
                <label className="block text-xs font-medium text-gray-700 mb-1">
                  Slug
                </label>
                <input
                  type="text"
                  required
                  value={segmentSlug}
                  onChange={(e) => {
                    setSegmentSlug(e.target.value);
                    setSegmentSlugEdited(true);
                  }}
                  placeholder="elektronika"
                  className="w-full px-3 py-1.5 border border-gray-300 rounded text-sm bg-white"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-700 mb-1">
                  Порядок
                </label>
                <input
                  type="number"
                  value={segmentSortOrder}
                  onChange={(e) => setSegmentSortOrder(e.target.value)}
                  className="w-full px-3 py-1.5 border border-gray-300 rounded text-sm bg-white"
                />
              </div>
            </div>
            <button
              type="submit"
              disabled={createSegmentMutation.isPending}
              className="px-4 py-1.5 rounded bg-[#00a046] hover:bg-[#008a3c] text-white text-sm font-medium disabled:opacity-50"
            >
              {createSegmentMutation.isPending ? "Створення..." : "Створити сегмент"}
            </button>
          </form>

          {/* Create Category Form */}
          <form
            onSubmit={(e) => {
              e.preventDefault();
              createCategoryMutation.mutate();
            }}
            className="p-4 rounded-lg border border-gray-200 bg-gray-50 space-y-3"
          >
            <h3 className="text-sm font-semibold text-gray-900">
              Нова категорія
            </h3>
            <div>
              <label className="block text-xs font-medium text-gray-700 mb-1">
                Сегмент
              </label>
              <select
                value={effectiveCatSegmentId}
                onChange={(e) => setCatSegmentId(e.target.value)}
                className="w-full px-3 py-1.5 border border-gray-300 rounded text-sm bg-white"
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
                Назва категорії
              </label>
              <input
                type="text"
                required
                value={catName}
                onChange={(e) => {
                  const val = e.target.value;
                  setCatName(val);
                  if (!catSlugEdited) {
                    setCatSlug(slugify(val));
                  }
                }}
                placeholder="Наприклад: Ноутбуки"
                className="w-full px-3 py-1.5 border border-gray-300 rounded text-sm bg-white"
              />
            </div>
            <div className="grid grid-cols-3 gap-2">
              <div className="col-span-2">
                <label className="block text-xs font-medium text-gray-700 mb-1">
                  Slug
                </label>
                <input
                  type="text"
                  required
                  value={catSlug}
                  onChange={(e) => {
                    setCatSlug(e.target.value);
                    setCatSlugEdited(true);
                  }}
                  placeholder="noutbuky"
                  className="w-full px-3 py-1.5 border border-gray-300 rounded text-sm bg-white"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-700 mb-1">
                  Порядок
                </label>
                <input
                  type="number"
                  value={catSortOrder}
                  onChange={(e) => setCatSortOrder(e.target.value)}
                  className="w-full px-3 py-1.5 border border-gray-300 rounded text-sm bg-white"
                />
              </div>
            </div>
            <button
              type="submit"
              disabled={createCategoryMutation.isPending || segments.length === 0}
              className="px-4 py-1.5 rounded bg-[#00a046] hover:bg-[#008a3c] text-white text-sm font-medium disabled:opacity-50"
            >
              {createCategoryMutation.isPending ? "Створення..." : "Створити категорію"}
            </button>
          </form>
        </div>

        {/* Categories Table with Tabs */}
        <div>
          {(() => {
            const allCategories = categoriesQuery.data ?? [];
            const pendingCategories = allCategories.filter((c) => c.status === "PENDING");
            const existingCategories = allCategories.filter((c) => c.status !== "PENDING");
            const displayedCategories =
              categoryTab === "PENDING" ? pendingCategories : existingCategories;

            const groupedBySegment = new Map<string, typeof displayedCategories>();
            for (const item of displayedCategories) {
              const key = item.segmentName || "Без сегмента";
              const list = groupedBySegment.get(key) ?? [];
              list.push(item);
              groupedBySegment.set(key, list);
            }

            return (
              <>
                <div className="flex flex-wrap items-center gap-2 border-b border-gray-200 mb-3 pb-2">
                  <button
                    type="button"
                    onClick={() => setCategoryTab("PENDING")}
                    className={`px-3 py-1.5 rounded text-sm font-medium transition-colors ${
                      categoryTab === "PENDING"
                        ? "bg-amber-100 text-amber-900 border border-amber-300"
                        : "text-gray-600 hover:bg-gray-100"
                    }`}
                  >
                    Очікують верифікації ({pendingCategories.length})
                  </button>
                  <button
                    type="button"
                    onClick={() => setCategoryTab("EXISTING")}
                    className={`px-3 py-1.5 rounded text-sm font-medium transition-colors ${
                      categoryTab === "EXISTING"
                        ? "bg-green-100 text-[#00a046] border border-green-300"
                        : "text-gray-600 hover:bg-gray-100"
                    }`}
                  >
                    Існуючі категорії ({existingCategories.length})
                  </button>
                </div>
                {categoriesQuery.isLoading && (
                  <p className="text-sm text-gray-500 mb-2">Завантаження категорій...</p>
                )}
                {!categoriesQuery.isLoading && displayedCategories.length === 0 ? (
                  <p className="py-4 text-center text-sm text-gray-500">
                    {categoryTab === "PENDING"
                      ? "Немає категорій, що очікують верифікації."
                      : "Існуючих категорій ще немає."}
                  </p>
                ) : (
                  <div className="space-y-4">
                    {Array.from(groupedBySegment.entries()).map(([segmentName, items]) => {
                      const collapseKey = `${categoryTab}:${segmentName}`;
                      const isCollapsed = Boolean(collapsedSegments[collapseKey]);
                      return (
                      <div
                        key={segmentName}
                        className="rounded-lg border border-gray-200 overflow-hidden"
                      >
                        <button
                          type="button"
                          onClick={() =>
                            setCollapsedSegments((prev) => ({
                              ...prev,
                              [collapseKey]: !prev[collapseKey],
                            }))
                          }
                          className="w-full bg-gray-50 hover:bg-gray-100 px-3 py-2 border-b border-gray-200 flex items-center justify-between text-left transition-colors"
                        >
                          <span className="text-sm font-semibold text-gray-800 flex items-center gap-2">
                            <span className="text-xs text-gray-500">
                              {isCollapsed ? "▸" : "▾"}
                            </span>
                            {segmentName}
                          </span>
                          <span className="text-xs text-gray-500 font-medium">
                            {items.length}
                          </span>
                        </button>
                        {!isCollapsed && (
                        <div className="overflow-x-auto px-3">
                          <table className="w-full text-sm text-left">
                            <thead className="border-b text-gray-500">
                              <tr>
                                <th className="py-2 pr-3">Назва</th>
                                <th className="py-2 pr-3">Slug</th>
                                <th className="py-2 pr-3">Статус</th>
                                <th className="py-2">Дії</th>
                              </tr>
                            </thead>
                            <tbody>
                              {items.map((c) => {
                  const isEditing = editingCategoryId === c.id;
                  const isMutating =
                    updateCategoryMutation.isPending ||
                    deleteCategoryMutation.isPending;
                  return (
                    <tr key={c.id} className="border-b last:border-0">
                      <td className="py-2 pr-3">
                        {isEditing ? (
                          <div className="flex items-center gap-1.5">
                            <input
                              type="text"
                              value={editingCategoryName}
                              onChange={(e) => setEditingCategoryName(e.target.value)}
                              className="px-2 py-1 border border-gray-300 rounded text-xs w-44"
                            />
                            <button
                              type="button"
                              disabled={isMutating || !editingCategoryName.trim()}
                              onClick={() =>
                                updateCategoryMutation.mutate({
                                  id: c.id,
                                  payload: { name: editingCategoryName.trim() },
                                })
                              }
                              className="px-2 py-1 rounded bg-[#00a046] text-white text-xs disabled:opacity-50"
                            >
                              Зберегти
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                setEditingCategoryId(null);
                                setEditingCategoryName("");
                              }}
                              className="px-2 py-1 rounded border border-gray-300 text-xs text-gray-600 hover:bg-gray-50"
                            >
                              Скасувати
                            </button>
                          </div>
                        ) : (
                          <span className="font-medium text-gray-900">{c.name}</span>
                        )}
                      </td>
                      <td className="py-2 pr-3 text-gray-500 font-mono text-xs">
                        {c.slug}
                      </td>
                      <td className="py-2 pr-3">
                        <span
                          className={`inline-block px-2 py-0.5 text-xs font-medium rounded border ${STATUS_BADGE_CLASSES[c.status]}`}
                        >
                          {c.status}
                        </span>
                      </td>
                      <td className="py-2">
                        <div className="flex flex-wrap items-center gap-2">
                          {c.status === "PENDING" && (
                            <button
                              type="button"
                              disabled={isMutating}
                              onClick={() =>
                                updateCategoryMutation.mutate({
                                  id: c.id,
                                  payload: { status: "ACTIVE" },
                                })
                              }
                              className="px-2.5 py-1 rounded bg-[#00a046] hover:bg-[#008a3c] text-white text-xs font-medium disabled:opacity-50"
                            >
                              Схвалити
                            </button>
                          )}
                          {!isEditing && (
                            <button
                              type="button"
                              disabled={isMutating}
                              onClick={() => {
                                setEditingCategoryId(c.id);
                                setEditingCategoryName(c.name);
                              }}
                              className="px-2.5 py-1 rounded border border-gray-300 text-xs text-gray-700 hover:bg-gray-50 disabled:opacity-50"
                            >
                              Редагувати
                            </button>
                          )}
                          {c.status === "ACTIVE" && (
                            <button
                              type="button"
                              disabled={isMutating}
                              onClick={() =>
                                updateCategoryMutation.mutate({
                                  id: c.id,
                                  payload: { status: "ARCHIVED" },
                                })
                              }
                              className="px-2.5 py-1 rounded border border-gray-300 text-xs text-gray-700 hover:bg-gray-50 disabled:opacity-50"
                            >
                              Архівувати
                            </button>
                          )}
                          {c.status === "ARCHIVED" && (
                            <button
                              type="button"
                              disabled={isMutating}
                              onClick={() =>
                                updateCategoryMutation.mutate({
                                  id: c.id,
                                  payload: { status: "ACTIVE" },
                                })
                              }
                              className="px-2.5 py-1 rounded border border-green-300 text-xs text-[#00a046] hover:bg-green-50 disabled:opacity-50"
                            >
                              Активувати
                            </button>
                          )}
                          <button
                            type="button"
                            disabled={isMutating}
                            onClick={() => deleteCategoryMutation.mutate(c.id)}
                            className="px-2.5 py-1 rounded border border-red-200 text-xs text-red-600 hover:bg-red-50 disabled:opacity-50"
                          >
                            Видалити
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
                            </tbody>
                          </table>
                        </div>
                        )}
                      </div>
                      );
                    })}
                  </div>
                )}
              </>
            );
          })()}
        </div>
      </div>
    </div>
  );
}
