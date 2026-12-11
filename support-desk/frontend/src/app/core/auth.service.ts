import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, map, of, shareReplay, tap, finalize } from 'rxjs';
import { API_URL } from './config';
import { Me, Role, TokenResponse } from './models';

/**
 * Access token lives in memory (signal) only. The refresh token is an HttpOnly cookie the
 * browser sends to /api/auth/refresh - JavaScript can never read it (XSS-resistant).
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly tokenSig = signal<string | null>(null);
  readonly user = signal<Me | null>(null);
  readonly isLoggedIn = computed(() => this.user() !== null);
  readonly isStaff = computed(() => ['ADMIN', 'AGENT'].includes(this.user()?.role ?? ''));
  readonly isAdmin = computed(() => this.user()?.role === 'ADMIN');

  private refreshInFlight: Observable<string | null> | null = null;

  get token(): string | null {
    return this.tokenSig();
  }

  hasRole(...roles: Role[]): boolean {
    const r = this.user()?.role;
    return !!r && roles.includes(r);
  }

  login(email: string, password: string): Observable<Me> {
    return this.http
      .post<TokenResponse>(`${API_URL}/api/auth/login`, { email, password }, { withCredentials: true })
      .pipe(tap((r) => this.apply(r)), map((r) => r.user));
  }

  /** Single-flight refresh shared by concurrent 401s. Emits the new token or null. */
  refresh(): Observable<string | null> {
    if (!this.refreshInFlight) {
      this.refreshInFlight = this.http
        .post<TokenResponse>(`${API_URL}/api/auth/refresh`, {}, { withCredentials: true })
        .pipe(
          tap((r) => this.apply(r)),
          map((r) => r.accessToken),
          catchError(() => {
            this.clear();
            return of(null);
          }),
          finalize(() => (this.refreshInFlight = null)),
          shareReplay(1),
        );
    }
    return this.refreshInFlight;
  }

  logout(): void {
    this.http.post(`${API_URL}/api/auth/logout`, {}, { withCredentials: true }).subscribe({ error: () => undefined });
    this.clear();
    void this.router.navigate(['/login']);
  }

  private apply(r: TokenResponse): void {
    this.tokenSig.set(r.accessToken);
    this.user.set(r.user);
  }

  private clear(): void {
    this.tokenSig.set(null);
    this.user.set(null);
  }
}
