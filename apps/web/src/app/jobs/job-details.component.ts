import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { afterNextRender, Component, computed, effect, ElementRef, inject, input, output, signal, untracked, viewChild } from '@angular/core';
import { Language, TranslatePipe } from '../language/language';
import { API } from '../service/api';
import { RemoteJob, SOURCES } from '../service/job.model';
import { jobKey } from '../service/saved-jobs.service';
import { JobWords, similarTo } from './job-words';
import { SiteLogoComponent } from './site-logo.component';

const REASONS = {
  CLOSED: 'It is closed', WRONG_LINK: 'The link is wrong', WRONG_DETAILS: 'The pay or details are wrong', SCAM: 'It looks like a scam'
};

// Everything that is known about one project, with the sentences of the listing as proof.
@Component({
  selector: 'app-job-details',
  imports: [SiteLogoComponent, TranslatePipe],
  templateUrl: './job-details.component.html',
  styleUrls: ['./job-details.component.css']
})
export class JobDetailsComponent {
  private readonly http = inject(HttpClient);
  private readonly language = inject(Language);
  readonly words = inject(JobWords);
  readonly job = input.required<RemoteJob>();
  readonly jobs = input.required<RemoteJob[]>();
  // Its website does not list it any more.
  readonly gone = input(false);
  readonly closedReports = input(0);
  readonly closed = output<void>();
  readonly chosen = output<RemoteJob>();

  readonly names = SOURCES;
  readonly reasons = Object.entries(REASONS);
  readonly facts = computed(() => this.job().facts ?? {});
  readonly degree = computed(() => (this.facts().degree ?? '').replace(/'s$/, ''));
  readonly site = computed(() => this.job().applyUrl ? this.job().company : SOURCES[this.job().source]);
  readonly similar = computed(() => similarTo(this.job(), this.jobs()));
  readonly text = signal<string | null>(null);
  readonly reporting = signal(false);
  readonly report = signal('');
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  constructor() {
    afterNextRender(() => this.dialog().nativeElement.showModal?.());
    effect(() => {
      const job = this.job();
      untracked(() => this.open(job));
    });
  }

  private open(job: RemoteJob): void {
    this.text.set(job.description ?? null);
    this.report.set('');
    this.reporting.set(false);
    if (this.gone()) return;
    this.http.get<{text: string | null}>(API + '/jobs/external/' + jobKey(job)).subscribe({
      next: ({text}) => { if (job === this.job()) this.text.set(text); },
      error: () => undefined
    });
    this.dialog().nativeElement.scrollTop = 0;
  }

  send(reason: string): void {
    this.report.set('Sending…');
    this.http.post(API + '/jobs/external/' + jobKey(this.job()) + '/reports', {reason}).subscribe({
      next: () => this.report.set('Thank you. We will check it.'),
      error: (error: HttpErrorResponse) => this.report.set(error.status === 429
        ? 'You already reported this project. Thank you.' : 'The report was not sent. Please try again.')
    });
  }

  // A click on the dark area around the window.
  outside(event: MouseEvent): void {
    if (event.target === this.dialog().nativeElement) this.dialog().nativeElement.close();
  }

  direction(text: string): 'rtl' | 'ltr' {
    return /[\u0600-\u06ff]/.test(text) ? 'rtl' : 'ltr';
  }

  date(value: string): string {
    return new Intl.DateTimeFormat(this.language.locale(), {dateStyle: 'medium', timeStyle: 'short'}).format(new Date(value));
  }
}
