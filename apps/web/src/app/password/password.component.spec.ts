import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, provideRouter, Router } from '@angular/router';
import { vi } from 'vitest';
import { API } from '../service/api';
import { PasswordComponent } from './password.component';

describe('PasswordComponent', () => {
  let http: HttpTestingController;

  function open(choosing: boolean, fragment: string | null = null) {
    TestBed.configureTestingModule({providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
      {provide: ActivatedRoute, useValue: {snapshot: {data: {choosing}, fragment}}}]});
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(PasswordComponent);
    fixture.detectChanges();
    const text = () => { fixture.detectChanges(); return (fixture.nativeElement as HTMLElement).textContent; };
    return {page: fixture.componentInstance, text};
  }

  function answer(path: string, status = 204) {
    http.match(API + '/auth/session').forEach(request => request.flush(null));
    const request = http.expectOne(API + path);
    request.flush(null, {status, statusText: 'Answer'});
    return request.request.body;
  }

  afterEach(() => http.verify());

  it('asks for a link without revealing whether the account exists', () => {
    const {page, text} = open(false);
    page.email.set(' me@example.org ');
    page.askForLink();
    expect(answer('/auth/forgot-password')).toEqual({email: 'me@example.org'});
    expect(text()?.replace(/\s+/g, ' ')).toContain('If me@example.org has a JobHub account');
  });

  it('explains the limit and a server that cannot send emails', () => {
    const {page, text} = open(false);
    page.email.set('me@example.org');
    page.askForLink();
    answer('/auth/forgot-password', 429);
    expect(text()).toContain('try again in an hour');
    page.askForLink();
    answer('/auth/forgot-password', 503);
    expect(text()).toContain('can’t send emails right now');
  });

  it('sends the code from the link and returns to sign-in', () => {
    const {page} = open(true, 'code-from-email');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    page.password.set('A-new-Password-9');
    page.savePassword();
    expect(answer('/auth/reset-password')).toEqual({token: 'code-from-email', password: 'A-new-Password-9'});
    expect(navigate).toHaveBeenCalledWith(['/login'], {replaceUrl: true, state: {passwordChanged: true}});
  });

  it('offers a new link when the old one is missing, used or expired', () => {
    const {page, text} = open(true, 'old');
    page.password.set('A-new-Password-9');
    page.savePassword();
    answer('/auth/reset-password', 410);
    expect(text()).toContain('Get a new link');
    TestBed.resetTestingModule();
    expect(open(true).text()).toContain('This link doesn’t work');
  });
});
