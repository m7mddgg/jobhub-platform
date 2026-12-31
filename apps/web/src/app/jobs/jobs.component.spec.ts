import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { AuthService } from '../service/auth.service';
import { JobsComponent } from './jobs.component';

describe('JobsComponent', () => {
  const base = 'http://localhost:8080/api/';
  const freelancer = {source: 'Freelancer', id: 7, company: 'Client', title: 'Online store', tags: ['Angular', 'PHP'],
                      salary: '$30 - $250 USD', postedAt: '2026-12-31T11:00:00Z', description: 'Build a shop. '.repeat(20),
                      url: 'https://www.freelancer.com/projects/php/store.html'};
  const jobicy = {source: 'Jobicy', id: 7, company: 'Studio', title: 'Designer', tags: ['Figma'], location: 'Egypt',
                  url: 'https://jobicy.com/jobs/7'};
  const {source: _, ...oldRemotive} = {...jobicy, url: 'https://remotive.com/remote-jobs/design/7'};
  const savedAt = '2026-05-14T12:00:00Z';
  const feed = {jobs: [freelancer, jobicy], stale: false, unavailable: [] as string[]};
  const savedFreelancer = {source: 'Freelancer', job: freelancer, savedAt, unavailable: false};
  const savedRemotive = {source: 'Remotive', job: oldRemotive, savedAt, unavailable: false};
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
          isLoggedIn: () => signedIn, sessionId: session, restore: () => of(undefined), checking: () => false
        }}
      ]
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function openPage(member = false, savedOnly = false) {
    signedIn = member;
    if (member) session.set('member');
    if (savedOnly) TestBed.inject(ActivatedRoute).snapshot.data = {savedOnly: true};
    const fixture = TestBed.createComponent(JobsComponent);
    fixture.detectChanges();
    if (member && !savedOnly) http.expectOne({method: 'GET', url: base + 'saved-jobs'}).flush([]);
    return fixture;
  }

  function openFeed(member = false, data: object = feed) {
    const fixture = openPage(member);
    http.expectOne(base + 'jobs/external').flush(data);
    fixture.detectChanges();
    return fixture;
  }

  it('shows the logo of the website that the Apply button opens', () => {
    const role = {source: 'AiTrainer', id: 1, company: 'Mercor', title: 'Reviewer', tags: [], url: 'https://aitrainer.work/jobs/mercor/reviewer'};
    const jobs = [freelancer, {...role, applyUrl: 'https://work.mercor.com/jobs/1'},
      {...role, id: 2, applyUrl: 'https://aitrainer.work/go/x?to=https%3A%2F%2Fwww.dataannotation.tech%2Fjob-board%2F2'}, {...role, id: 3}];
    const page: HTMLElement = openFeed(false, {...feed, jobs}).nativeElement;
    expect([...page.querySelectorAll('.site-logo img')].map(image => image.getAttribute('src'))).toEqual([
      '/site-logo/www.freelancer.com', '/site-logo/work.mercor.com', '/site-logo/www.dataannotation.tech', '/site-logo/aitrainer.work']);
  });

  it('shows guests every website with a safe link to the original project', () => {
    const dom = openFeed().nativeElement;
    const links = [...dom.querySelectorAll('a.external')] as HTMLAnchorElement[];
    expect(links.map(link => link.href)).toEqual([freelancer.url, jobicy.url]);
    expect(links[0].textContent).toContain('Freelancer.com');
    expect(links[0].target).toBe('_blank');
    expect(links[0].rel).toContain('noopener');
    expect(dom.textContent).toContain('$30 - $250 USD');
    expect(dom.querySelector('.bookmark')).toBeNull();
  });

  it('never asks for internal jobs', () => {
    openFeed(true);
    http.expectNone(base + 'jobs');
    http.expectNone(base + 'applications/me');
  });

  it('filters by website and by every search word', () => {
    const page = openFeed().componentInstance;
    page.search('  FIGMA egypt ');
    expect(page.results().map(job => job.source)).toEqual(['Jobicy']);
    page.search('figma php');
    expect(page.results()).toEqual([]);
    page.search('');
    page.chooseSource('Freelancer');
    expect(page.results().map(job => job.title)).toEqual(['Online store']);
  });

  it('hides projects for other countries until the visitor asks for them', () => {
    const american = {...jobicy, id: 9, title: 'Illustrator', location: 'USA'};
    const fixture = openFeed(false, {...feed, jobs: [american, ...feed.jobs]});
    const dom = fixture.nativeElement;
    const titles = () => [...dom.querySelectorAll('article h3')].map((title: any) => title.textContent);
    expect(titles()).toEqual(['Online store', 'Designer']);
    expect(dom.textContent).toContain('1 for other countries is hidden');
    const button = dom.querySelector('.egypt');
    for (const [pressed, count] of [['false', 3], ['true', 2]] as const) {
      button.click();
      fixture.detectChanges();
      expect(button.getAttribute('aria-pressed')).toBe(pressed);
      expect(titles().length).toBe(count);
    }
    fixture.componentInstance.search('illustrator');
    fixture.detectChanges();
    expect(dom.textContent).toContain('Nothing open to Egypt here');
    dom.querySelector('.empty-state button').click();
    fixture.detectChanges();
    expect(titles()).toEqual(['Illustrator']);
    fixture.componentInstance.search('');
    fixture.detectChanges();
    expect(titles().length).toBe(3);
    expect(dom.textContent).not.toContain('hidden');
  });

  it('filters AI training roles by platform', () => {
    const role = {...jobicy, source: 'AiTrainer', url: 'https://aitrainer.work/jobs/mercor/designer'};
    const applyUrl = 'https://work.mercor.com/explore?listingId=2';
    const jobs = [jobicy, {...role, id: 1, company: 'micro1'}, {...role, id: 2, company: 'Mercor', applyUrl}];
    const fixture = openFeed(false, {...feed, jobs});
    const dom = fixture.nativeElement;
    const options = [...dom.querySelectorAll('optgroup option')] as HTMLOptionElement[];
    expect(options.map(option => option.textContent)).toEqual(['All AI training', 'Mercor', 'micro1']);
    const page = fixture.componentInstance;
    page.chooseSource('AiTrainer');
    expect(page.results().map(job => job.id)).toEqual([1, 2]);
    page.chooseSource('AiTrainer/Mercor');
    fixture.detectChanges();
    expect(page.results().map(job => job.company)).toEqual(['Mercor']);
    expect(dom.querySelector('a.external').href).toBe(applyUrl);
    expect(dom.querySelector('a.external').textContent).toContain('Apply on Mercor');
    expect(dom.querySelector('a.job-id').href).toBe(role.url);
    page.chooseSource('AiTrainer/micro1');
    fixture.detectChanges();
    expect(dom.querySelector('a.external').href).toBe(role.url);
    expect(dom.querySelector('.jobs-footer').textContent).toContain('CC BY 4.0');
  });

  it('shows long lists in steps and starts again after a new search', () => {
    const jobs = Array.from({length: 60}, (_, i) => ({...jobicy, id: i + 1}));
    const fixture = openFeed(false, {...feed, jobs});
    const dom = fixture.nativeElement;
    expect(dom.querySelectorAll('article').length).toBe(24);
    dom.querySelector('.show-more').click();
    fixture.detectChanges();
    expect(dom.querySelectorAll('article').length).toBe(48);
    dom.querySelector('.show-more').click();
    fixture.detectChanges();
    expect(dom.querySelectorAll('article').length).toBe(60);
    expect(dom.querySelector('.show-more')).toBeNull();
    fixture.componentInstance.search('designer');
    fixture.detectChanges();
    expect(dom.querySelectorAll('article').length).toBe(24);
  });

  it('names the websites that are down and keeps the others', () => {
    const dom = openFeed(false, {jobs: [jobicy], stale: false, unavailable: ['Freelancer', 'WeWorkRemotely']}).nativeElement;
    expect(dom.textContent).toContain('Not responding right now: Freelancer.com, We Work Remotely');
    expect(dom.querySelectorAll('article').length).toBe(1);
  });

  it('offers a retry when all websites are down', () => {
    const fixture = openPage();
    const dom = fixture.nativeElement;
    http.expectOne(base + 'jobs/external').flush({}, {status: 503, statusText: 'Offline'});
    fixture.detectChanges();
    expect(dom.textContent).not.toContain('No projects yet');
    dom.querySelector('.error-message button').click();
    http.expectOne(base + 'jobs/external').flush(feed);
    fixture.detectChanges();
    expect(dom.querySelectorAll('article').length).toBe(2);
    expect(dom.querySelector('.error-message')).toBeNull();
  });

  it('expands a long description', () => {
    const fixture = openFeed();
    const button = fixture.nativeElement.querySelector('.show-description');
    expect(button.getAttribute('aria-expanded')).toBe('false');
    button.click();
    fixture.detectChanges();
    expect(button.getAttribute('aria-expanded')).toBe('true');
    expect(fixture.nativeElement.querySelector('.job-description.preview')).toBeNull();
  });

  it('saves equal IDs from two websites separately and retries a failed removal', () => {
    const fixture = openFeed(true);
    const [first, second] = fixture.nativeElement.querySelectorAll('.bookmark');
    first.click();
    first.click();
    fixture.detectChanges();
    expect(first.disabled).toBe(true);
    expect(second.disabled).toBe(false);
    const request = http.expectOne({method: 'PUT', url: base + 'saved-jobs/Freelancer/7'});
    expect(request.request.body).toBeNull();
    request.flush(savedFreelancer);
    fixture.detectChanges();
    expect(first.getAttribute('aria-pressed')).toBe('true');
    expect(second.getAttribute('aria-pressed')).toBe('false');

    const remove = {method: 'DELETE', url: base + 'saved-jobs/Freelancer/7'};
    first.click();
    http.expectOne(remove).flush({}, {status: 503, statusText: 'Offline'});
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Could not remove');
    first.click();
    http.expectOne(remove).flush(null, {status: 204, statusText: 'No Content'});
    fixture.detectChanges();
    expect(first.getAttribute('aria-pressed')).toBe('false');
  });

  it('loads saved projects when the session arrives after the page opens', () => {
    const fixture = openFeed();
    expect(fixture.nativeElement.querySelector('.bookmark')).toBeNull();
    signedIn = true;
    session.set('member');
    fixture.detectChanges();
    http.expectOne({method: 'GET', url: base + 'saved-jobs'}).flush([savedFreelancer]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.bookmark').getAttribute('aria-pressed')).toBe('true');
  });

  it('refreshes the list by itself, without hiding it when a refresh fails', () => {
    vi.useFakeTimers();
    const fixture = openFeed();
    const dom = fixture.nativeElement;
    vi.advanceTimersByTime(14 * 60_000);
    http.expectNone(base + 'jobs/external');
    vi.advanceTimersByTime(60_000);
    fixture.detectChanges();
    expect(dom.querySelectorAll('article').length).toBe(2);
    http.expectOne(base + 'jobs/external').flush({...feed, jobs: [{...jobicy, id: 8, title: 'New project'}]});
    fixture.detectChanges();
    expect([...dom.querySelectorAll('article h3')].map((title: any) => title.textContent)).toEqual(['New project']);
    vi.advanceTimersByTime(15 * 60_000);
    http.expectOne(base + 'jobs/external').flush({}, {status: 503, statusText: 'Offline'});
    fixture.detectChanges();
    expect(dom.querySelectorAll('article').length).toBe(1);
    expect(dom.querySelector('.error-message')).toBeNull();
    fixture.destroy();
    vi.advanceTimersByTime(60 * 60_000);
    vi.useRealTimers();
  });

  it('opens the saved list, including older bookmarks, without loading the feed', () => {
    const fixture = openPage(true, true);
    const dom = fixture.nativeElement;
    expect(dom.textContent).toContain('Loading saved projects');
    // Saved projects stay visible whatever country they are for.
    http.expectOne(base + 'saved-jobs').flush([savedFreelancer, {...savedRemotive, job: {...oldRemotive, location: 'USA'}}]);
    fixture.detectChanges();
    expect(dom.querySelector('.egypt')).toBeNull();
    expect(dom.querySelector('h1').textContent).toContain('Saved Projects');
    const links = [...dom.querySelectorAll('a.external')] as HTMLAnchorElement[];
    expect(links.map(link => link.href)).toEqual([freelancer.url, oldRemotive.url]);
    expect(dom.querySelector('.saved-date time').dateTime).toBe(savedAt);
  });

  it('lets the user remove an old internal bookmark', () => {
    const fixture = openPage(true, true);
    const dom = fixture.nativeElement;
    const job = {id: 3, company: 'Local', title: 'Developer', requiredSkills: 'Java, Angular'};
    http.expectOne(base + 'saved-jobs').flush([{source: 'JobHub', job, savedAt, unavailable: false}]);
    fixture.detectChanges();
    expect(dom.querySelector('.apply-button')).toBeNull();
    expect(dom.querySelectorAll('.skill-tag').length).toBe(2);
    dom.querySelector('.bookmark').click();
    http.expectOne({method: 'DELETE', url: base + 'saved-jobs/JobHub/3'}).flush(null);
    fixture.detectChanges();
    expect(dom.textContent).toContain('No saved projects yet');
  });

  it('offers a retry instead of claiming the saved list is empty on a load failure', () => {
    const fixture = openPage(true, true);
    const dom = fixture.nativeElement;
    http.expectOne(base + 'saved-jobs').flush({}, {status: 500, statusText: 'Error'});
    fixture.detectChanges();
    expect(dom.textContent).not.toContain('No saved projects yet');
    dom.querySelector('.error-message button').click();
    http.expectOne(base + 'saved-jobs').flush([savedFreelancer]);
    fixture.detectChanges();
    expect(dom.querySelector('a.external').href).toBe(freelancer.url);
  });

  it('discards saved data and delayed responses when another account signs in', () => {
    const fixture = openPage(true, true);
    const saved = fixture.componentInstance.saved;
    http.expectOne(base + 'saved-jobs').flush([savedFreelancer]);
    saved.load();
    const oldRequest = http.expectOne(base + 'saved-jobs');
    session.set('another-member');
    expect(saved.items()).toEqual([]);
    saved.load();
    http.expectOne(base + 'saved-jobs').flush([savedRemotive]);
    oldRequest.flush([savedFreelancer]);
    expect(saved.items().map(item => item.source)).toEqual(['Remotive']);
    session.set(undefined);
    expect(saved.items()).toEqual([]);
  });
});
