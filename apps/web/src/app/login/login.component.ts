import { ChangeDetectionStrategy, Component, DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { showMissing } from '../required/required.component';
import { AuthService } from '../service/auth.service';

// Reasons why Google or LinkedIn sign-in came back without an account.
const NOTICES: Record<string, string | undefined> = {
  cancelled: 'Sign-in was cancelled.',
  email: 'That account has no confirmed email address. Create a JobHub account with your email instead.',
  busy: 'Too many attempts. Please try again in 15 minutes.',
  failed: 'That sign-in didn’t work. Please try again or use your email and password.'
};

@Component({
  standalone: false,
  changeDetection: ChangeDetectionStrategy.Eager,
  selector: 'app-login',
  templateUrl: './login.component.html',
  styleUrls: ['./login.component.css']
})
export class LoginComponent {
  private readonly destroyRef = inject(DestroyRef);
  email = '';
  password = '';
  errorMessage = history.state?.expired ? 'Your session ended. Sign in again.'
    : NOTICES[inject(ActivatedRoute).snapshot.queryParamMap.get('notice') ?? ''] ?? '';
  notice = history.state?.registered ? 'Account created. Sign in with your email and password.'
    : history.state?.passwordChanged ? 'Password changed. Sign in with your new password.' : '';
  loading = false;
  readonly showMissing = showMissing;

  constructor(readonly auth: AuthService, private router: Router) {}

  login(): void {
    if (this.loading || !this.email.trim() || !this.password) return;
    this.loading = true;
    this.errorMessage = '';
    this.notice = '';
    this.auth.login(this.email, this.password).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.password = '';
        void this.router.navigate(['/jobs'], {replaceUrl: true});
      },
      error: error => {
        this.password = '';
        this.loading = false;
        this.errorMessage = error.status === 401 || error.status === 400
          ? 'Incorrect email or password. If you just signed up, open the link we emailed you first.'
          : error.status === 429 ? 'Too many attempts. Wait 15 minutes or set a new password.'
          : 'Unable to sign in right now. Please try again.';
      }
    });
  }
}
