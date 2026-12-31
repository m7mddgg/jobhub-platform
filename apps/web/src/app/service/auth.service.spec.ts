import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router } from '@angular/router';
import { vi } from 'vitest';
import { AuthService } from './auth.service';
import { API } from './api';

describe('AuthService', () => {
  let http: HttpTestingController;
  let auth: AuthService;
  const session = {sessionId: 'A', user: {id: 7, role: 'USER'}, expiresAt: '2099-01-01T00:00:00Z'};

  beforeEach(() => {
    session.expiresAt = new Date(Date.now() + 3600000).toISOString();
    TestBed.configureTestingModule({providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]});
    http = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  });
  afterEach(() => http.verify());

  it('retries a failed session lookup on the next navigation', () => {
    auth.restore().subscribe();
    http.expectOne(API + '/auth/session').flush(null, {status: 503, statusText: 'Offline'});
    expect(auth.isLoggedIn()).toBe(false);
    auth.restore().subscribe();
    http.expectOne(API + '/auth/session').flush(session);
    expect(auth.isUser()).toBe(true);
  });

  it('restores the server session once before guard decisions', () => {
    auth.restore().subscribe();
    auth.restore().subscribe();
    http.expectOne(API + '/auth/session').flush(session);
    expect(auth.isUser()).toBe(true);
    expect(auth.isAdmin()).toBe(false);
    auth.logout().subscribe();
    http.expectOne(API + '/auth/logout').flush(null);
    expect(auth.isLoggedIn()).toBe(false);
  });

  it('uses only server-provided identity after successful login', () => {
    auth.login(' admin@example.org ', 'not-a-real-password').subscribe();
    http.expectNone(API + '/auth/login');
    expect(auth.checking()).toBe(true);
    http.expectOne(API + '/auth/session').flush(null);
    expect(auth.checking()).toBe(false);
    const req = http.expectOne(API + '/auth/login');
    expect(req.request.body).toEqual({email: 'admin@example.org', password: 'not-a-real-password'});
    expect(auth.isLoggedIn()).toBe(false);
    req.flush(session);
    expect(auth.isUser()).toBe(true);
    expect(auth.isAdmin()).toBe(false);
  });

  it('keeps an invalid login signed out', () => {
    auth.login('no@example.org', 'wrong').subscribe({error: () => {}});
    http.expectOne(API + '/auth/session').flush(null);
    http.expectOne(API + '/auth/login').flush({}, {status: 401, statusText: 'Unauthorized'});
    expect(auth.isLoggedIn()).toBe(false);
  });
});
