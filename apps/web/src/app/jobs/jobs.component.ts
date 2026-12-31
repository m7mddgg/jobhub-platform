import { Component, computed, DestroyRef, effect, inject, OnInit, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter, finalize, fromEvent, interval, merge, switchMap } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { jobKey, SavedJobsService } from '../service/saved-jobs.service';
import { JobService } from '../service/job.service';
import { ExternalSource, Listing, RemoteJob, SOURCES } from '../service/job.model';
import { AuthService } from '../service/auth.service';
import { Language, TranslatePipe } from '../language/language';
import { siteOf } from '../../../seo/site.js';
import { findJobs, openToEgypt } from './find-jobs';

type JobCard = Listing & { savedAt?: string; unavailable?: boolean };

const PAGE_SIZE = 24;
const REFRESH_AFTER = 15 * 60_000;

@Component({
  imports: [CommonModule, FormsModule, RouterLink, TranslatePipe],
  selector: 'app-jobs',
  templateUrl: './jobs.component.html',
  styleUrls: ['./jobs.component.css']
})
export class JobsComponent implements OnInit {
  private readonly jobService = inject(JobService);
  private readonly destroyRef = inject(DestroyRef);
  readonly auth = inject(AuthService);
  readonly saved = inject(SavedJobsService);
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
  readonly expanded = signal<ReadonlySet<string>>(new Set());

  readonly busy = computed(() => this.savedOnly ? this.saved.loading() : this.loading() && !this.jobs().length);
  readonly broken = computed(() => this.savedOnly ? this.saved.loadError() : this.failed());

  private readonly listed = computed<JobCard[]>(() => this.savedOnly ? this.saved.items() : this.jobs());
  readonly platforms = computed(() => [...new Set(this.listed()
    .filter(job => job.source === 'AiTrainer').map(job => job.company))].sort((a, b) => a.localeCompare(b)));

  private readonly matches = computed<JobCard[]>(() => {
    const source = this.source();
    const jobs = this.listed().filter(job => ['All', job.source, job.source + '/' + job.company].includes(source));
    return findJobs(jobs, this.query(), job => ({title: job.title, text: [job.title, job.company, job.location,
      job.description, job.source === 'JobHub' ? '' : job.category, ...this.skills(job)].join(' ')}));
  });
  readonly results = computed(() => this.egyptOnly() ? this.matches().filter(openToEgypt) : this.matches());
  readonly hidden = computed(() => this.matches().length - this.results().length);
  readonly visible = computed(() => this.results().slice(0, this.limit()));

  private lastLoad = 0;

  constructor() {
    // The page can open before the saved session arrives.
    effect(() => {
      if (this.auth.sessionId()) untracked(() => this.saved.load());
    });
  }

  ngOnInit(): void {
    // Pages such as /freelance-jobs/writing link here with a search.
    this.query.set(this.route.queryParamMap?.get('q')?.slice(0, 100) ?? '');
    if (this.savedOnly) return;
    this.loadJobs();
    // Add new projects and remove closed ones while the page stays open.
    merge(interval(60_000), fromEvent(document, 'visibilitychange')).pipe(
      filter(() => !document.hidden && !this.loading() && Date.now() - this.lastLoad >= REFRESH_AFTER),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(() => this.loadJobs());
  }

  loadJobs(): void {
    this.lastLoad = Date.now();
    this.failed.set(false);
    this.loading.set(true);
    this.auth.restore().pipe(switchMap(() => this.jobService.getRemoteJobs()), takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loading.set(false))).subscribe({
        next: feed => {
          this.jobs.set(feed.jobs);
          this.checkedAt.set(new Date());
          this.stale.set(feed.stale);
          this.unavailable.set(feed.unavailable);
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

  // The logo of the website that the Apply button opens. See api/logo.js.
  logo(job: Listing): string {
    const site = job.source === 'JobHub' ? '' : siteOf(job);
    return site ? '/site-logo/' + site : '/assets/jobhub.svg';
  }

  // A full picture fills its frame. A drawing without a background gets some space, and a white one a dark background.
  fit(image: HTMLImageElement): void {
    const canvas = document.createElement('canvas').getContext('2d');
    if (!canvas) return;
    canvas.drawImage(image, 0, 0, 16, 16);
    const pixels = canvas.getImageData(0, 0, 16, 16).data;
    let drawn = 0;
    let white = 0;
    for (let i = 0; i < pixels.length; i += 4) {
      if (pixels[i + 3] < 128) continue;
      drawn++;
      if (Math.min(pixels[i], pixels[i + 1], pixels[i + 2]) > 225) white++;
    }
    const clear = drawn < pixels.length / 4 * 0.75;
    image.classList.toggle('clear', clear);
    image.classList.toggle('white', clear && white > drawn * 0.9);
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

  toggleDescription(key: string): void {
    this.expanded.update(keys => {
      const next = new Set(keys);
      if (!next.delete(key)) next.add(key);
      return next;
    });
  }
}
