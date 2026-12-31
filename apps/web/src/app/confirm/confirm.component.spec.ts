import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, provideRouter, Router } from '@angular/router';
import { vi } from 'vitest';
import { API } from '../service/api';
import { ConfirmComponent } from './confirm.component';

describe('ConfirmComponent', () => {
  function open(fragment: string | null) {
    TestBed.configureTestingModule({providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
      {provide: ActivatedRoute, useValue: {snapshot: {fragment}}}]});
    const fixture = TestBed.createComponent(ConfirmComponent);
    fixture.detectChanges();
    return fixture;
  }

  function answer(status: number) {
    const http = TestBed.inject(HttpTestingController);
    http.match(API + '/auth/session').forEach(request => request.flush(null));
    const request = http.expectOne(API + '/auth/confirm-email');
    request.flush(null, {status, statusText: 'Answer'});
    return request.request.body;
  }

  it('waits for a click, then opens sign-in', () => {
    const page = open('code-from-email').componentInstance;
    TestBed.inject(HttpTestingController).expectNone(API + '/auth/confirm-email');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    page.confirm();
    expect(answer(204)).toEqual({token: 'code-from-email'});
    expect(navigate).toHaveBeenCalledWith(['/login'], {replaceUrl: true, state: {confirmed: true}});
  });

  it('explains a used or missing link and lets a failed request be repeated', () => {
    const fixture = open('old');
    fixture.componentInstance.confirm();
    answer(502);
    expect(fixture.componentInstance.error()).toBe(true);
    fixture.componentInstance.confirm();
    answer(410);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('This link doesn’t work');
    TestBed.resetTestingModule();
    expect(open(null).componentInstance.badLink()).toBe(true);
  });
});
