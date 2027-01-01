import { Component, computed, DestroyRef, effect, inject, OnInit, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, filter, finalize, fromEvent, interval, merge, switchMap, throwError, timer } from 'rxjs';
import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { jobKey, SavedJobsService } from '../service/saved-jobs.service';
import { JobService } from '../service/job.service';
import { ExternalSource, Listing, RemoteJob, SOURCES } from '../service/job.model';
import { AuthService } from '../service/auth.service';
import { Language, TranslatePipe } from '../language/language';
import { arrivedAfter, findJobs, isKind, Kind, openToEgypt, paysAtLeast } from './find-jobs';
import { JobDetailsComponent } from './job-details.component';
import { JobWords } from './job-words';
import { Criteria, SavedSearch, SavedSearchesService } from './saved-searches.service';
import { SiteLogoComponent } from './site-logo.component';

type JobCard = Listing & { savedAt?: string; unavailable?: boolean };

const PAGE_SIZE = 24;
const REFRESH_AFTER = 15 * 60_000;
// A tab in the background only refreshes for alerts, and less often, so it does not keep the server awake.
const REFRESH_HIDDEN_AFTER = 30 * 60_000;
// Vercel answers from its last copy while the server wakes up. An old copy is replaced as soon as there is a new one.
const OLD_COPY = 5 * 60_000;
const NEW_COPY_AFTER = 20_000;

@Component({
  imports: [CommonModule, FormsModule, RouterLink, JobDetailsComponent, SiteLogoComponent, TranslatePipe],
  selector: 'app-jobs',
  templateUrl: './jobs.component.html',
  styleUrls: ['./jobs.component.css']
})
export class JobsComponent implements OnInit {
  private readonly jobService = inject(JobService);
  private readonly destroyRef = inject(DestroyRef);
  readonly auth = inject(AuthService);
  readonly saved = inject(SavedJobsService);
  readonly searches = inject(SavedSearchesService);
  readonly words = inject(JobWords);
  private readonly route = inject(ActivatedRoute).snapshot;
  private readonly language = inject(Language);
  private readonly ago = computed(() => new Intl.RelativeTimeFormat(this.language.locale(), {style: 'narrow'}));
  readonly savedOnly = this.route.data['savedOnly'] === true;

  readonly names = SOURCES;
  readonly sources = (Object.keys(SOURCES) as ExternalSource[]).filter(source => source !== 'AiTrainer');
  readonly key = jobKey;

  readonly jobs = signal<RemoteJob[]>([]);
  readonly loading = signal(false);
  readonly failed = signal(false);
  readonly stale = signal(false);
  readonly checkedAt = signal<Date | null>(null);
  readonly unavailable = signal<ExternalSource[]>([]);
  readonly query = signal('');
  // 'All', a website such as 'Jobicy', or one AI training platform such as 'AiTrainer/Mercor'.
  readonly source = signal('All');
  readonly egyptOnly = signal(!this.savedOnly);
  readonly limit = signal(PAGE_SIZE);
  // The lowest number of an hourly pay in dollars, and hours since JobHub first had the project.
  readonly minPay = signal(0);
  readonly within = signal(0);
  readonly kind = signal<Kind>('');
  readonly moreFilters = signal(false);
  readonly extraFilters = computed(() => [this.minPay(), this.within(), this.kind()].filter(Boolean).length);
  readonly details = signal<RemoteJob | null>(null);
  readonly reportedClosed = signal<Record<string, number>>({});

  readonly busy = computed(() => this.savedOnly ? this.saved.loading() : this.loading() && !this.jobs().length);
  readonly broken = computed(() => this.savedOnly ? this.saved.loadError() : this.failed());

  private readonly listed = computed<JobCard[]>(() => this.savedOnly ? this.saved.items() : this.jobs());
  readonly platforms = computed(() => [...new Set(this.listed()
    .filter(job => job.source === 'AiTrainer').map(job => job.company))].sort((a, b) => a.localeCompare(b)));

