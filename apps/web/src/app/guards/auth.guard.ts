import { inject, Injectable } from '@angular/core';
import { ActivatedRouteSnapshot, CanActivate, CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from '../service/auth.service';

export const publicPage: CanActivateFn = route => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (auth.isLoggedIn()) return route.routeConfig?.path === 'jobs' || router.createUrlTree(['/jobs']);
  // Show the page now and check for a saved session in the background.
  auth.restore().subscribe(() => {
    if (auth.isLoggedIn() && /^\/(login|register)/.test(router.url)) {
      void router.navigate(['/jobs'], {replaceUrl: true});
    }
  });
  return true;
};

// Guests and members can both open these pages. The session check fills the menu and wakes the server.
export const openPage: CanActivateFn = () => {
  inject(AuthService).restore().subscribe();
  return true;
};

@Injectable({ providedIn: 'root' })
export class AuthGuard implements CanActivate {
  constructor(private auth: AuthService, private router: Router) {}

  canActivate(route: ActivatedRouteSnapshot) {
    return this.auth.restore().pipe(map(() => {
      if (!this.auth.isLoggedIn()) return this.router.createUrlTree(['/login']);
      const role = route.data['role'];
      return !role || role === this.auth.getRole() ? true : this.router.createUrlTree(['/jobs']);
    }));
  }
}
