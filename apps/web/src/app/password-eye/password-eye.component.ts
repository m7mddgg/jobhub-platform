import { Component, effect, input, signal } from '@angular/core';
import { TranslatePipe } from '../language/language';

// Sits at the end of a password field and shows what was typed.
@Component({
  imports: [TranslatePipe],
  selector: 'app-password-eye',
  template: `
    <button type="button" [attr.aria-label]="(visible() ? 'Hide password' : 'Show password') | tr"
            [title]="(visible() ? 'Hide password' : 'Show password') | tr" (click)="visible.set(!visible())">
      <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7"
           stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12Z"/>
        <circle cx="12" cy="12" r="3"/>
        @if (visible()) { <path d="M4 4l16 16"/> }
      </svg>
    </button>
  `,
  styles: `
    :host { position: absolute; inset-block: 0; inset-inline-end: 1px; display: grid; place-items: center; }
    button { display: grid; place-items: center; width: 44px; height: 44px; border-radius: 9px; background: none; color: #52627b; }
    button:hover { color: #1d4ed8; }
  `,
  // Browsers may remember what is sent in a normal text field, so hide the password again first.
  host: { '(document:submit)': 'hide()' }
})
export class PasswordEyeComponent {
  readonly field = input.required<HTMLInputElement>();
  readonly visible = signal(false);

  constructor() {
    effect(() => this.field().type = this.visible() ? 'text' : 'password');
  }

  hide(): void {
    this.visible.set(false);
    this.field().type = 'password';
  }
}
