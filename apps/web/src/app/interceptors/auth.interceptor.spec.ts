import { TestBed } from '@angular/core/testing';
import { HttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { vi } from 'vitest';
import { AuthService } from '../service/auth.service';
import { AppModule } from '../app.module';
import { API } from '../service/api';

describe('AuthInterceptor', () => {
  const expire = vi.fn();
  let http: HttpTestingController;
  let client: HttpClient;

  beforeEach(() => {
    expire.mockClear();
    TestBed.configureTestingModule({
      imports: [AppModule],
      providers: [provideHttpClientTesting(), {provide: AuthService, useValue: {sessionId: () => 'active', expire}}]
    });
    http = TestBed.inject(HttpTestingController);
    client = TestBed.inject(HttpClient);
  });
  afterEach(() => http.verify());

  it('uses cookies and the API CSRF token on writes', () => {
    client.post(API + '/applications', {jobId: 1}).subscribe();
    const csrf = http.expectOne(API + '/auth/csrf');
    expect(csrf.request.withCredentials).toBe(true);
    csrf.flush({token: 'test-token'});
    const post = http.expectOne(API + '/applications');
    expect(post.request.withCredentials).toBe(true);
    expect(post.request.headers.get('X-XSRF-TOKEN')).toBe('test-token');
    expect(post.request.headers.get('X-JobHub-Session')).toBe('active');
    expect(post.request.headers.has('Authorization')).toBe(false);
    post.flush({});
  });

  it('retries a failed read once while the backend wakes up', () => {
    vi.useFakeTimers();
    try {
      const result = vi.fn();
      client.get(API + '/auth/session').subscribe(result);
      http.expectOne(API + '/auth/session').flush(null, {status: 502, statusText: 'Bad Gateway'});
      vi.advanceTimersByTime(1500);
      http.expectOne(API + '/auth/session').flush({sessionId: 'active'});
      expect(result).toHaveBeenCalledWith({sessionId: 'active'});
    } finally {
      vi.useRealTimers();
    }
  });

  it('retries the CSRF read but never repeats a submitted application', () => {
    vi.useFakeTimers();
    try {
      const error = vi.fn();
      client.post(API + '/applications', {jobId: 1}).subscribe({error});
      http.expectOne(API + '/auth/csrf').flush(null, {status: 504, statusText: 'Gateway Timeout'});
      vi.advanceTimersByTime(1500);
      http.expectOne(API + '/auth/csrf').flush({token: 'test-token'});
      http.expectOne(API + '/applications').flush(null, {status: 502, statusText: 'Bad Gateway'});
      vi.advanceTimersByTime(3000);
      expect(error).toHaveBeenCalledOnce();
      http.expectNone(API + '/applications');
    } finally {
      vi.useRealTimers();
    }
  });

  it('leaves unrelated URLs untouched', () => {
    client.post('https://example.org/jobs', {}).subscribe();
    const external = http.expectOne('https://example.org/jobs');
    expect(external.request.withCredentials).toBe(false);
    expect(external.request.headers.keys()).toEqual([]);
    external.flush({});
  });

  it('clears a rejected session', () => {
    client.get(API + '/users/me').subscribe({error: () => {}});
    http.expectOne(API + '/users/me').flush(null, {status: 401, statusText: 'Unauthorized'});
    expect(expire).toHaveBeenCalledOnce();
  });
});
