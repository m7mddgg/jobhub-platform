import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NgTemplateOutlet } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '../language/language';
import { PasswordEyeComponent } from '../password-eye/password-eye.component';
import { AuthService } from '../service/auth.service';

// One page for both steps: ask for the email, then choose a new password from the emailed link.
@Component({
  imports: [FormsModule, NgTemplateOutlet, PasswordEyeComponent, RouterLink, TranslatePipe],
  selector: 'app-password',
  templateUrl: './password.component.html',
  styleUrls: ['../login/login.component.css', './password.component.css']
})
export class PasswordComponent {
  private readonly route = inject(ActivatedRoute).snapshot;
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  readonly auth = inject(AuthService);

  readonly choosing = this.route.data['choosing'] === true;
  // The part after # never reaches a server or its logs.
  private readonly token = this.route.fragment ?? '';

  readonly email = signal<string>(history.state?.email ?? '');
  readonly password = signal('');
  readonly sending = signal(false);
  readonly sent = signal(false);
  readonly badLink = signal(this.choosing && !this.token);
  readonly error = signal('');

  askForLink(): void {
    if (this.sending()) return;
    this.start();
    this.email.update(email => email.trim());
    this.auth.forgotPassword(this.email()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.sending.set(false);
        this.sent.set(true);
      },
      error: error => this.fail(error.status === 429
        ? 'We already sent a few emails. Use the newest one, or try again in an hour.'
        : error.status === 400 ? 'Enter a valid email address.'
        : 'We can’t send emails right now. Please try again later.')
    });
  }

  savePassword(): void {
    if (this.sending()) return;
    if (!this.password().trim() || new TextEncoder().encode(this.password()).length > 72) {
      this.error.set('Choose a password of at least 8 characters and at most 72 bytes.');
      return;
    }
    this.start();
    this.auth.resetPassword(this.token, this.password()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => void this.router.navigate(['/login'], {replaceUrl: true, state: {passwordChanged: true}}),
      error: error => {
        this.badLink.set(error.status === 410);
        this.fail(error.status === 400
          ? 'Choose a password of at least 8 characters and at most 72 bytes.'
          : 'We couldn’t save your new password. Please try again.');
      }
    });
  }

  private start(): void {
    this.sending.set(true);
    this.error.set('');
  }

  private fail(message: string): void {
    this.sending.set(false);
    this.error.set(message);
  }
}
