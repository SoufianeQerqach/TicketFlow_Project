import { HttpInterceptorFn } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { environment } from '../../environments/environment';

const TOKEN_STORAGE_KEY = 'ticketflow_access_token';

interface DecodedToken {
  sub?: string;
  preferred_username?: string;
  realm_access?: { roles?: string[] };
  exp?: number;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly tokenSignal = signal<string | null>(this.readStoredToken());

  readonly token = this.tokenSignal.asReadonly();

  isAuthenticated(): boolean {
    const raw = this.tokenSignal();
    if (!raw) return false;
    const payload = this.decodePayload(raw);
    if (!payload) return true;
    return !payload.exp || payload.exp * 1000 > Date.now();
  }

  username(): string | null {
    const raw = this.tokenSignal();
    if (!raw) return null;
    const payload = this.decodePayload(raw);
    return payload?.preferred_username ?? payload?.sub ?? 'Utilisateur';
  }

  roles(): string[] {
    const raw = this.tokenSignal();
    if (!raw) return [];
    return this.decodePayload(raw)?.realm_access?.roles ?? [];
  }

  hasRole(role: string): boolean {
    return this.roles().includes(role);
  }

  setToken(token: string): void {
    const cleaned = token.trim();
    sessionStorage.setItem(TOKEN_STORAGE_KEY, cleaned);
    this.tokenSignal.set(cleaned);
  }

  async loginWithPassword(username: string, password: string): Promise<void> {
    const body = new URLSearchParams({
      grant_type: 'password',
      client_id: environment.keycloakClientId,
      username,
      password,
    });
    const res = await fetch(environment.keycloakTokenUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: body.toString(),
    });
    if (!res.ok) {
      throw new Error('Identifiants invalides ou serveur Keycloak indisponible.');
    }
    const data = (await res.json()) as { access_token?: string };
    if (!data.access_token) {
      throw new Error('Jeton JWT absent de la réponse.');
    }
    this.setToken(data.access_token);
  }

  logout(): void {
    sessionStorage.removeItem(TOKEN_STORAGE_KEY);
    this.tokenSignal.set(null);
  }

  private readStoredToken(): string | null {
    try {
      return sessionStorage.getItem(TOKEN_STORAGE_KEY);
    } catch {
      return null;
    }
  }

  private decodePayload(jwt: string): DecodedToken | null {
    try {
      const parts = jwt.split('.');
      if (parts.length < 2) return null;
      const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
      return JSON.parse(atob(base64)) as DecodedToken;
    } catch {
      return null;
    }
  }
}

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const token = auth.token();
  if (!token || !req.url.startsWith(environment.apiBaseUrl)) {
    return next(req);
  }
  return next(req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }));
};
