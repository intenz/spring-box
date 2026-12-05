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
    message: string
  ) {
    super(message);
    this.name = "ApiError";
  }
}

const API_BASE =
  process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080/api/v1";

export function getStoredToken(): string | null {
  if (typeof window === "undefined") return null;
  return localStorage.getItem("springbox_access_token");
}

export function setStoredTokens(tokens: AuthTokens) {
  localStorage.setItem("springbox_access_token", tokens.accessToken);
  localStorage.setItem("springbox_refresh_token", tokens.refreshToken);
}

export function clearStoredTokens() {
  localStorage.removeItem("springbox_access_token");
  localStorage.removeItem("springbox_refresh_token");
}

function parseErrorMessage(rawText: string, status: number): string {
  if (!rawText) return `HTTP ${status}`;
  try {
    const parsed = JSON.parse(rawText) as { detail?: string; message?: string; error?: string };
    return parsed.detail || parsed.message || parsed.error || rawText;
  } catch {
    return rawText;
  }
}

export async function apiFetch<T>(
  path: string,
  options: RequestInit = {}
): Promise<T> {
  const token = getStoredToken();
  const headers = new Headers(options.headers);
  if (!headers.has("Content-Type") && options.body) {
    headers.set("Content-Type", "application/json");
  }
  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }

  const res = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers,
  });

  if (!res.ok) {
    const text = await res.text();
    throw new ApiError(res.status, parseErrorMessage(text, res.status));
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
  getMe: () => apiFetch<UserProfile>("/users/me"),
  updateMe: (fullName: string) =>
    apiFetch<UserProfile>("/users/me", {
      method: "PATCH",
      body: JSON.stringify({ fullName }),
    }),
};

export const sellerApi = {
  getDashboard: () =>
    apiFetch<{ status: string; message: string }>("/seller/dashboard"),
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

export interface CategoryItem {
  id: string;
  segmentId: string;
  name: string;
  slug: string;
  sortOrder: number;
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

export const catalogApi = {
  listSegments: () => apiFetch<SegmentItem[]>("/catalog/segments"),
  listProducts: (params?: { categoryId?: string; segmentId?: string; q?: string }) => {
    const sp = new URLSearchParams();
    if (params?.categoryId) sp.set("categoryId", params.categoryId);
    if (params?.segmentId) sp.set("segmentId", params.segmentId);
    if (params?.q) sp.set("q", params.q);
    const qs = sp.toString();
    return apiFetch<{ content: ProductItem[] }>(`/catalog/products${qs ? `?${qs}` : ""}`);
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
