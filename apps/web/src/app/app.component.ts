import { ChangeDetectionStrategy, Component } from '@angular/core';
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

  constructor(public authService: AuthService) {}

  logout(): void {
    if (this.loggingOut) return;
    this.loggingOut = true;
    this.logoutError = false;
    this.authService.logout().pipe(finalize(() => this.loggingOut = false)).subscribe({
      error: () => this.logoutError = this.authService.isLoggedIn()
    });
  }
}
