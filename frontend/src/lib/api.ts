export type Role = "BUYER" | "SELLER" | "ADMIN";

export interface UserProfile {
  id: string;
  email: string;
  fullName: string | null;
  role: Role;
  status: "ACTIVE" | "BLOCKED";
  createdAt: string;
}

export interface AuthTokens {
  accessToken: string;
  idToken: string;
  refreshToken: string;
  expiresIn: number;
}

export interface RegisterPayload {
  email: string;
  password: string;
  fullName: string;
  role: Role;
}

export interface RegisterResponse {
  email: string;
  role: Role;
  confirmationRequired: boolean;
}

export interface ConfirmEmailPayload {
  email: string;
  code: string;
}

export interface ResetPasswordPayload {
  email: string;
  code: string;
  newPassword: string;
}

export interface LoginPayload {
  email: string;
  password: string;
}

export interface ApiResult<T> {
  data: T | null;
  error: string | null;
}

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
    public readonly errorCode?: string,
    public readonly fieldErrors?: Record<string, string>
  ) {
    super(message);
    this.name = "ApiError";
  }
}

export const API_BASE =
  process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080/api/v1";

const ERROR_CODE_MESSAGES: Record<string, string> = {
  INSUFFICIENT_STOCK: "Недостатньо товару на складі або товар знято з продажу.",
  CART_EMPTY: "Кошик порожній. Додайте товари перед оформленням замовлення.",
  ORDER_CANNOT_CANCEL: "Замовлення в поточному статусі вже не можна скасувати.",
  ORDER_ALREADY_CANCELLED: "Скасоване замовлення не можна змінювати.",
  ORDER_ACCESS_DENIED: "У вас немає доступу до цього замовлення.",
  PAYMENT_ALREADY_EXISTS: "Платіж для цього замовлення вже створено.",
  PAYMENT_INVALID_STATE: "Операція недоступна для поточного статусу оплати.",
  PAYMENT_ACCESS_DENIED: "У вас немає доступу до цього платежу.",
  INTERNAL_ERROR: "Внутрішня помилка сервера. Спробуйте пізніше.",
};

interface ParsedApiError {
  message: string;
  errorCode?: string;
  fieldErrors?: Record<string, string>;
}

function parseErrorResponse(rawText: string, status: number): ParsedApiError {
  if (!rawText) return { message: `HTTP ${status}` };
  try {
    const parsed = JSON.parse(rawText) as {
      detail?: string;
      message?: string;
      error?: string;
      errorCode?: string;
      fieldErrors?: Record<string, string>;
    };
    const localized = parsed.errorCode ? ERROR_CODE_MESSAGES[parsed.errorCode] : undefined;
    const message = localized || parsed.detail || parsed.message || parsed.error || rawText;
    return {
      message,
      errorCode: parsed.errorCode,
      fieldErrors: parsed.fieldErrors,
    };
  } catch {
    return { message: rawText };
  }
}

const AUTH_NO_REFRESH_PATHS = new Set([
  "/auth/login",
  "/auth/register",
  "/auth/refresh",
  "/auth/confirm",
  "/auth/forgot-password",
  "/auth/reset-password",
  "/auth/logout",
]);

let refreshPromise: Promise<boolean> | null = null;

async function tryRefreshSession(): Promise<boolean> {
  if (!refreshPromise) {
    refreshPromise = fetch(`${API_BASE}/auth/refresh`, {
      method: "POST",
      credentials: "include",
    })
      .then((res) => res.ok)
      .catch(() => false)
      .finally(() => {
        refreshPromise = null;
      });
  }
  return refreshPromise;
}

export interface ApiFetchOptions extends RequestInit {
  skipAuthRedirect?: boolean;
}

export async function apiFetch<T>(
  path: string,
  options: ApiFetchOptions = {}
): Promise<T> {
  const { skipAuthRedirect, ...fetchOptions } = options;
  const headers = new Headers(fetchOptions.headers);
  if (!headers.has("Content-Type") && fetchOptions.body) {
    headers.set("Content-Type", "application/json");
  }

  const doFetch = () =>
    fetch(`${API_BASE}${path}`, {
      ...fetchOptions,
      credentials: "include",
      headers,
    });

  let res = await doFetch();

  if (res.status === 401 && !AUTH_NO_REFRESH_PATHS.has(path)) {
    const refreshed = await tryRefreshSession();
    if (refreshed) {
      res = await doFetch();
    } else if (!skipAuthRedirect && typeof window !== "undefined") {
      const currentPath = window.location.pathname;
      if (currentPath !== "/login" && currentPath !== "/register") {
        window.location.href = "/login";
      }
    }
  }

  if (!res.ok) {
    const text = await res.text();
    const parsed = parseErrorResponse(text, res.status);
    throw new ApiError(res.status, parsed.message, parsed.errorCode, parsed.fieldErrors);
  }
  if (res.status === 204) {
    return undefined as T;
  }
  return res.json();
}

