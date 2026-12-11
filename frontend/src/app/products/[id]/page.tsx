"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { Eye, Heart, Loader2, Package, ShoppingCart, Star } from "lucide-react";
import { ProductGallery } from "@/components/ProductGallery";
import { cartApi, catalogApi, interactionsApi, usersApi } from "@/lib/api";

export default function ProductDetailPage() {
  const params = useParams<{ id: string }>();
  const router = useRouter();
  const queryClient = useQueryClient();
  const [addedToCart, setAddedToCart] = useState(false);
  const [rating, setRating] = useState(5);
  const [comment, setComment] = useState("");
  const recordedProductIdRef = useRef<string | null>(null);

  useEffect(() => {
    if (!params.id || recordedProductIdRef.current === params.id) return;
    recordedProductIdRef.current = params.id;
    interactionsApi.recordView(params.id).catch(() => {});
  }, [params.id]);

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

  const statsQuery = useQuery({
    queryKey: ["interactions", "stats", params.id],
    queryFn: () => interactionsApi.getStats(params.id),
    enabled: Boolean(params.id),
  });

  const reviewsQuery = useQuery({
    queryKey: ["interactions", "reviews", params.id],
    queryFn: () => interactionsApi.listReviews(params.id),
    enabled: Boolean(params.id),
  });

  const addToCartMutation = useMutation({
    mutationFn: (productId: string) => cartApi.setItem(productId, 1),
    onSuccess: () => {
      setAddedToCart(true);
      queryClient.invalidateQueries({ queryKey: ["cart"] });
    },
  });

  const toggleLikeMutation = useMutation({
    mutationFn: (productId: string) => interactionsApi.toggleLike(productId),
    onSuccess: () => {
      queryClient.invalidateQueries({
        queryKey: ["interactions", "stats", params.id],
      });
    },
  });

  const addReviewMutation = useMutation({
    mutationFn: (payload: { rating: number; comment: string }) =>
      interactionsApi.addReview(params.id, payload),
    onSuccess: () => {
      setComment("");
      setRating(5);
      queryClient.invalidateQueries({
        queryKey: ["interactions", "stats", params.id],
      });
      queryClient.invalidateQueries({
        queryKey: ["interactions", "reviews", params.id],
      });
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

  const handleToggleLike = () => {
    if (!user) {
      router.push("/login");
      return;
    }
    if (productQuery.data) {
      toggleLikeMutation.mutate(productQuery.data.id);
    }
  };

  const handleSubmitReview = (e: React.FormEvent) => {
    e.preventDefault();
    if (!user) {
      router.push("/login");
      return;
    }
    const trimmed = comment.trim();
    if (!trimmed) return;
    addReviewMutation.mutate({ rating, comment: trimmed });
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
                <div className="mt-2 flex flex-wrap items-center gap-4 text-sm text-gray-600">
                  <span className="inline-flex items-center gap-1.5">
                    <Star className="w-4 h-4 text-amber-400 fill-amber-400" />
                    <span className="font-medium text-gray-900">
                      {(statsQuery.data?.averageRating ?? 0).toFixed(1)}
                    </span>
                    <span className="text-gray-500">
                      ({statsQuery.data?.reviewsCount ?? 0} відгуків)
                    </span>
                  </span>
                  <span className="inline-flex items-center gap-1.5 text-gray-500">
                    <Eye className="w-4 h-4" />
                    {statsQuery.data?.viewsCount ?? 0}
                  </span>
                </div>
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
                <button
                  type="button"
                  disabled={toggleLikeMutation.isPending}
                  onClick={handleToggleLike}
                  aria-label="Вподобати товар"
                  className={`px-4 py-3 rounded-lg border text-sm font-medium flex items-center gap-2 transition-colors disabled:opacity-50 ${
                    statsQuery.data?.likedByMe
                      ? "border-red-200 bg-red-50 text-red-600"
                      : "border-gray-200 bg-white text-gray-700 hover:bg-gray-50"
                  }`}
                >
                  <Heart
                    className={`w-4 h-4 ${
                      statsQuery.data?.likedByMe
                        ? "fill-red-500 text-red-500"
                        : "text-gray-500"
                    }`}
                  />
                  <span>{statsQuery.data?.likesCount ?? 0}</span>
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

        {productQuery.data && (
          <section className="mt-8 bg-white rounded-xl border border-gray-200 p-6 space-y-6">
            <div className="flex items-center justify-between gap-4">
              <h2 className="text-xl font-bold text-gray-900">
                Відгуки покупців
              </h2>
              <span className="text-sm text-gray-500">
                Всього: {reviewsQuery.data?.length ?? statsQuery.data?.reviewsCount ?? 0}
              </span>
            </div>

            {user ? (
              <form
                onSubmit={handleSubmitReview}
                className="border border-gray-200 rounded-lg p-4 space-y-4 bg-gray-50/50"
              >
                <div className="flex flex-wrap items-center gap-3">
                  <span className="text-sm font-medium text-gray-700">
                    Ваша оцінка:
                  </span>
                  <div className="flex items-center gap-1">
                    {[1, 2, 3, 4, 5].map((value) => (
                      <button
                        key={value}
                        type="button"
                        onClick={() => setRating(value)}
                        aria-label={`Оцінка ${value}`}
                        className="p-1 rounded hover:bg-gray-100"
                      >
                        <Star
                          className={`w-5 h-5 ${
                            value <= rating
                              ? "text-amber-400 fill-amber-400"
                              : "text-gray-300"
                          }`}
                        />
                      </button>
                    ))}
                  </div>
                </div>

                <div>
                  <label
                    htmlFor="review-comment"
                    className="block text-sm font-medium text-gray-700 mb-1"
                  >
                    Коментар
                  </label>
                  <textarea
                    id="review-comment"
                    rows={3}
                    required
                    value={comment}
                    onChange={(e) => setComment(e.target.value)}
                    disabled={addReviewMutation.isPending}
                    placeholder="Поділіться враженнями про товар..."
                    className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm text-gray-900 focus:outline-none focus:ring-2 focus:ring-[#00a046]"
                  />
                </div>

                {addReviewMutation.error && (
                  <p className="text-sm text-red-600">
                    {addReviewMutation.error.message}
                  </p>
                )}

                <button
                  type="submit"
                  disabled={addReviewMutation.isPending || !comment.trim()}
                  className="px-4 py-2 rounded-lg bg-[#00a046] hover:bg-[#008a3c] text-white text-sm font-medium disabled:opacity-50 inline-flex items-center gap-2"
                >
                  {addReviewMutation.isPending && (
                    <Loader2 className="w-4 h-4 animate-spin" />
                  )}
                  Залишити відгук
                </button>
              </form>
            ) : (
              <div className="border border-gray-200 rounded-lg p-4 text-sm text-gray-600 bg-gray-50/50">
                Щоб залишити відгук, будь ласка,{" "}
                <Link href="/login" className="text-[#00a046] font-medium hover:underline">
                  увійдіть в акаунт
                </Link>
                .
              </div>
            )}

            {reviewsQuery.isLoading && (
              <p className="text-sm text-gray-500">Завантаження відгуків...</p>
            )}
            {reviewsQuery.error && (
              <p className="text-sm text-red-600">
                {reviewsQuery.error.message}
              </p>
            )}
            {reviewsQuery.data && reviewsQuery.data.length === 0 && (
              <p className="text-sm text-gray-500">
                Ще немає відгуків. Будьте першим!
              </p>
            )}
            {reviewsQuery.data && reviewsQuery.data.length > 0 && (
              <ul className="divide-y divide-gray-200">
                {reviewsQuery.data.map((review) => (
                  <li key={review.id} className="py-4 first:pt-0 last:pb-0 space-y-2">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex items-center gap-3">
                        <span className="font-medium text-sm text-gray-900">
                          {review.authorName}
                        </span>
                        <div className="flex items-center gap-0.5">
                          {[1, 2, 3, 4, 5].map((value) => (
                            <Star
                              key={value}
                              className={`w-4 h-4 ${
                                value <= review.rating
                                  ? "text-amber-400 fill-amber-400"
                                  : "text-gray-300"
                              }`}
                            />
                          ))}
                        </div>
                      </div>
                      <span className="text-xs text-gray-500">
                        {new Date(review.createdAt).toLocaleDateString("uk-UA")}
                      </span>
                    </div>
                    <p className="text-sm text-gray-700 leading-relaxed">
                      {review.comment}
                    </p>
                  </li>
                ))}
              </ul>
            )}
          </section>
        )}
      </main>
    </div>
  );
}
