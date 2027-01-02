import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { computed, effect, inject, Injectable, signal, untracked } from '@angular/core';
import { Subscription } from 'rxjs';
import { API } from '../service/api';
import { AuthService } from '../service/auth.service';
import { RemoteJob } from '../service/job.model';
import { jobKey } from '../service/saved-jobs.service';

// A part with a job is a card, and its text says why the job fits.
export interface Part { text: string; job?: RemoteJob | null; experienced?: boolean }
export interface Message { visitor: boolean; parts: Part[] }

const KEPT = 'jobhub-chat';

// Some browsers block the storage. The chat works without it.
function storage<T>(use: (store: Storage) => T): T | null {
  try {
    return use(sessionStorage);
  } catch {
    return null;
  }
}

// Keeps the conversation while the visitor moves between pages. It is gone after a reload, and the server never stores it.
@Injectable({ providedIn: 'root' })
export class AssistantService {
  private readonly http = inject(HttpClient);
  readonly open = signal(false);
  readonly messages = signal<Message[]>([]);
  readonly waiting = signal(false);
  readonly error = signal('');
  readonly auth = inject(AuthService);
  private readonly refused = signal(false);
  // A guest had the free answer. The server has the same rule.
  readonly locked = computed(() => !this.auth.isLoggedIn()
    && (this.refused() || this.messages().some(message => !message.visitor)));
  private signingIn = false;
  private request?: Subscription;

  constructor() {
    const kept = storage(store => JSON.parse(store.getItem(KEPT) ?? 'null') as Message[] | null);
    if (Array.isArray(kept) && kept.length) {
      this.messages.set(kept);
      this.signingIn = true;
      this.refused.set(true);
    }
    effect(() => {
      if (this.auth.isLoggedIn()) untracked(() => this.resume());
    });
  }

  // Google sign-in leaves the page, so this tab keeps the conversation until the visitor is back.
  signIn(): void {
    this.signingIn = true;
    storage(store => store.setItem(KEPT, JSON.stringify(this.messages())));
  }

  private resume(): void {
    this.refused.set(false);
    if (!this.signingIn) return;
    this.signingIn = false;
    storage(store => store.removeItem(KEPT));
    this.open.set(true);
    // The message that needed an account gets its answer now.
    if (this.messages().at(-1)?.visitor) this.ask();
  }

  send(text: string): void {
    text = text.trim();
    if (!text || this.waiting() || this.locked()) return;
    this.messages.update(messages => [...messages, {visitor: true, parts: [{text}]}]);
    this.ask();
  }

  // Sends the conversation, which ends with the visitor's message.
  ask(): void {
    this.error.set('');
    this.waiting.set(true);
    const messages = this.messages().slice(-20).map(({visitor, parts}) => ({
      visitor,
      text: parts.map(part => part.text).filter(Boolean).join('\n').slice(0, 4000) || '…',
      jobs: parts.flatMap(part => part.job ? [jobKey(part.job)] : [])
    }));
    this.request = this.http.post<{parts: Part[]}>(API + '/assistant', {messages}).subscribe({
      next: ({parts}) => {
        this.messages.update(all => [...all, {visitor: false, parts}]);
        this.waiting.set(false);
      },
      error: (error: HttpErrorResponse) => {
        if (error.status === 401) this.refused.set(true);
        else this.error.set(error.status === 429
          ? 'You have sent many messages. Please try again later.'
          : 'The assistant is not available right now. Please try again.');
        this.waiting.set(false);
      }
    });
  }

  clear(): void {
    this.request?.unsubscribe();
    this.messages.set([]);
    this.waiting.set(false);
    this.error.set('');
  }
}
