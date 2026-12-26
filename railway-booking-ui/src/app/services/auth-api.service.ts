import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, map, tap } from 'rxjs';
import { environment } from '../../environments/environment';
import { AuthSession, LoginRequest, UserRole } from '../models/auth.model';

const TOKEN_STORAGE_KEY = 'railway_booking_jwt';

@Injectable({ providedIn: 'root' })
export class AuthApiService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly baseUrl = environment.services.auth;

  private readonly sessionState = signal<AuthSession | null>(this.restoreSession());

  readonly session = this.sessionState.asReadonly();
  readonly isLoggedIn = computed(() => {
    const current = this.sessionState();
    if (!current) {
      return false;
    }
    return current.expiresAt === null || current.expiresAt > Date.now();
  });
  readonly username = computed(() => this.sessionState()?.username ?? '');
  readonly role = computed<UserRole>(() => this.sessionState()?.role ?? 'USER');
  readonly isAdmin = computed(() => this.role() === 'ADMIN');

  login(credentials: LoginRequest): Observable<AuthSession> {
    return this.http
      .post(`${this.baseUrl}/login`, credentials, { responseType: 'text' })
      .pipe(
        map((rawToken) => {
          const token = rawToken.trim();
          const parsed = this.decodeToken(token);
          if (!parsed) {
            throw new Error('Received an invalid JWT token from AuthService.');
          }
          return parsed;
        }),
        tap((session) => {
          this.persistToken(session.token);
          this.sessionState.set(session);
        }),
      );
  }

  logout(navigateToLogin = true): void {
    this.clearStorage();
    this.sessionState.set(null);
    if (navigateToLogin) {
      void this.router.navigate(['/login']);
    }
  }

  getToken(): string | null {
    const current = this.sessionState();
    if (!current) {
      return null;
    }
    if (current.expiresAt !== null && current.expiresAt <= Date.now()) {
      this.clearStorage();
      this.sessionState.set(null);
      return null;
    }
    return current.token;
  }

  decodeToken(token: string): AuthSession | null {
    try {
      const parts = token.split('.');
      if (parts.length < 2) {
        return null;
      }
      const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
      const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
      const payload = JSON.parse(atob(padded)) as {
        sub?: string;
        role?: string;
        exp?: number;
      };

      const normalizedRole = this.normalizeRole(payload.role);
      const expiresAt = typeof payload.exp === 'number' ? payload.exp * 1000 : null;

      return {
        token,
        username: payload.sub ?? 'Passenger',
        role: normalizedRole,
        expiresAt,
      };
    } catch {
      return null;
    }
  }

  private normalizeRole(rawRole?: string): UserRole {
    if (!rawRole) {
      return 'USER';
    }
    const clean = rawRole.trim().toUpperCase().replace(/^ROLE_/, '');
    return clean === 'ADMIN' ? 'ADMIN' : 'USER';
  }

  private restoreSession(): AuthSession | null {
    try {
      const token = localStorage.getItem(TOKEN_STORAGE_KEY);
      if (!token) {
        return null;
      }
      const parsed = this.decodeToken(token);
      if (!parsed || (parsed.expiresAt !== null && parsed.expiresAt <= Date.now())) {
        localStorage.removeItem(TOKEN_STORAGE_KEY);
        return null;
      }
      return parsed;
    } catch {
      return null;
    }
  }

  private persistToken(token: string): void {
    try {
      localStorage.setItem(TOKEN_STORAGE_KEY, token);
    } catch {
      // Ignore storage access restrictions
    }
  }

  private clearStorage(): void {
    try {
      localStorage.removeItem(TOKEN_STORAGE_KEY);
    } catch {
      // Ignore storage access restrictions
    }
  }
}
