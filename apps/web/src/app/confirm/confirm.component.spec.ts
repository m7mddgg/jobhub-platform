import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, provideRouter, Router } from '@angular/router';
import { vi } from 'vitest';
import { API } from '../service/api';
import { AuthService } from '../service/auth.service';
import { ConfirmComponent } from './confirm.component';

describe('ConfirmComponent', () => {
  function open(fragment: string | null) {
    TestBed.configureTestingModule({providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
      {provide: ActivatedRoute, useValue: {snapshot: {fragment}}}]});
    const fixture = TestBed.createComponent(ConfirmComponent);
    fixture.detectChanges();
    return fixture;
  }

  function answer(status: number) {
    const http = TestBed.inject(HttpTestingController);
    http.match(API + '/auth/session').forEach(request => request.flush(null));
    const request = http.expectOne(API + '/auth/confirm-email');
    request.flush(status === 200 ? {user: {role: 'USER'}, expiresAt: new Date(Date.now() + 60_000), sessionId: 's'} : null,
      {status, statusText: 'Answer'});
    return request.request.body;
  }

  it('needs the password from the sign-up, then opens the site', () => {
    const page = open('code-from-email').componentInstance;
    TestBed.inject(HttpTestingController).expectNone(API + '/auth/confirm-email');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    page.confirm();
    TestBed.inject(HttpTestingController).expectNone(API + '/auth/confirm-email');
    page.password.set('my-password');
    page.confirm();
    expect(answer(200)).toEqual({token: 'code-from-email', password: 'my-password'});
    expect(TestBed.inject(AuthService).isLoggedIn()).toBe(true);
    expect(navigate).toHaveBeenCalledWith(['/jobs'], {replaceUrl: true});
  });

  it('explains a wrong password and a used or missing link', () => {
    const fixture = open('old');
    const page = fixture.componentInstance;
    for (const [status, text] of [[401, 'isn’t the password'], [429, 'Too many'], [502, 'try again']] as const) {
      page.password.set('guess');
      page.confirm();
      answer(status);
      expect(page.error()).toContain(text);
      expect(page.password()).toBe('');
    }
    page.password.set('guess');
    page.confirm();
    answer(410);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('This link doesn’t work');
    TestBed.resetTestingModule();
    expect(open(null).componentInstance.badLink()).toBe(true);
  });
});
