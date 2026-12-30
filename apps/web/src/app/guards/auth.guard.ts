import { inject, Injectable } from '@angular/core';
import { ActivatedRouteSnapshot, CanActivate, CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from '../service/auth.service';

export const publicPage: CanActivateFn = route => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.restore().pipe(map(() => {
    if (route.routeConfig?.path !== 'jobs' && auth.isLoggedIn()) return router.createUrlTree(['/jobs']);
    return true;
  }));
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
