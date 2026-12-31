import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable, signal } from '@angular/core';
import { Subscription } from 'rxjs';
import { API } from '../service/api';
import { RemoteJob } from '../service/job.model';
import { jobKey } from '../service/saved-jobs.service';

// A part with a job is a card, and its text says why the job fits.
export interface Part { text: string; job?: RemoteJob | null; experienced?: boolean }
export interface Message { visitor: boolean; parts: Part[] }

// Keeps the conversation while the visitor moves between pages. It is gone after a reload, and the server never stores it.
@Injectable({ providedIn: 'root' })
export class AssistantService {
  private readonly http = inject(HttpClient);
  readonly open = signal(false);
  readonly messages = signal<Message[]>([]);
  readonly waiting = signal(false);
  readonly error = signal('');
  private request?: Subscription;

  send(text: string): void {
    text = text.trim();
    if (!text || this.waiting()) return;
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
        this.error.set(error.status === 429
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
