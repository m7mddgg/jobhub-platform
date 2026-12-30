import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, provideRouter } from '@angular/router';
import { firstValueFrom, of } from 'rxjs';
import { AuthService } from '../service/auth.service';
import { AuthGuard } from './auth.guard';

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
