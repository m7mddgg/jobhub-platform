import { Component, inject, Input, signal } from '@angular/core';
import { AuthService } from '../service/auth.service';
import { API } from '../service/api';

const PROVIDERS = {google: 'Google', linkedin: 'LinkedIn'} as const;

// Add a website here after its ID and secret are set on the server. See docs/deploy.md.
export const SIGN_IN_WITH: (keyof typeof PROVIDERS)[] = ['google'];

@Component({
  selector: 'app-social-login',
  template: `
    @if (providers.length) {
      <div class="social" [class.first]="first">
        <p class="or">{{ first ? 'or fill in the form' : 'or' }}</p>
        <div class="buttons">
          @for (provider of providers; track provider) {
            <a [href]="address + provider" [attr.aria-busy]="opening() === provider" (click)="opening.set(provider)">
              <img [src]="'assets/' + provider + '.svg'" width="20" height="20" alt="">
              {{ opening() === provider ? 'Opening ' + names[provider] + '…' : 'Continue with ' + names[provider] }}
            </a>
          }
        </div>
        @if (opening() && auth.checking()) {
          <p class="wait" role="status">The server is waking up. This can take up to a minute.</p>
        }
      </div>
    }
  `,
  styleUrl: './social-login.component.css'
})
export class SocialLoginComponent {
  // Shows the buttons above a form instead of below it.
  @Input() first = false;
  readonly auth = inject(AuthService);
  readonly names = PROVIDERS;
  readonly providers = SIGN_IN_WITH;
  readonly address = API + '/auth/social/';
  readonly opening = signal('');
}
