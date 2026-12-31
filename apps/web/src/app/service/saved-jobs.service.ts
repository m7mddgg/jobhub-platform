import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { computed, inject, Injectable, linkedSignal } from '@angular/core';
import { finalize, map, Observable } from 'rxjs';
import { API } from './api';
import { AuthService } from './auth.service';
import { ExternalSource, Job, Listing, RemoteJob } from './job.model';

interface SavedMetadata {
  savedAt: string;
  unavailable: boolean;
}

export type SavedListing = Listing & SavedMetadata;
type SavedResponse = SavedMetadata & (
  { source: 'JobHub'; job: Job } | { source: ExternalSource; job: Omit<RemoteJob, 'source'> }
);

function toListing(row: SavedResponse): SavedListing {
  const meta = { savedAt: row.savedAt, unavailable: row.unavailable };
  return row.source === 'JobHub'
    ? { ...row.job, ...meta, source: 'JobHub' }
    : { ...row.job, ...meta, source: row.source };
}

export function jobKey(job: Listing): string {
  return job.source + '/' + job.id;
}

@Injectable({ providedIn: 'root' })
export class SavedJobsService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly url = API + '/saved-jobs';

  // Switching accounts resets the list, outstanding actions and messages together.
  private readonly state = linkedSignal(() => ({
    session: this.auth.sessionId(),
    items: [] as SavedListing[],
    loading: false,
    loadError: false,
    pending: new Set<string>(),
    errors: new Map<string, string>()
  }));

  readonly items = computed(() => this.state().items);
  readonly loading = computed(() => this.state().loading);
  readonly loadError = computed(() => this.state().loadError);
  private readonly keys = computed(() => new Set(this.items().map(jobKey)));

  isSaved(job: Listing): boolean { return this.keys().has(jobKey(job)); }
  isPending(job: Listing): boolean { return this.state().pending.has(jobKey(job)); }
  error(job: Listing): string | undefined { return this.state().errors.get(jobKey(job)); }

  load(): void {
    const { session, loading, pending } = this.state();
    // A write can still be completing as the user navigates to Saved Jobs.
    if (!session || loading || pending.size) return;
    this.state.update(s => ({...s, loading: true, loadError: false, errors: new Map()}));
    this.http.get<SavedResponse[]>(this.url).subscribe({
      next: rows => {
        if (session !== this.auth.sessionId()) return;
        this.state.update(s => ({...s, items: rows.map(toListing), loading: false}));
      },
      error: () => {
        if (session !== this.auth.sessionId()) return;
        this.state.update(s => ({...s, loading: false, loadError: true}));
      }
    });
  }

  toggle(job: Listing): void {
    const { session, loading, loadError, pending, errors } = this.state();
    const key = jobKey(job);
    if (!session || loading || loadError || pending.has(key)) return;
    const remove = this.isSaved(job);
    const url = this.url + '/' + key;
    const nextErrors = new Map(errors);
    nextErrors.delete(key);
    this.state.update(s => ({...s, pending: new Set(pending).add(key), errors: nextErrors}));

    const operation: Observable<SavedListing | null> = remove
      ? this.http.delete<void>(url).pipe(map(() => null))
      : this.http.put<SavedResponse>(url, null).pipe(map(toListing));

    operation.pipe(finalize(() => {
      if (session !== this.auth.sessionId()) return;
      this.state.update(s => {
        const remaining = new Set(s.pending);
        remaining.delete(key);
        return {...s, pending: remaining};
      });
    })).subscribe({
      next: saved => {
        if (session !== this.auth.sessionId()) return;
        this.state.update(s => ({
          ...s, items: saved ? [saved, ...s.items] : s.items.filter(item => jobKey(item) !== key)
        }));
      },
      error: (err: HttpErrorResponse) => {
        if (session !== this.auth.sessionId()) return;
        const message = !remove && err.status === 404
          ? 'This listing is no longer available to save.'
          : remove ? 'Could not remove this project. Please try again.' : 'Could not save this project. Please try again.';
        this.state.update(s => ({...s, errors: new Map(s.errors).set(key, message)}));
      }
    });
  }
}
