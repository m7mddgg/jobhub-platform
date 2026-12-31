import { inject, Injectable, Pipe, PipeTransform, signal } from '@angular/core';
import { RouterStateSnapshot, TitleStrategy } from '@angular/router';
import { ARABIC } from './arabic';

type Code = 'en' | 'ar';
const SAVED = 'jobhub-language';

@Injectable({ providedIn: 'root' })
export class Language {
  readonly current = signal<Code>('en');
  private page = '';

  constructor() {
    // A link from an Arabic page wins, then the visitor's last choice, then the browser's language.
    const asked = new URLSearchParams(location.search).get('lang');
    if (asked === 'ar' || asked === 'en') this.use(asked);
    else this.show(this.saved() ?? (navigator.language?.startsWith('ar') ? 'ar' : 'en'));
  }

  use(code: Code): void {
    try {
      localStorage.setItem(SAVED, code);
    } catch {
      // Private windows can refuse storage. The choice then lasts until the page closes.
    }
    this.show(code);
  }

  text(english: string, ...values: (string | number)[]): string {
    const arabic = this.current() === 'ar';
    const text = arabic ? ARABIC.get(english) ?? english : english;
    // The two marks keep an English name or address in one piece inside an Arabic sentence.
    return text.replace(/\{(\d)\}/g, (_, i) => arabic ? '\u2068' + values[i] + '\u2069' : String(values[i]));
  }

  // Western digits in both languages, like the budgets on the cards.
  locale(): string {
    return this.current() === 'ar' ? 'ar-EG-u-nu-latn' : 'en-US';
  }

  title(page: string): void {
    this.page = page;
    document.title = (page ? this.text(page) + ' | ' : '') + 'JobHub';
  }

  private saved(): Code | null {
    try {
      const code = localStorage.getItem(SAVED);
      return code === 'ar' || code === 'en' ? code : null;
    } catch {
      return null;
    }
  }

  private show(code: Code): void {
    this.current.set(code);
    document.documentElement.lang = code;
    document.documentElement.dir = code === 'ar' ? 'rtl' : 'ltr';
    if (this.page) this.title(this.page);
  }
}

// Not pure, so every text changes as soon as the visitor picks another language.
@Pipe({ name: 'tr', pure: false })
export class TranslatePipe implements PipeTransform {
  private readonly language = inject(Language);

  transform(english: string, ...values: (string | number)[]): string {
    return this.language.text(english, ...values);
  }
}

@Injectable()
export class PageTitle extends TitleStrategy {
  private readonly language = inject(Language);

  updateTitle(page: RouterStateSnapshot): void {
    this.language.title(this.buildTitle(page) ?? '');
  }
}
