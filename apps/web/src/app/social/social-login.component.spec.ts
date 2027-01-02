import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { API } from '../service/api';
import { SIGN_IN_WITH, SocialLoginComponent } from './social-login.component';

describe('SocialLoginComponent', () => {
  it('links only to the websites that are switched on', () => {
    const before = [...SIGN_IN_WITH];
    TestBed.configureTestingModule({providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]});
    const links = (first = false) => {
      const fixture = TestBed.createComponent(SocialLoginComponent);
      fixture.componentInstance.first = first;
      fixture.detectChanges();
      return [...fixture.nativeElement.querySelectorAll('a')].map((link: HTMLAnchorElement) => link.getAttribute('href'));
    };
    SIGN_IN_WITH.splice(0);
    expect(links()).toEqual([]);
    SIGN_IN_WITH.push('google', 'linkedin');
    expect(links()).toEqual([API + '/auth/social/google', API + '/auth/social/linkedin']);
    // Only the sign-up page may make a new account.
    expect(links(true)).toEqual([API + '/auth/social/google?new=true', API + '/auth/social/linkedin?new=true']);
    SIGN_IN_WITH.splice(0, SIGN_IN_WITH.length, ...before);
  });
});
