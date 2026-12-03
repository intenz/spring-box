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
    throw new Error(text || `HTTP ${res.status}`);
  }
  if (res.status === 204) {
    return undefined as T;
  }
  return res.json();
}
