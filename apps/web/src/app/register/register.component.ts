import { ChangeDetectionStrategy, Component, DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../service/auth.service';
import { showMissing } from '../required/required.component';
import { PHONE, Registration, UserService } from '../service/user.service';

@Component({
  standalone: false,
  changeDetection: ChangeDetectionStrategy.Eager,
  selector: 'app-register',
  templateUrl: './register.component.html',
  styleUrls: ['./register.component.css']
})
export class RegisterComponent {
  private readonly destroyRef = inject(DestroyRef);
  readonly auth = inject(AuthService);
  user: Registration = {firstName: '', lastName: '', phone: '', email: '', password: ''};
  readonly phonePattern = PHONE;
  readonly showMissing = showMissing;
  submitting = false;
  // The account waits for a link that we emailed.
  waiting = false;
  errorMessage = '';
  // Someone without an account used Google on the sign-in page.
  readonly unknown = inject(ActivatedRoute).snapshot.queryParamMap.get('notice') === 'unknown';

  constructor(private users: UserService, private router: Router) {}

  get passwordTooLong(): boolean {
    return new TextEncoder().encode(this.user.password).length > 72;
  }

  register(): void {
    if (this.submitting) return;
    const firstName = this.user.firstName.trim();
    const lastName = this.user.lastName.trim();
    const email = this.user.email.trim();
    if (!firstName || !lastName || !email) {
      this.errorMessage = 'Please enter your first name, last name and email address.';
      return;
    }
    if (this.user.password.length < 8 || !this.user.password.trim() || this.passwordTooLong) {
      this.errorMessage = 'Choose a password of at least 8 characters and at most 72 bytes.';
      return;
    }

    this.submitting = true;
    this.errorMessage = '';
    this.users.register({ ...this.user, firstName, lastName, email })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: waiting => {
          this.submitting = false;
          this.waiting = waiting;
          if (waiting) return;
          this.user.password = '';
          void this.router.navigate(['/login'], { state: { registered: true } });
        },
        error: error => {
          this.submitting = false;
          this.errorMessage = error.status === 409
            ? 'This email address is already registered. Sign in or use a different address.'
            : error.status === 429 ? this.waiting
              ? 'We already sent a few emails. Use the newest one, or try again in an hour.'
              : 'Too many sign-ups right now. Use the Google button, which needs no email from us, or try again later.'
            : error.status === 422
              ? 'Temporary email addresses don’t work here. Use your usual email address.'
            : error.status === 400
              ? 'Check your registration details and try again.'
            : error.status === 503 ? 'We couldn’t send your confirmation email. Please try again in a few minutes.'
              : 'Unable to create your account right now. Please try again.';
        }
      });
  }
}