/**
 * Wraps any async API call so UI components don't need repetitive try/catch blocks.
 */
export async function safeCall<T>(
  fn: () => Promise<T>,
  fallbackMessage = "Сталася помилка запиту"
): Promise<ApiResult<T>> {
  try {
    const data = await fn();
    return { data, error: null };
  } catch (err) {
    return {
      data: null,
      error: err instanceof Error ? err.message : fallbackMessage,
    };
  }
}

export const authApi = {
  register: (payload: RegisterPayload) =>
    apiFetch<RegisterResponse>("/auth/register", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
  confirm: (payload: ConfirmEmailPayload) =>
    apiFetch<{ email: string; confirmed: boolean }>("/auth/confirm", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
  login: (payload: LoginPayload) =>
    apiFetch<AuthTokens>("/auth/login", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
  logout: () =>
    apiFetch<void>("/auth/logout", {
      method: "POST",
    }),
  forgotPassword: (email: string) =>
    apiFetch<void>("/auth/forgot-password", {
      method: "POST",
      body: JSON.stringify({ email }),
    }),
  resetPassword: (payload: ResetPasswordPayload) =>
    apiFetch<void>("/auth/reset-password", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
};

export const usersApi = {
  getMe: () => apiFetch<UserProfile>("/users/me", { skipAuthRedirect: true }),
  updateMe: (fullName: string) =>
    apiFetch<UserProfile>("/users/me", {
      method: "PATCH",
      body: JSON.stringify({ fullName }),
    }),
};

export const sellerApi = {
  getDashboard: () =>
    apiFetch<{ status: string; message: string }>("/seller/dashboard"),
  suggestCategory: (payload: { segmentId: string; name: string }) =>
    apiFetch<AdminCategoryItem>("/seller/categories/suggest", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
};

export const adminApi = {
  listUsers: () => apiFetch<{ content: UserProfile[] }>("/admin/users"),
  updateRole: (id: string, role: Role) =>
    apiFetch<UserProfile>(`/admin/users/${id}/role`, {
      method: "PATCH",
      body: JSON.stringify({ role }),
    }),
};

export type MediaType = "IMAGE" | "VIDEO";

export type CategoryStatus = "ACTIVE" | "PENDING" | "ARCHIVED";

export interface CategoryItem {
  id: string;
  segmentId: string;
  name: string;
  slug: string;
  sortOrder: number;
}

export interface AdminCategoryItem {
  id: string;
  segmentId: string;
  segmentName: string;
  name: string;
  slug: string;
  sortOrder: number;
  status: CategoryStatus;
  createdBySub: string | null;
}

export interface SegmentItem {
  id: string;
  name: string;
  slug: string;
  sortOrder: number;
  categories: CategoryItem[];
}

export interface ProductMediaItem {
  id: string;
  s3Key: string;
  url: string;
  mediaType: MediaType;
  isMain: boolean;
  sortOrder: number;
}

export interface ProductItem {
  id: string;
  sellerSub: string;
  categoryId: string;
  title: string;
  slug: string;
  description: string | null;
  price: number;
  currency: string;
  stockQuantity: number;
  attributes: Record<string, string>;
  status: "DRAFT" | "ACTIVE" | "ARCHIVED";
  media: ProductMediaItem[];
  createdAt: string;
}

export interface CreateProductPayload {
  categoryId: string;
  title: string;
  description?: string;
  price: number;
  stockQuantity: number;
  attributes?: Record<string, string>;
}

export interface PresignResponse {
  s3Key: string;
  uploadUrl: string;
  publicUrl: string;
  expiresInSeconds: number;
}

export type ProductSort = "newest" | "price_asc" | "price_desc" | "relevance";

export interface CursorPageResponse<T> {
  items: T[];
  nextCursor: string | null;
  hasNext: boolean;
}

export interface ListProductsParams {
  q?: string;
  categoryId?: string;
  segmentId?: string;
  minPrice?: number;
  maxPrice?: number;
  inStock?: boolean;
  sort?: ProductSort;
  cursor?: string;
  limit?: number;
}

export const catalogApi = {
  listSegments: (options?: { includeEmpty?: boolean }) =>
    apiFetch<SegmentItem[]>(
      options?.includeEmpty ? "/catalog/segments?includeEmpty=true" : "/catalog/segments"
    ),
  listProducts: (params?: ListProductsParams): Promise<CursorPageResponse<ProductItem>> => {
    const sp = new URLSearchParams();
    if (params?.q) sp.set("q", params.q);
    if (params?.categoryId) sp.set("categoryId", params.categoryId);
    if (params?.segmentId) sp.set("segmentId", params.segmentId);
    if (params?.minPrice !== undefined) sp.set("minPrice", String(params.minPrice));
    if (params?.maxPrice !== undefined) sp.set("maxPrice", String(params.maxPrice));
    if (params?.inStock !== undefined) sp.set("inStock", String(params.inStock));
    if (params?.sort) sp.set("sort", params.sort);
    if (params?.cursor) sp.set("cursor", params.cursor);
    if (params?.limit !== undefined) sp.set("limit", String(params.limit));
    const qs = sp.toString();
    return apiFetch<CursorPageResponse<ProductItem>>(`/catalog/products${qs ? `?${qs}` : ""}`);
  },
  getProduct: (id: string) => apiFetch<ProductItem>(`/catalog/products/${id}`),
};

export const sellerCatalogApi = {
  listMyProducts: () => apiFetch<ProductItem[]>("/seller/products"),
  createProduct: (payload: CreateProductPayload) =>
    apiFetch<ProductItem>("/seller/products", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
  deleteProduct: (id: string) =>
    apiFetch<void>(`/seller/products/${id}`, { method: "DELETE" }),
  presignMedia: (fileName: string, contentType: string, mediaType: MediaType) =>
    apiFetch<PresignResponse>("/seller/media/presign", {
      method: "POST",
      body: JSON.stringify({ fileName, contentType, mediaType }),
    }),
  attachMedia: (
    productId: string,
    payload: { s3Key: string; url: string; mediaType: MediaType; isMain: boolean; sortOrder: number }
  ) =>
    apiFetch<ProductMediaItem>(`/seller/products/${productId}/media`, {
      method: "POST",
      body: JSON.stringify(payload),
    }),
};

export const adminCatalogApi = {
  listCategories: () => apiFetch<AdminCategoryItem[]>("/admin/categories"),
  createSegment: (payload: { name: string; slug: string; sortOrder: number }) =>
    apiFetch<SegmentItem>("/admin/segments", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
  createCategory: (payload: {
    segmentId: string;
    name: string;
    slug: string;
    sortOrder: number;
  }) =>
    apiFetch<CategoryItem>("/admin/categories", {
      method: "POST",
      body: JSON.stringify(payload),
    }),
  updateCategory: (
    id: string,
    payload: {
      segmentId?: string;
      name?: string;
      slug?: string;
      sortOrder?: number;
      status?: CategoryStatus;
    }
  ) =>
    apiFetch<AdminCategoryItem>(`/admin/categories/${id}`, {
      method: "PATCH",
      body: JSON.stringify(payload),
    }),
  deleteCategory: (id: string) =>
    apiFetch<void>(`/admin/categories/${id}`, { method: "DELETE" }),
};

export interface CartItem {
  productId: string;
  title: string;
  price: number;
  currency?: string;
  quantity: number;
  lineTotal: number;
  imageUrl?: string | null;
  stockQuantity?: number;
}

export interface CartResource {
  items: CartItem[];
  totalAmount: number;
  totalItems: number;
  currency?: string;
}

export type OrderStatus =
  | "NEW"
  | "PENDING_PAYMENT"
  | "PAID"
  | "PROCESSING"
  | "SHIPPED"
  | "DELIVERED"
  | "CANCELLED";

export type PaymentStatus = "PENDING" | "SUCCEEDED" | "FAILED" | "REFUNDED";

export interface PaymentResource {
  id: string;
  orderId: string;
  buyerSub: string;
  amount: number;
  currency: string;
  status: PaymentStatus;
  createdAt: string;
  updatedAt: string;
}

export type PaymentMethod = "CASH_ON_DELIVERY" | "ONLINE_TEST";

export interface OrderItemResource {
  id?: string;
  productId: string;
  sellerSub?: string;
  titleSnapshot: string;
  priceSnapshot: number;
  quantity: number;
  lineTotal: number;
  imageUrl?: string | null;
}

export interface OrderResource {
  id: string;
  orderNumber?: string;
  buyerSub?: string;
  status: OrderStatus;
  paymentMethod: PaymentMethod;
  totalAmount: number;
  currency: string;
  shippingAddress: string;
  recipientName: string;
  recipientPhone: string;
  items: OrderItemResource[];
  createdAt: string;
  updatedAt?: string;
}

export interface CheckoutPayload {
  shippingAddress: string;
  recipientName: string;
  recipientPhone: string;
  paymentMethod: PaymentMethod;
}

export const cartApi = {
  getCart: () => apiFetch<CartResource>("/cart", { skipAuthRedirect: true }),
  setItem: (productId: string, quantity: number) =>
    apiFetch<CartResource>(`/cart/items/${productId}`, {
      method: "PUT",
      body: JSON.stringify({ quantity }),
    }),
  removeItem: (productId: string) =>
    apiFetch<CartResource>(`/cart/items/${productId}`, {
      method: "DELETE",
    }),
  clearCart: () =>
    apiFetch<void>("/cart", {
      method: "DELETE",
    }),
};

export const ordersApi = {
  checkout: (payload: CheckoutPayload, idempotencyKey: string) =>
    apiFetch<OrderResource>("/orders", {
      method: "POST",
      headers: {
        "Idempotency-Key": idempotencyKey,
      },
      body: JSON.stringify(payload),
    }),
  listMy: () => apiFetch<OrderResource[]>("/orders/my"),
  getById: (id: string) => apiFetch<OrderResource>(`/orders/${id}`),
  cancel: (id: string) =>
    apiFetch<OrderResource>(`/orders/${id}/cancel`, {
      method: "POST",
    }),
};

export const sellerOrdersApi = {
  listOrders: () => apiFetch<OrderResource[]>("/seller/orders"),
  updateStatus: (id: string, status: OrderStatus) =>
    apiFetch<OrderResource>(`/seller/orders/${id}/status`, {
      method: "PATCH",
      body: JSON.stringify({ status }),
    }),
};

export const paymentsApi = {
  createIntent: (
    payload: { orderId: string; amount: number; currency: string },
    idempotencyKey: string
  ) =>
    apiFetch<PaymentResource>("/payments/intents", {
      method: "POST",
      headers: { "Idempotency-Key": idempotencyKey },
      body: JSON.stringify(payload),
    }),
  getByOrderId: (orderId: string) =>
    apiFetch<PaymentResource>(`/payments/order/${orderId}`),
  confirm: (id: string) =>
    apiFetch<PaymentResource>(`/payments/${id}/confirm`, {
      method: "POST",
    }),
  fail: (id: string) =>
    apiFetch<PaymentResource>(`/payments/${id}/fail`, {
      method: "POST",
    }),
};

export interface ProductStatsResource {
  productId: string;
  viewsCount: number;
  likesCount: number;
  averageRating: number;
  reviewsCount: number;
  likedByMe: boolean;
}

export interface ProductReviewResource {
  id: string;
  productId: string;
  authorName: string;
  rating: number;
  comment: string;
  createdAt: string;
}

export const interactionsApi = {
  getStats: (productId: string) =>
    apiFetch<ProductStatsResource>(`/interactions/products/${productId}/stats`, {
      skipAuthRedirect: true,
    }),
  recordView: (productId: string) =>
    apiFetch<void>(`/interactions/products/${productId}/view`, {
      method: "POST",
      skipAuthRedirect: true,
    }),
  toggleLike: (productId: string) =>
    apiFetch<{ liked: boolean; likesCount: number }>(
      `/interactions/products/${productId}/like`,
      {
        method: "POST",
      }
    ),
  listReviews: (productId: string) =>
    apiFetch<ProductReviewResource[]>(`/interactions/products/${productId}/reviews`, {
      skipAuthRedirect: true,
    }),
  addReview: (productId: string, payload: { rating: number; comment: string }) =>
    apiFetch<ProductReviewResource>(`/interactions/products/${productId}/reviews`, {
      method: "POST",
      body: JSON.stringify(payload),
    }),
};
