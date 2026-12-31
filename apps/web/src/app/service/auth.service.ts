import { DestroyRef, inject, Injectable, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { catchError, finalize, map, Observable, of, shareReplay, switchMap, tap } from 'rxjs';
import type { UserProfile } from './user.service';
import { API } from './api';

interface Session {
  user: UserProfile;
  expiresAt: string;
  sessionId: string;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly session = signal<Session | null>(null);
  // True while the first request waits for the server, which may be waking up.
  readonly checking = signal(false);
  private initialCheck?: Observable<void>;
  private expiry?: ReturnType<typeof setTimeout>;
  private readonly changes = typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel('jobhub-auth');

  constructor() {
    // Other tabs share the cookie. Discard old forms and data before using a different session.
    if (this.changes) this.changes.onmessage = () => window.location.reload();
    inject(DestroyRef).onDestroy(() => {
      clearTimeout(this.expiry);
      this.changes?.close();
    });
  }

  restore(): Observable<void> {
    if (this.initialCheck) return this.initialCheck;
    this.checking.set(true);
    // A sleeping backend can take longer than a normal request to restore a session.
    return this.initialCheck = this.http.get<Session | null>(API + '/auth/session', { timeout: 42000 }).pipe(
      tap(session => this.setSession(session)),
      map(() => undefined),
      catchError(() => {
        // A failed connection should not permanently turn a valid session into a guest.
        this.initialCheck = undefined;
        return of(undefined);
      }),
      finalize(() => this.checking.set(false)),
      shareReplay(1)
    );
  }

  login(email: string, password: string): Observable<Session> {
    return this.signIn('/auth/login', {email: email.trim(), password});
  }

  // Creates the account that waits for this emailed link and signs in to it.
  confirmEmail(token: string, password: string): Observable<Session> {
    return this.signIn('/auth/confirm-email', {token, password});
  }

  private signIn(path: string, body: object): Observable<Session> {
    // Finish the session check first, so its late answer cannot replace the new session.
    return this.restore().pipe(
      switchMap(() => this.http.post<Session>(API + path, body)),
      tap(session => {
        this.setSession(session);
        this.changes?.postMessage('changed');
      })
    );
  }

  forgotPassword(email: string): Observable<void> {
    return this.restore().pipe(
      switchMap(() => this.http.post<void>(API + '/auth/forgot-password', {email: email.trim()})));
  }

  resetPassword(token: string, password: string): Observable<void> {
    return this.restore().pipe(
      switchMap(() => this.http.post<void>(API + '/auth/reset-password', {token, password})),
      tap(() => {
        // The server also signs this browser out, so clear the menu here and in other tabs.
        if (!this.isLoggedIn()) return;
        this.setSession(null);
        this.changes?.postMessage('changed');
      })
    );
  }

  logout(): Observable<void> {
    return this.http.post<void>(API + '/auth/logout', {}).pipe(
      tap(() => {
        this.setSession(null);
        this.changes?.postMessage('changed');
        void this.router.navigate(['/login'], {replaceUrl: true});
      })
    );
  }

  sessionId(): string | undefined { return this.session()?.sessionId; }
  isLoggedIn(): boolean { return this.session() !== null; }
  getRole(): UserProfile['role'] | undefined { return this.session()?.user.role; }
  isAdmin(): boolean { return this.getRole() === 'ADMIN'; }
  isUser(): boolean { return this.getRole() === 'USER'; }

  expire(): void {
    if (!this.isLoggedIn()) return;
    this.setSession(null);
    void this.router.navigate(['/login'], {replaceUrl: true, state: {expired: true}});
  }

  private setSession(session: Session | null): void {
    clearTimeout(this.expiry);
    this.session.set(session);
    this.initialCheck = of(undefined);
    if (session) {
      this.expiry = setTimeout(() => this.expire(), Math.max(0, Date.parse(session.expiresAt) - Date.now()));
    }
  }
}
