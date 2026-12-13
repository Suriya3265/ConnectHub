import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { tap } from 'rxjs';
import { AuthResponse, LoginRequest, RegisterRequest, UserProfile } from './auth.models';

const API_ROOT = '/api';
const SESSION_STORAGE_KEY = 'connecthub.session';

interface StoredSession {
  accessToken: string;
  user: UserProfile;
  expiresAt: number;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private currentSession = this.restoreSession();
  private readonly accessToken = signal<string | null>(this.currentSession?.accessToken ?? null);
  readonly user = signal<UserProfile | null>(this.currentSession?.user ?? null);

  get token(): string | null {
    return this.accessToken();
  }

  register(request: RegisterRequest) {
    return this.http.post<AuthResponse>(`${API_ROOT}/auth/register`, request).pipe(
      tap((response) => this.setSession(response)),
    );
  }

  login(request: LoginRequest) {
    return this.http.post<AuthResponse>(`${API_ROOT}/auth/login`, request).pipe(
      tap((response) => this.setSession(response)),
    );
  }

  logout(): void {
    this.accessToken.set(null);
    this.user.set(null);
    this.removeStoredSession();
  }

  updateUserProfile(updated: Pick<UserProfile, 'displayName' | 'bio'>): void {
    const currentUser = this.user();
    const session = this.currentSession;
    if (!currentUser || !session) return;
    const user = { ...currentUser, ...updated };
    this.user.set(user);
    this.currentSession = { ...session, user, accessToken: this.accessToken() ?? session.accessToken };
    this.storeSession(this.currentSession);
  }

  private setSession(response: AuthResponse): void {
    this.accessToken.set(response.accessToken);
    this.user.set(response.user);
    const session: StoredSession = {
      accessToken: response.accessToken,
      user: response.user,
      expiresAt: Date.now() + response.expiresIn * 1000,
    };
    this.currentSession = session;
    this.storeSession(session);
  }

  private restoreSession(): StoredSession | null {
    try {
      const serialized = sessionStorage.getItem(SESSION_STORAGE_KEY);
      if (!serialized) return null;

      const session = JSON.parse(serialized) as StoredSession;
      if (
        typeof session.accessToken !== 'string' ||
        !session.accessToken ||
        typeof session.expiresAt !== 'number' ||
        !Number.isFinite(session.expiresAt) ||
        session.expiresAt <= Date.now() ||
        typeof session.user?.id !== 'number' ||
        typeof session.user.displayName !== 'string' ||
        typeof session.user.email !== 'string'
      ) {
        this.removeStoredSession();
        return null;
      }
      return session;
    } catch {
      this.removeStoredSession();
      return null;
    }
  }

  private storeSession(session: StoredSession): void {
    try {
      sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(session));
    } catch {
      // Keep the active session in memory if browser storage is unavailable.
    }
  }

  private removeStoredSession(): void {
    try {
      sessionStorage.removeItem(SESSION_STORAGE_KEY);
    } catch {
      // There is nothing else to clear when browser storage is unavailable.
    }
  }
}
