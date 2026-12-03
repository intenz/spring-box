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
