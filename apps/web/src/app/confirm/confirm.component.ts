import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../service/auth.service';
import { UserService } from '../service/user.service';

@Component({
  imports: [RouterLink],
  selector: 'app-confirm',
  templateUrl: './confirm.component.html',
  styleUrls: ['../login/login.component.css', '../password/password.component.css']
})
export class ConfirmComponent {
  private readonly router = inject(Router);
  private readonly users = inject(UserService);
  private readonly destroyRef = inject(DestroyRef);
  readonly auth = inject(AuthService);

  // The part after # never reaches a server or its logs.
  private readonly token = inject(ActivatedRoute).snapshot.fragment ?? '';

  readonly sending = signal(false);
  readonly badLink = signal(!this.token);
  readonly error = signal(false);

  // Needs a click, because some email scanners open every link by themselves.
  confirm(): void {
    if (this.sending()) return;
    this.sending.set(true);
    this.error.set(false);
    this.users.confirmEmail(this.token).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => void this.router.navigate(['/login'], {replaceUrl: true, state: {confirmed: true}}),
      error: error => {
        this.sending.set(false);
        this.badLink.set(error.status === 410);
        this.error.set(error.status !== 410);
      }
    });
  }
}
