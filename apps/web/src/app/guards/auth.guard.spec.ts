import { TestBed } from '@angular/core/testing';
import { Component } from '@angular/core';
import { ActivatedRouteSnapshot, provideRouter, Router } from '@angular/router';
import { firstValueFrom, of, Subject } from 'rxjs';
import { AuthService } from '../service/auth.service';
import { AuthGuard, publicPage } from './auth.guard';

describe('AuthGuard', () => {
  it('blocks private routes before sign-in and admin routes for members', async () => {
    let role = '';
    TestBed.configureTestingModule({providers: [provideRouter([]), {provide: AuthService, useValue: {
      restore: () => of(undefined), isLoggedIn: () => !!role, getRole: () => role
    }}]});
    const guard = TestBed.inject(AuthGuard);
    const route = {data: {role: 'ADMIN'}} as unknown as ActivatedRouteSnapshot;
    expect(String(await firstValueFrom(guard.canActivate(route)))).toBe('/login');
    role = 'USER';
    expect(String(await firstValueFrom(guard.canActivate(route)))).toBe('/jobs');
    role = 'ADMIN';
    expect(await firstValueFrom(guard.canActivate(route))).toBe(true);
  });
});

@Component({template: ''})
class EmptyPage {}

describe('publicPage', () => {
  let session: Subject<void>;
  let signedIn: boolean;
  let router: Router;

  beforeEach(() => {
    session = new Subject<void>();
    signedIn = false;
    TestBed.configureTestingModule({providers: [
      provideRouter(['login', 'register', 'jobs'].map(path => ({path, component: EmptyPage, canActivate: [publicPage]}))),
      {provide: AuthService, useValue: {restore: () => session, isLoggedIn: () => signedIn}}
    ]});
    router = TestBed.inject(Router);
  });

  async function answer(member: boolean) {
    signedIn = member;
    session.next();
    await new Promise(resolve => setTimeout(resolve));
  }

  it('opens the sign-in page without waiting for the server', async () => {
    await router.navigateByUrl('/login');
    expect(router.url).toBe('/login');
    await answer(false);
    expect(router.url).toBe('/login');
  });

  it('moves a member to the projects once the saved session is confirmed', async () => {
    await router.navigateByUrl('/register');
    expect(router.url).toBe('/register');
    await answer(true);
    expect(router.url).toBe('/jobs');
    await router.navigateByUrl('/login');
    expect(router.url).toBe('/jobs');
  });
});
