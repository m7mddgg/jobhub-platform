import { Component, computed, DestroyRef, effect, inject, OnInit, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize, switchMap } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { jobKey, SavedJobsService } from '../service/saved-jobs.service';
import { JobService } from '../service/job.service';
import { ExternalSource, Listing, RemoteJob, SOURCES } from '../service/job.model';
import { AuthService } from '../service/auth.service';

type JobCard = Listing & { savedAt?: string; unavailable?: boolean };

const PAGE_SIZE = 24;

@Component({
  imports: [CommonModule, FormsModule, RouterLink],
  selector: 'app-jobs',
  templateUrl: './jobs.component.html',
  styleUrls: ['./jobs.component.css']
})
export class JobsComponent implements OnInit {
  private readonly jobService = inject(JobService);
  private readonly destroyRef = inject(DestroyRef);
  readonly auth = inject(AuthService);
  readonly saved = inject(SavedJobsService);
  readonly savedOnly = inject(ActivatedRoute).snapshot.data['savedOnly'] === true;

  readonly names = SOURCES;
  readonly sources = (Object.keys(SOURCES) as ExternalSource[]).filter(source => source !== 'AiTrainer');
  readonly key = jobKey;

  readonly jobs = signal<RemoteJob[]>([]);
  readonly loading = signal(false);
  readonly failed = signal(false);
  readonly stale = signal(false);
  readonly unavailable = signal<ExternalSource[]>([]);
  readonly query = signal('');
  // 'All', a website such as 'Jobicy', or one AI training platform such as 'AiTrainer/Mercor'.
  readonly source = signal('All');
  readonly limit = signal(PAGE_SIZE);
  readonly expanded = signal<ReadonlySet<string>>(new Set());

  readonly busy = computed(() => this.savedOnly ? this.saved.loading() : this.loading());
  readonly broken = computed(() => this.savedOnly ? this.saved.loadError() : this.failed());

  private readonly listed = computed<JobCard[]>(() => this.savedOnly ? this.saved.items() : this.jobs());
  readonly platforms = computed(() => [...new Set(this.listed()
    .filter(job => job.source === 'AiTrainer').map(job => job.company))].sort((a, b) => a.localeCompare(b)));

  readonly results = computed<JobCard[]>(() => {
    const words = this.query().toLowerCase().split(/\s+/).filter(Boolean);
    const source = this.source();
    return this.listed().filter(job => {
      if (!['All', job.source, job.source + '/' + job.company].includes(source)) return false;
      const text = [job.title, job.company, job.location, job.description, ...this.skills(job)]
        .join(' ').toLowerCase();
      return words.every(word => text.includes(word));
    });
  });
  readonly visible = computed(() => this.results().slice(0, this.limit()));

  // These websites have no open feed we can show, so open them directly, with the same search when possible.
  readonly searchLinks = computed(() => {
    const query = encodeURIComponent(this.query().trim());
    return [
      {name: 'Upwork', url: 'https://www.upwork.com/nx/search/jobs/?q=' + query},
      {name: 'مستقل', url: 'https://mostaql.com/projects?keyword=' + query},
      {name: 'نفذلي', url: 'https://nafezly.com/projects'},
      {name: 'Appen Experts (CrowdGen)', url: 'https://experts.appen.com/login'},
      {name: 'Freelancer.com', url: 'https://www.freelancer.com/search/projects?q=' + query}
    ];
  });

  constructor() {
    // The page can open before the saved session arrives.
    effect(() => {
      if (this.auth.sessionId()) untracked(() => this.saved.load());
    });
  }

  ngOnInit(): void {
    if (!this.savedOnly) this.loadJobs();
  }

  loadJobs(): void {
    this.failed.set(false);
    this.loading.set(true);
    this.auth.restore().pipe(switchMap(() => this.jobService.getRemoteJobs()), takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loading.set(false))).subscribe({
        next: feed => {
          this.jobs.set(feed.jobs);
          this.stale.set(feed.stale);
          this.unavailable.set(feed.unavailable);
        },
        error: () => this.failed.set(true)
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

  showMore(): void {
    this.limit.update(limit => limit + PAGE_SIZE);
  }

  skills(job: Listing): string[] {
    return job.source === 'JobHub'
      ? (job.requiredSkills || '').split(',').map(skill => skill.trim()).filter(Boolean)
      : job.tags;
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
