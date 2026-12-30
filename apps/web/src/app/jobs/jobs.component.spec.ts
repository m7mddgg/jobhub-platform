import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { AuthService } from '../service/auth.service';
import { JobsComponent } from './jobs.component';

describe('JobsComponent', () => {
  const base = 'http://localhost:8080/api/';
  const local = {id: 7, company: 'Local', title: 'Developer', requiredSkills: 'Java, Angular'};
  const remote = {id: 7, company: 'Remote', title: 'Designer', tags: ['Figma'],
                  url: 'https://remotive.com/remote-jobs/design/7'};
  const savedAt = '2026-05-14T12:00:00Z';
  const savedLocal = {source: 'JobHub', job: local, savedAt, unavailable: false};
  const savedRemote = {source: 'Remotive', job: remote, savedAt, unavailable: false};
  const session = signal<string | undefined>(undefined);
  let http: HttpTestingController;
  let signedIn: boolean;

  beforeEach(() => {
    signedIn = false;
    session.set(undefined);
    TestBed.configureTestingModule({
      imports: [JobsComponent],
      providers: [
        provideHttpClient(), provideHttpClientTesting(), provideRouter([]),
        {provide: AuthService, useValue: {
          isLoggedIn: () => signedIn, isUser: () => signedIn, isAdmin: () => false, sessionId: session
        }}
      ]
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function openPage(member = false, applied: number[] = [], savedOnly = false) {
    signedIn = member;
    if (member) session.set('member');
    if (savedOnly) TestBed.inject(ActivatedRoute).snapshot.data = {savedOnly: true};
    const fixture = TestBed.createComponent(JobsComponent);
    fixture.detectChanges();
    if (member) {
      http.expectOne({method: 'GET', url: base + 'applications/me'}).flush(applied.map(jobId => ({jobId})));
      if (!savedOnly) http.expectOne({method: 'GET', url: base + 'saved-jobs'}).flush([]);
    }
    return fixture;
  }

  it('lets guests follow external links without submitting a local application', () => {
    const fixture = openPage();
    http.expectNone(base + 'jobs');
    const req = http.expectOne(base + 'jobs/external');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({jobs: [remote], stale: false});
    fixture.detectChanges();
    const link = fixture.nativeElement.querySelector('a.external');
    expect(fixture.nativeElement.querySelector('.bookmark')).toBeNull();
    expect(link.href).toBe(remote.url);
    expect(link.target).toBe('_blank');
    expect(link.rel).toContain('noopener');
    fixture.componentInstance.applyForJob(fixture.componentInstance.results()[0]);
    http.expectNone(base + 'applications');
  });

  it('keeps equal IDs from different sources distinct and filters by source and skill', () => {
    const fixture = openPage(true);
    const page = fixture.componentInstance;
    http.expectOne(base + 'jobs').flush([local]);
    http.expectOne(base + 'jobs/external').flush({jobs: [remote], stale: true});
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('article').length).toBe(2);
    expect(fixture.nativeElement.textContent).toContain('Showing cached');
    page.applyForJob(page.remote()[0]);
    http.expectNone(base + 'applications');
    page.query.set('  figMA ');
    expect(page.results().map(j => j.source)).toEqual(['Remotive']);
    page.source.set('JobHub');
    expect(page.results()).toEqual([]);
    page.query.set('angular');
    expect(page.results().map(j => j.company)).toEqual(['Local']);
  });

  it('allows one local submission while Remotive is offline', () => {
    const fixture = openPage(true);
    http.expectOne(base + 'jobs/external').flush({}, {status: 503, statusText: 'Offline'});
    http.expectOne(base + 'jobs').flush([local]);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Remotive is temporarily unavailable');
    fixture.nativeElement.querySelector('button.apply-button').click();
    const page = fixture.componentInstance;
    page.applyForJob(page.local()[0]);
    const request = http.expectOne(base + 'applications');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({jobId: 7});
    request.flush({});
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Application submitted');
  });

  it('restores submitted jobs only for the member and source that own them', () => {
    const fixture = openPage(true, [7]);
    http.expectOne(base + 'jobs').flush([local]);
    http.expectOne(base + 'jobs/external').flush({jobs: [remote], stale: false});
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('button.apply-button')).toBeNull();
    expect(fixture.nativeElement.querySelector('a.external').href).toBe(remote.url);
    expect(fixture.nativeElement.textContent).toContain('View status');
    fixture.componentInstance.applyForJob(fixture.componentInstance.local()[0]);
    http.expectNone(base + 'applications');
  });

  it('treats an existing submission as applied when a second request conflicts', () => {
    const fixture = openPage(true);
    http.expectOne(base + 'jobs').flush([local]);
    http.expectOne(base + 'jobs/external').flush({jobs: []});
    fixture.detectChanges();
    fixture.nativeElement.querySelector('button.apply-button').click();
    http.expectOne(base + 'applications').flush({}, {status: 409, statusText: 'Conflict'});
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('button.apply-button')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('View status');
  });

  it('blocks applying and saving after a 404 without affecting a remote listing with the same ID', () => {
    const fixture = openPage(true);
    const page = fixture.componentInstance;
    http.expectOne(base + 'jobs').flush([local]);
    http.expectOne(base + 'jobs/external').flush({jobs: [remote]});
    fixture.detectChanges();
    const [internal, external] = fixture.nativeElement.querySelectorAll('article');
    internal.querySelector('button.apply-button').click();
    http.expectOne(base + 'applications').flush({}, {status: 404, statusText: 'Not Found'});
    fixture.detectChanges();
    expect(internal.textContent).toContain('no longer available');
    expect(internal.querySelector('button.apply-button')).toBeNull();
    expect(internal.querySelector('.bookmark').disabled).toBe(true);
    page.applyForJob(page.local()[0]);
    http.expectNone(base + 'applications');
    expect(external.querySelector('a.external').href).toBe(remote.url);
    expect(external.querySelector('.bookmark').disabled).toBe(false);
  });

  it('lets the user remove a saved job that closed while the page was open', () => {
    const fixture = openPage(true, [], true);
    const dom = fixture.nativeElement;
    http.expectOne(base + 'saved-jobs').flush([savedLocal]);
    fixture.detectChanges();
    dom.querySelector('button.apply-button').click();
    http.expectOne(base + 'applications').flush({}, {status: 404, statusText: 'Not Found'});
    fixture.detectChanges();
    expect(dom.textContent).toContain('no longer available');
    expect(dom.querySelector('button.apply-button')).toBeNull();
    dom.querySelector('.bookmark').click();
    http.expectOne({method: 'DELETE', url: base + 'saved-jobs/JobHub/7'}).flush(null);
    fixture.detectChanges();
    expect(dom.textContent).toContain('No saved jobs yet');
  });

  it('allows local submissions only after a failed history check succeeds on retry', () => {
    signedIn = true;
    session.set('member');
    const fixture = TestBed.createComponent(JobsComponent);
    const dom = fixture.nativeElement;
    const page = fixture.componentInstance;
    fixture.detectChanges();
    http.expectOne(base + 'jobs').flush([local]);
    http.expectOne(base + 'jobs/external').flush({jobs: [remote]});
    http.expectOne(base + 'saved-jobs').flush([]);
    http.expectOne(base + 'applications/me').flush({}, {status: 503, statusText: 'Offline'});
    fixture.detectChanges();
    expect(dom.querySelector('button.apply-button')).toBeNull();
    expect(dom.querySelector('a.external').href).toBe(remote.url);
    page.applyForJob(page.local()[0]);
    http.expectNone(base + 'applications');
    dom.querySelector('.error-message button').click();
    fixture.detectChanges();
    expect(dom.querySelector('button.apply-button')).toBeNull();
    page.applyForJob(page.local()[0]);
    http.expectNone(base + 'applications');
    http.expectOne(base + 'applications/me').flush([]);
    fixture.detectChanges();
    dom.querySelector('button.apply-button').click();
    http.expectOne({method: 'POST', url: base + 'applications'}).flush({});
  });

  it('keeps remote jobs visible when the local request fails', () => {
    const fixture = openPage(true);
    http.expectOne(base + 'jobs').flush({}, {status: 500, statusText: 'Error'});
    http.expectOne(base + 'jobs/external').flush({jobs: [remote]});
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('a.external').href).toBe(remote.url);
  });

  it('expands long descriptions independently without hiding any application buttons', () => {
    const fixture = openPage(true);
    const description = 'Build web applications with a distributed team. '.repeat(10);
    http.expectOne(base + 'jobs').flush([{...local, description}, {...local, id: 8, description}]);
    http.expectOne(base + 'jobs/external').flush({jobs: []});
    fixture.detectChanges();
    const dom = fixture.nativeElement;
    const [first, second] = dom.querySelectorAll('.show-description');
    expect(first.getAttribute('aria-expanded')).toBe('false');
    first.click();
    fixture.detectChanges();
    expect(first.getAttribute('aria-expanded')).toBe('true');
    expect(dom.querySelector('#description-7').classList.contains('preview')).toBe(false);
    expect(second.getAttribute('aria-expanded')).toBe('false');
    expect(dom.querySelectorAll('button.apply-button').length).toBe(2);
    first.click();
    fixture.detectChanges();
    expect(dom.querySelector('#description-7').classList.contains('preview')).toBe(true);
  });

  it('waits only for the selected source before showing no matches', () => {
    const fixture = openPage(true);
    const dom = fixture.nativeElement;
    expect(dom.querySelector('.results-count')).toBeNull();
    fixture.componentInstance.source.set('JobHub');
    http.expectOne(base + 'jobs').flush([]);
    fixture.detectChanges();
    expect(dom.textContent).toContain('No matching jobs');
    http.expectOne(base + 'jobs/external').flush({jobs: [remote]});
  });

  it('saves both sources independently, blocks double clicks and retries a failed removal', () => {
    const fixture = openPage(true);
    http.expectOne(base + 'jobs').flush([local]);
    http.expectOne(base + 'jobs/external').flush({jobs: [remote]});
    fixture.detectChanges();
    const [internal, external] = fixture.nativeElement.querySelectorAll('.bookmark');
    internal.click();
    internal.click();
    fixture.detectChanges();
    expect(internal.disabled).toBe(true);
    expect(external.disabled).toBe(false);
    external.click();
    const request = http.expectOne({method: 'PUT', url: base + 'saved-jobs/JobHub/7'});
    expect(request.request.body).toBeNull();
    request.flush(savedLocal);
    http.expectOne({method: 'PUT', url: base + 'saved-jobs/Remotive/7'}).flush(savedRemote);
    fixture.detectChanges();
    expect(internal.getAttribute('aria-pressed')).toBe('true');
    expect(external.getAttribute('aria-pressed')).toBe('true');

    external.click();
    const remove = {method: 'DELETE', url: base + 'saved-jobs/Remotive/7'};
    http.expectOne(remove).flush({}, {status: 503, statusText: 'Offline'});
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Could not remove');
    expect(external.getAttribute('aria-pressed')).toBe('true');
    external.click();
    http.expectOne(remove).flush(null, {status: 204, statusText: 'No Content'});
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('Could not remove');
    expect(external.getAttribute('aria-pressed')).toBe('false');
    expect(internal.getAttribute('aria-pressed')).toBe('true');
  });

  it('opens the private list without downloading either feed and filters saved jobs by skill', () => {
    const fixture = openPage(true, [], true);
    const dom = fixture.nativeElement;
    expect(dom.textContent).toContain('Loading saved jobs');
    http.expectOne(base + 'saved-jobs').flush([savedRemote, savedLocal]);
    fixture.detectChanges();
    expect(dom.querySelector('h1').textContent).toContain('Saved Jobs');
    expect(dom.querySelectorAll('article').length).toBe(2);
    expect(dom.querySelector('time').dateTime).toBe(savedAt);
    expect(dom.querySelector('a.external').href).toBe(remote.url);
    fixture.componentInstance.query.set('Java');
    fixture.detectChanges();
    expect(dom.querySelectorAll('article').length).toBe(1);
    expect(dom.querySelector('a.external')).toBeNull();
    dom.querySelector('button.apply-button').click();
    http.expectOne({method: 'POST', url: base + 'applications'}).flush({});
    fixture.detectChanges();
    expect(dom.textContent).toContain('Application submitted');
  });

  it('keeps closed jobs readable, blocks applications and removes the last saved job', () => {
    const fixture = openPage(true, [], true);
    const dom = fixture.nativeElement;
    http.expectOne(base + 'saved-jobs').flush([{...savedLocal, unavailable: true}]);
    fixture.detectChanges();
    expect(dom.textContent).toContain('no longer available');
    expect(dom.querySelector('button.apply-button')).toBeNull();
    fixture.componentInstance.applyForJob(fixture.componentInstance.results()[0]);
    dom.querySelector('.bookmark').click();
    http.expectOne({method: 'DELETE', url: base + 'saved-jobs/JobHub/7'}).flush(null);
    fixture.detectChanges();
    expect(dom.textContent).toContain('No saved jobs yet');
    expect(dom.querySelector('.empty-state a').getAttribute('href')).toBe('/jobs');
  });

  it('offers a retry instead of claiming the saved list is empty on a load failure', () => {
    const fixture = openPage(true, [], true);
    const dom = fixture.nativeElement;
    http.expectOne(base + 'saved-jobs').flush({}, {status: 500, statusText: 'Error'});
    fixture.detectChanges();
    expect(dom.textContent).not.toContain('No saved jobs yet');
    dom.querySelector('.error-message button').click();
    http.expectOne(base + 'saved-jobs').flush([savedRemote]);
    fixture.detectChanges();
    expect(dom.querySelector('a.external').href).toBe(remote.url);
  });

  it('discards saved data and delayed responses when another account signs in', () => {
    const fixture = openPage(true, [], true);
    const saved = fixture.componentInstance.saved;
    http.expectOne(base + 'saved-jobs').flush([savedLocal]);
    saved.load();
    const oldRequest = http.expectOne(base + 'saved-jobs');
    session.set('another-member');
    expect(saved.items()).toEqual([]);
    saved.load();
    http.expectOne(base + 'saved-jobs').flush([savedRemote]);
    oldRequest.flush([savedLocal]);
    expect(saved.items().map(item => item.source)).toEqual(['Remotive']);
    session.set(undefined);
    expect(saved.items()).toEqual([]);
  });
});
