import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { SavedJobsService } from '../service/saved-jobs.service';
import { JobService } from '../service/job.service';
import { Listing } from '../service/job.model';
import { ApplicationService } from '../service/application.service';
import { AuthService } from '../service/auth.service';

type JobCard = Listing & { savedAt?: string; unavailable?: boolean };

@Component({
  imports: [CommonModule, FormsModule, RouterLink],
  selector: 'app-jobs',
  templateUrl: './jobs.component.html',
  styleUrls: ['./jobs.component.css']
})
export class JobsComponent implements OnInit {
  private readonly jobService = inject(JobService);
  private readonly applications = inject(ApplicationService);
  private readonly destroyRef = inject(DestroyRef);
  readonly auth = inject(AuthService);
  readonly saved = inject(SavedJobsService);
  readonly savedOnly = inject(ActivatedRoute).snapshot.data['savedOnly'] === true;

  readonly local = signal<Listing[]>([]);
  readonly remote = signal<Listing[]>([]);
  readonly query = signal('');
  readonly source = signal<'All' | Listing['source']>('All');
  readonly loadingLocal = signal(false);
  readonly loadingRemote = signal(false);
  readonly localError = signal(false);
  readonly remoteError = signal(false);
  readonly stale = signal(false);
  readonly pending = signal<number | null>(null);
  readonly submitted = signal<ReadonlySet<number>>(new Set());
  private readonly closedLocalIds = signal<ReadonlySet<number>>(new Set());
  readonly checkingHistory = signal(false);
  readonly historyError = signal(false);
  readonly failed = signal<number | null>(null);
  readonly expandedDescriptions = signal<ReadonlySet<number>>(new Set());
  readonly loadingResults = computed(() => this.savedOnly ? this.saved.loading()
    : (this.source() !== 'Remotive' && this.loadingLocal()) ||
      (this.source() !== 'JobHub' && this.loadingRemote()));

  readonly results = computed<JobCard[]>(() => {
    const query = this.query().trim().toLowerCase();
    const jobs = this.savedOnly ? this.saved.items() : [...this.local(), ...this.remote()];
    return jobs.filter(job => {
      if (this.source() !== 'All' && this.source() !== job.source) return false;
      const keywords = job.source === 'JobHub' ? job.requiredSkills : [job.category, ...job.tags].join(' ');
      return [job.title, job.company, job.location, keywords].join(' ').toLowerCase().includes(query);
    });
  });
  readonly showsSavedRemote = computed(() =>
    this.savedOnly && this.results().some(job => job.source === 'Remotive')
  );

  ngOnInit(): void {
    if (this.auth.isLoggedIn()) this.saved.load();
    if (!this.savedOnly) {
      if (this.auth.isLoggedIn()) this.loadLocal();
      this.loadRemote();
    }
    if (this.auth.isUser()) this.loadHistory();
  }

  loadHistory(): void {
    this.checkingHistory.set(true);
    this.historyError.set(false);
    this.applications.getMyApplications().pipe(takeUntilDestroyed(this.destroyRef),
      finalize(() => this.checkingHistory.set(false))).subscribe({
        next: rows => this.submitted.set(new Set(rows.map(row => row.jobId))),
        error: () => this.historyError.set(true)
      });
  }

  loadLocal(): void {
    this.localError.set(false);
    this.loadingLocal.set(true);
    this.jobService.getAllJobs().pipe(takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loadingLocal.set(false))).subscribe({
        next: jobs => this.local.set(jobs.map(job => ({...job, source: 'JobHub'}))),
        error: () => this.localError.set(true)
      });
  }

  loadRemote(): void {
    this.remoteError.set(false);
    this.loadingRemote.set(true);
    this.jobService.getRemoteJobs().pipe(takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loadingRemote.set(false))).subscribe({
        next: feed => {
          this.stale.set(feed.stale);
          this.remote.set(feed.jobs.map(job => ({...job, source: 'Remotive'})));
        },
        error: () => this.remoteError.set(true)
      });
  }

  skills(job: Listing): string[] {
    return job.source === 'Remotive' ? job.tags.slice(0, 5)
      : (job.requiredSkills || '').split(',').map(skill => skill.trim()).filter(Boolean);
  }

  toggleDescription(id: number): void {
    this.expandedDescriptions.update(ids => {
      const next = new Set(ids);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  }

  isUnavailable(job: JobCard): boolean {
    return !!job.unavailable || (job.source === 'JobHub' && this.closedLocalIds().has(job.id));
  }

  applyForJob(job: JobCard): void {
    if (job.source !== 'JobHub' || this.isUnavailable(job) ||
        !this.auth.isUser() || this.pending() !== null ||
        this.checkingHistory() || this.historyError() || this.submitted().has(job.id)) return;
    this.pending.set(job.id);
    this.failed.set(null);

    this.applications.applyApplication(job.id).pipe(
      takeUntilDestroyed(this.destroyRef), finalize(() => this.pending.set(null))
    ).subscribe({
      next: () => this.markSubmitted(job.id),
      error: error => {
        if (error.status === 404) {
          this.closedLocalIds.update(ids => new Set(ids).add(job.id));
        } else if (error.status === 409) {
          this.markSubmitted(job.id);
        } else {
          this.failed.set(job.id);
        }
      }
    });
  }

  private markSubmitted(jobId: number): void {
    this.submitted.update(ids => new Set(ids).add(jobId));
  }
}
