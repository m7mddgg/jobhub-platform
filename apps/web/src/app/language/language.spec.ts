import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { vi } from 'vitest';
import { LanguageButtonComponent } from './language-button.component';
import { Language } from './language';

describe('Language', () => {
  const root = document.documentElement;

  beforeEach(() => TestBed.configureTestingModule({providers: [provideRouter([])]}));
  afterEach(() => {
    localStorage.clear();
    vi.restoreAllMocks();
    root.lang = 'en';
    root.dir = 'ltr';
  });

  it('starts with the browser’s language and stores nothing until the visitor chooses', () => {
    vi.spyOn(navigator, 'language', 'get').mockReturnValue('ar-EG');
    expect(TestBed.inject(Language).current()).toBe('ar');
    expect([root.lang, root.dir]).toEqual(['ar', 'rtl']);
    expect(localStorage.length).toBe(0);
  });

  it('switches the page and remembers the choice', () => {
    const fixture = TestBed.createComponent(LanguageButtonComponent);
    const language = TestBed.inject(Language);
    language.title('Sign In');
    fixture.detectChanges();
    const button: HTMLButtonElement = fixture.nativeElement.querySelector('button');
    expect(button.textContent).toContain('العربية');
    button.click();
    fixture.detectChanges();
    expect(button.textContent).toContain('English');
    expect([root.dir, document.title]).toEqual(['rtl', 'دخول | JobHub']);
    expect(localStorage.getItem('jobhub-language')).toBe('ar');
    button.click();
    expect([root.dir, document.title]).toEqual(['ltr', 'Sign In | JobHub']);
  });

  it('keeps an English name in one piece and shows unknown texts as they are', () => {
    const language = TestBed.inject(Language);
    expect(language.text('Apply on {0}', 'Freelancer.com')).toBe('Apply on Freelancer.com');
    language.use('ar');
    expect(language.text('Apply on {0}', 'Freelancer.com')).toBe('قدّم على \u2068Freelancer.com\u2069');
    for (const text of ['Canada, USA', 'constructor', '']) expect(language.text(text)).toBe(text);
  });
});
