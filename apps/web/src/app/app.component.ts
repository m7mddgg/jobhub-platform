import { ChangeDetectionStrategy, Component } from '@angular/core';
import { NavigationError, Router } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from './service/auth.service';

@Component({
  standalone: false,
  changeDetection: ChangeDetectionStrategy.Eager,
  selector: 'app-root',
  templateUrl: './app.component.html',
  styleUrls: ['./app.component.css']
})
export class AppComponent {
  opening = true;
  loggingOut = false;
  logoutError = false;

  constructor(public authService: AuthService, router: Router) {
    // After a new release, a page that was already open can ask for a file that is gone. Load the new version.
    router.events.subscribe(event => {
      if (event instanceof NavigationError && performance.now() > 10_000) location.assign(event.url);
    });
  }

  logout(): void {
    if (this.loggingOut) return;
    this.loggingOut = true;
    this.logoutError = false;
    this.authService.logout().pipe(finalize(() => this.loggingOut = false)).subscribe({
      error: () => this.logoutError = this.authService.isLoggedIn()
    });
  }
}