  private readonly matches = computed<JobCard[]>(() => {
    const source = this.source();
    const after = this.within() ? Date.now() - this.within() * 3600_000 : 0;
    return this.find(this.listed(), {source, words: this.query(), minPay: this.minPay(), kind: this.kind(), egyptOnly: false})
      .filter(job => !after || arrivedAfter(job, after));
  });
  readonly results = computed(() => this.egyptOnly() ? this.matches().filter(openToEgypt) : this.matches());
  readonly hidden = computed(() => this.matches().length - this.results().length);
  readonly visible = computed(() => this.results().slice(0, this.limit()));

  readonly newCounts = computed(() => new Map(this.searches.items().map(search => [search.id, this.newOnes(search, this.jobs()).length])));
  private lastLoad = 0;
  private oldCopies = 0;

  constructor() {
    // The page can open before the saved session arrives.
    effect(() => {
      if (this.auth.sessionId()) untracked(() => {
        this.saved.load();
        if (!this.savedOnly) this.searches.load();
      });
    });
  }

  ngOnInit(): void {
    // Pages such as /freelance-jobs/writing link here with a search.
    this.query.set(this.route.queryParamMap?.get('q')?.slice(0, 100) ?? '');
    // Saved projects need the feed too: it tells which ones their website still lists.
    this.loadJobs();
    if (this.savedOnly) return;
    // Add new projects and remove closed ones while the page stays open.
    merge(interval(60_000), fromEvent(document, 'visibilitychange')).pipe(
      filter(() => !this.loading() && (document.hidden
        ? this.searches.alerts() && Date.now() - this.lastLoad >= REFRESH_HIDDEN_AFTER
        : Date.now() - this.lastLoad >= REFRESH_AFTER)),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(() => this.loadJobs());
  }

  loadJobs(): void {
    this.lastLoad = Date.now();
    this.failed.set(false);
    this.loading.set(true);
    const list = this.jobService.getRemoteJobs();
    // Without a copy, a sleeping server can refuse the first request. Wait for it and ask again.
    list.pipe(catchError((error: HttpErrorResponse) => [0, 502, 504].includes(error.status)
        ? this.auth.restore().pipe(switchMap(() => list)) : throwError(() => error)), takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loading.set(false))).subscribe({
        next: feed => {
          this.alert(feed.jobs);
          this.jobs.set(feed.jobs);
          this.reportedClosed.set(feed.reportedClosed ?? {});
          const readAt = Date.parse(feed.fetchedAt) || Date.now();
          this.checkedAt.set(new Date(readAt));
          this.stale.set(feed.stale);
          this.unavailable.set(feed.unavailable);
          if (Date.now() - readAt < OLD_COPY) this.oldCopies = 0;
          else if (this.oldCopies++ < 3) {
            timer(NEW_COPY_AFTER).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.loadJobs());
          }
        },
        // A failed refresh keeps the projects that are already on the page.
        error: () => this.failed.set(!this.jobs().length)
      });
  }

  search(query: string): void {
    this.query.set(query);
    this.limit.set(PAGE_SIZE);
  }

  chooseSource(source: string): void {
    this.source.set(source);
    this.limit.set(PAGE_SIZE);
  }

  showEgyptOnly(on: boolean): void {
    this.egyptOnly.set(on);
    this.limit.set(PAGE_SIZE);
  }

  showMore(): void {
    this.limit.update(limit => limit + PAGE_SIZE);
  }

  skills(job: Listing): string[] {
    return job.source === 'JobHub'
      ? (job.requiredSkills || '').split(',').map(skill => skill.trim()).filter(Boolean)
      : job.tags;
  }

  // For example "5m ago", "3h ago" or "2d ago".
  timeAgo(date: string): string {
    const minutes = Math.max(0, Math.round((Date.now() - Date.parse(date)) / 60_000));
    if (minutes < 60) return this.ago().format(-minutes, 'minute');
    if (minutes < 24 * 60) return this.ago().format(-Math.round(minutes / 60), 'hour');
    return this.ago().format(-Math.round(minutes / 60 / 24), 'day');
  }

  format(date: string | Date, options: Intl.DateTimeFormatOptions): string {
    return new Intl.DateTimeFormat(this.language.locale(), options).format(new Date(date));
  }

  sourceNames(sources: ExternalSource[]): string {
    return sources.map(source => SOURCES[source]).join(', ');
  }

  change<T>(filter: { set(value: T): void }, value: T): void {
    filter.set(value);
    this.limit.set(PAGE_SIZE);
  }

  clearFilters(): void {
    this.apply({words: '', source: 'All', minPay: 0, kind: '', egyptOnly: this.egyptOnly()});
    this.within.set(0);
  }

  private apply(criteria: Criteria): void {
    this.query.set(criteria.words);
    this.source.set(criteria.source);
    this.egyptOnly.set(criteria.egyptOnly);
    this.minPay.set(criteria.minPay);
    this.kind.set(criteria.kind);
    this.limit.set(PAGE_SIZE);
  }

  private find<T extends JobCard>(jobs: T[], criteria: Criteria): T[] {
    const chosen = jobs.filter(job => ['All', job.source, job.source + '/' + job.company].includes(criteria.source)
      && paysAtLeast(job, criteria.minPay) && isKind(job, criteria.kind) && (!criteria.egyptOnly || openToEgypt(job)));
    return findJobs(chosen, criteria.words, job => ({title: job.title, text: [job.title, job.company, job.location,
      job.description, job.source === 'JobHub' ? '' : [job.category, job.facts?.language].join(' '), ...this.skills(job)].join(' ')}));
  }

  saveSearch(): void {
    this.searches.save({words: this.query().trim(), source: this.source(), egyptOnly: this.egyptOnly(), minPay: this.minPay(), kind: this.kind()});
  }

  open(search: SavedSearch): void {
    this.apply(search);
    this.within.set(0);
    this.searches.message.set('');
    this.searches.seen(search);
  }

  private newOnes(search: SavedSearch, jobs: RemoteJob[]): RemoteJob[] {
    return this.find(jobs.filter(job => arrivedAfter(job, Date.parse(search.seenAt))), search);
  }

  nameOf(search: SavedSearch): string {
    const [site, platform] = search.source.split('/');
    return [search.words, search.source === 'All' ? '' : platform ?? SOURCES[site as ExternalSource] ?? site,
      search.minPay ? this.language.text('From ${0} an hour', search.minPay) : '',
      search.kind ? this.language.text(search.kind === 'once' ? 'One-time work only' : 'Without one-time interviews') : '',
      search.egyptOnly ? this.language.text('Open to Egypt') : ''].filter(Boolean).join(' · ') || this.language.text('All projects');
  }

  // Tells about projects that were not there at the last refresh.
  private alert(latest: RemoteJob[]): void {
    const known = new Set(this.jobs().map(jobKey));
    if (!this.searches.alerts() || !known.size) return;
    const fresh = latest.filter(job => !known.has(jobKey(job)));
    const found = new Map(this.searches.items().flatMap(search => this.newOnes(search, fresh)).map(job => [jobKey(job), job]));
    for (const [key, job] of [...found].slice(0, 3)) {
      const note = new Notification(job.title, {body: this.words.pay(job) + ' · ' + this.siteName(job), tag: key, icon: '/assets/jobhub.svg'});
      note.onclick = () => {
        window.focus();
        this.details.set(job);
      };
    }
  }

  siteName(job: Listing): string {
    return job.source === 'JobHub' ? 'JobHub' : job.applyUrl ? job.company : SOURCES[job.source];
  }

  // A saved project that its website does not list any more. Some feeds only have the newest projects, so this is a hint.
  gone(job: Listing): boolean {
    return this.savedOnly && job.source !== 'JobHub' && !!this.jobs().length && !this.unavailable().includes(job.source)
      && !this.jobs().some(other => jobKey(other) === jobKey(job));
  }
}
