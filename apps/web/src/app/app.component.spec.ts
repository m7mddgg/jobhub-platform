import { TestBed } from '@angular/core/testing';
import { AppModule } from './app.module';
import { AppComponent } from './app.component';
import { AuthService } from './service/auth.service';
import { Subject } from 'rxjs';
import { ChangeDetectorRef } from '@angular/core';
import { Router } from '@angular/router';
import { vi } from 'vitest';

describe('AppComponent', () => {
  function createPage(role: string | null, logout = () => new Subject<void>()) {
    TestBed.configureTestingModule({
      imports: [AppModule],
      providers: [{provide: AuthService, useValue: {
        isLoggedIn: () => !!role, checking: () => false, isAdmin: () => role === 'ADMIN', logout
      }}]
    });
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    return fixture;
  }

  function render(role: string | null): HTMLElement {
    return createPage(role).nativeElement;
  }

  it('renders the outlet without private navigation for guests', () => {
    const dom = render(null);
    expect(dom.querySelector('router-outlet')).toBeTruthy();
    expect(dom.querySelector('nav')).toBeNull();
    expect(dom.querySelector('a[href="/saved-jobs"]')).toBeNull();
  });

  it('gives guests who browse projects a way to join', async () => {
    const fixture = createPage(null);
    const dom: HTMLElement = fixture.nativeElement;
    vi.spyOn(TestBed.inject(Router), 'url', 'get').mockReturnValue('/jobs?q=react');
    fixture.componentRef.injector.get(ChangeDetectorRef).markForCheck();
    fixture.detectChanges();
    expect(dom.querySelector('header .brand')?.textContent).toContain('JobHub');
    expect(dom.querySelector('header a[href="/login"]')).toBeTruthy();
    expect(dom.querySelector('header a[href="/register"]')).toBeTruthy();
    expect(dom.querySelector('a[href="/saved-jobs"]')).toBeNull();
  });

  it('shows private navigation to the member', () => {
    const dom = render('USER');
    expect(dom.querySelector('a[href="/profile"]')).toBeTruthy();
    expect(dom.querySelector('a[href="/saved-jobs"]')).toBeTruthy();
    expect(dom.querySelector('a[href="/admin"]')).toBeNull();
    expect(dom.querySelector('a[href="/applications"]')).toBeNull();
  });

  it('shows admin tools for administrators', () => {
    expect(render('ADMIN').querySelector('a[href="/admin"]')).toBeTruthy();
  });

  it('prevents duplicate sign outs and offers another try after a failed request', () => {
    const attempts: Subject<void>[] = [];
    const fixture = createPage('USER', () => {
      const attempt = new Subject<void>();
      attempts.push(attempt);
      return attempt;
    });
    const button: HTMLButtonElement = fixture.nativeElement.querySelector('.logout-button');
    expect(button.textContent?.trim()).toBe('Sign Out');
    button.click();
    button.click();
    fixture.detectChanges();
    expect(attempts).toHaveLength(1);
    expect(button.disabled).toBe(true);
    expect(button.getAttribute('aria-busy')).toBe('true');
    expect(button.textContent).toContain('Signing out');
    attempts[0].error(new Error('Offline'));
    fixture.detectChanges();
    expect(button.disabled).toBe(false);
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain('sign out');
    button.click();
    attempts[1].complete();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]')).toBeNull();
    expect(button.getAttribute('aria-busy')).toBe('false');
  });
});
