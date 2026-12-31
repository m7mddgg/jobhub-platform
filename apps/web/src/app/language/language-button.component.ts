import { Component, computed, inject } from '@angular/core';
import { Language } from './language';

@Component({
  selector: 'app-language-button',
  template: `
    <button type="button" [lang]="other().code" [attr.aria-label]="other().name" (click)="language.use(other().code)">
      <span class="long">{{ other().name }}</span><span class="short">{{ other().short }}</span>
    </button>
  `,
  styles: `
    button {
      min-width: 44px;
      min-height: 44px;
      padding: 0 12px;
      border-radius: 10px;
      background: none;
      color: #475569;
      font-size: 14px;
      font-weight: 700;
      white-space: nowrap;
    }
    button:hover { background: #f1f5f9; color: #0f172a; }
    .short { display: none; }
    @media (max-width: 600px) {
      button { padding: 0 6px; }
      .long { display: none; }
      .short { display: inline; }
    }
  `
})
export class LanguageButtonComponent {
  readonly language = inject(Language);
  readonly other = computed(() => this.language.current() === 'ar'
    ? {code: 'en', name: 'English', short: 'EN'} as const : {code: 'ar', name: 'العربية', short: 'عربي'} as const);
}
