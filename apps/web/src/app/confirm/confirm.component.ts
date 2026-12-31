import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '../language/language';
import { PasswordEyeComponent } from '../password-eye/password-eye.component';
import { AuthService } from '../service/auth.service';

@Component({
  imports: [FormsModule, PasswordEyeComponent, RouterLink, TranslatePipe],
  selector: 'app-confirm',
  templateUrl: './confirm.component.html',
  styleUrls: ['../login/login.component.css', '../password/password.component.css']
})
export class ConfirmComponent {
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  readonly auth = inject(AuthService);

  // The part after # never reaches a server or its logs.
  private readonly token = inject(ActivatedRoute).snapshot.fragment ?? '';

  readonly password = signal('');
  readonly sending = signal(false);
  readonly badLink = signal(!this.token);
  readonly error = signal('');

  // Asks for the password, so nobody can finish a sign-up that a stranger started with their address.
  confirm(): void {
    if (this.sending() || !this.password()) return;
    this.sending.set(true);
    this.error.set('');
    this.auth.confirmEmail(this.token, this.password()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => void this.router.navigate(['/jobs'], {replaceUrl: true}),
      error: error => {
        this.sending.set(false);
        this.password.set('');
        this.badLink.set(error.status === 410);
        this.error.set(error.status === 401 ? 'That isn’t the password you chose when you signed up.'
          : error.status === 429 ? 'Too many attempts. Please create the account again.'
          : 'We couldn’t confirm your email. Please try again.');
      }
    });
  }
}
