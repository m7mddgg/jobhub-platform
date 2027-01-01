import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { vi } from 'vitest';
import { API } from '../service/api';
import { AdminComponent } from './admin.component';

describe('AdminComponent', () => {
  const url = API + '/admin';
  const overview = {members: 2, newMembers: 1, waiting: 0, signUpEmails: {sent: 3, limit: 50}, resetEmails: {sent: 0, limit: 40}, assistant: {on: true, messages: 7, limit: 300},
    sources: [{source: 'Jobicy', jobs: 100, fetchedAt: '2026-12-31T11:00:00Z', working: true},
      {source: 'Remotive', jobs: 0, fetchedAt: null, working: false}]};
  const owner = {id: 1, name: 'Titi', email: 'titi@example.org', joined: null, social: true, admin: true};
  const member = {id: 2, name: 'Sam Ali', email: 'sam@example.org', joined: '2026-12-31T11:00:00Z', social: false, admin: false};
  const reports = [{id: 'Jobicy/7', title: 'Designer', url: 'https://jobicy.com/jobs/7', closed: 2, wrongLink: 0, wrongDetails: 1, scam: 0,
    lastAt: '2026-12-31T11:00:00Z', hidden: false}];
  const actions = [{id: 1, adminId: 1, action: 'DELETE_ACCOUNT', target: '41', happenedAt: '2026-12-31T11:00:00Z'}];
  let http: HttpTestingController;

  function open(total = 2) {
    TestBed.configureTestingModule({providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]});
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminComponent);
    fixture.detectChanges();
    http.expectOne(url + '/overview').flush(overview);
    http.expectOne(url + '/reports').flush(reports);
    http.expectOne(url + '/actions').flush(actions);
    http.expectOne(url + '/members?search=&page=0').flush({members: [owner, member], total});
    fixture.detectChanges();
    return fixture;
  }

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  it('shows the numbers and which websites respond', () => {
    const text = open().nativeElement.textContent;
    for (const part of ['3 / 50', 'New this week: 1', 'Jobicy', 'Projects: 100', 'Not responding', 'No update yet', 'sam@example.org', 'Deleted account number 41']) {
      expect(text).toContain(part);
    }
  });

  it('hides and ignores reported projects', () => {
    const fixture = open();
    const dom: HTMLElement = fixture.nativeElement;
    expect(dom.querySelector('.reports')!.textContent).toContain('It is closed (2), The pay or details are wrong (1)');
    const buttons = () => dom.querySelectorAll<HTMLButtonElement>('.reports button');
    buttons()[0].click();
    http.expectOne({method: 'PUT', url: url + '/reports/Jobicy/7?hidden=true'}).flush(null);
    http.expectOne(url + '/actions').flush(actions);
    fixture.detectChanges();
    expect(buttons()[0].textContent).toContain('Show it again');
    buttons()[1].click();
    http.expectOne({method: 'DELETE', url: url + '/reports/Jobicy/7'}).flush(null);
    http.expectOne(url + '/actions').flush(actions);
    fixture.detectChanges();
    expect(dom.querySelector('.reports')!.textContent).toContain('No reports');
  });

  it('deletes an account only after a second click, and never an administrator', () => {
    const fixture = open();
    const dom: HTMLElement = fixture.nativeElement;
    expect(dom.querySelectorAll('.delete').length).toBe(1);
    dom.querySelector<HTMLButtonElement>('.delete')!.click();
    fixture.detectChanges();
    http.expectNone({method: 'DELETE'});
    dom.querySelector<HTMLButtonElement>('.confirm .refresh')!.click();
    fixture.detectChanges();
    expect(dom.querySelector('.confirm')).toBeNull();

    dom.querySelector<HTMLButtonElement>('.delete')!.click();
    fixture.detectChanges();
    const sure = () => dom.querySelector<HTMLButtonElement>('.delete.sure')!;
    sure().click();
    sure().click();
    http.expectOne({method: 'DELETE', url: url + '/members/2'}).flush(null, {status: 503, statusText: 'Offline'});
    fixture.detectChanges();
    expect(dom.textContent).toContain('was not deleted');
    sure().click();
    http.expectOne({method: 'DELETE', url: url + '/members/2'}).flush(null, {status: 403, statusText: 'Forbidden'});
    fixture.detectChanges();
    expect(dom.querySelector('.confirm')!.textContent).toContain('sign in again');
    sure().click();
    http.expectOne({method: 'DELETE', url: url + '/members/2'}).flush(null, {status: 204, statusText: 'No Content'});
    http.expectOne(url + '/actions').flush(actions);
    fixture.detectChanges();
    expect(dom.textContent).toContain('The account sam@example.org was deleted.');
    expect(dom.querySelectorAll('.members:not(.reports, .log) li').length).toBe(1);
  });

  it('searches after a pause, ignores an old answer and loads the next page', () => {
    vi.useFakeTimers();
    const fixture = open(3);
    const page = fixture.componentInstance;
    page.search('s');
    vi.advanceTimersByTime(300);
    const old = http.expectOne(url + '/members?search=s&page=0');
    page.search('sam');
    old.flush({members: [owner], total: 1});
    expect(page.members().length).toBe(2);
    vi.advanceTimersByTime(300);
    http.expectOne(url + '/members?search=sam&page=0').flush({members: [member], total: 2});
    const many = Array.from({length: 20}, (_, i) => ({...member, id: 100 + i}));
    page.loadMembers(true);
    http.expectOne(url + '/members?search=sam&page=0').flush({members: [member, ...many.slice(1)], total: 22});
    expect(page.members().length).toBe(20);
    page.loadMembers(true);
    http.expectOne(url + '/members?search=sam&page=1').flush({members: [many[19], {...member, id: 5}], total: 22});
    expect(page.members().length).toBe(21);
  });
});
