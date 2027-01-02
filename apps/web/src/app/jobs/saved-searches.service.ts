import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable, linkedSignal, signal } from '@angular/core';
import { API } from '../service/api';
import { AuthService } from '../service/auth.service';
import { Kind } from './find-jobs';

export interface Criteria { words: string; source: string; egyptOnly: boolean; minPay: number; kind: Kind }
export interface SavedSearch extends Criteria { id: string; seenAt: string }

const ALERTS = 'jobhub-alerts';

// Searches live in the account, so they are there on every device. Alerts are a choice of this browser.
@Injectable({ providedIn: 'root' })
export class SavedSearchesService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly url = API + '/saved-searches';

  // Another account starts with an empty list.
  readonly items = linkedSignal<string | undefined, SavedSearch[]>({source: () => this.auth.sessionId(), computation: () => []});
  readonly message = signal('');
  // Android and iPhone browsers do not let an ordinary page show notifications.
  readonly alertsPossible = 'Notification' in window && !/Android|iPhone|iPad/.test(navigator.userAgent);
  readonly alerts = signal(this.alertsPossible && Notification.permission === 'granted' && stored() === 'on');

  load(): void {
    const session = this.auth.sessionId();
    if (!session) return;
    this.http.get<SavedSearch[]>(this.url).subscribe({
      next: items => { if (session === this.auth.sessionId()) this.items.set(items); },
      error: () => undefined
    });
  }

  save(criteria: Criteria): void {
    this.http.post<SavedSearch>(this.url, criteria).subscribe({
      next: saved => {
        this.items.update(items => [...items.filter(item => item.id !== saved.id), saved]);
        this.message.set('Search saved. You will find it here on all your devices.');
      },
      error: (error: HttpErrorResponse) => this.message.set(error.status === 409
        ? 'You can save 10 searches. Remove one first.' : 'Could not save the search. Please try again.')
    });
  }

  seen(search: SavedSearch): void {
    this.http.put<SavedSearch>(`${this.url}/${search.id}/seen`, null).subscribe({
      next: saved => this.items.update(items => items.map(item => item.id === saved.id ? saved : item)),
      error: () => undefined
    });
  }

  remove(search: SavedSearch): void {
    this.http.delete(`${this.url}/${search.id}`).subscribe({
      next: () => this.items.update(items => items.filter(item => item.id !== search.id)),
      error: () => this.message.set('Could not remove the search. Please try again.')
    });
  }

  async switchAlerts(): Promise<void> {
    let on = !this.alerts();
    if (on) on = await Notification.requestPermission() === 'granted';
    this.alerts.set(on);
    this.message.set(on ? 'Alerts are on while JobHub is open in a tab.' : Notification.permission === 'denied'
      ? 'Your browser blocks notifications for JobHub. Allow them in its settings.' : 'Alerts are off.');
    try {
      localStorage.setItem(ALERTS, on ? 'on' : 'off');
    } catch {
      // The choice then lasts until the page closes.
    }
  }
}

function stored(): string | null {
  try {
    return localStorage.getItem(ALERTS);
  } catch {
    return null;
  }
}
