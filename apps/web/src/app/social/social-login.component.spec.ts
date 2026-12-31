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
    const links = () => {
      const fixture = TestBed.createComponent(SocialLoginComponent);
      fixture.detectChanges();
      return [...fixture.nativeElement.querySelectorAll('a')].map((link: HTMLAnchorElement) => link.getAttribute('href'));
    };
    SIGN_IN_WITH.splice(0);
    expect(links()).toEqual([]);
    SIGN_IN_WITH.push('google', 'linkedin');
    expect(links()).toEqual([API + '/auth/social/google', API + '/auth/social/linkedin']);
    SIGN_IN_WITH.splice(0, SIGN_IN_WITH.length, ...before);
  });
});
