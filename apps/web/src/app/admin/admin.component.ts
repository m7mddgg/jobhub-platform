import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { debounceTime, finalize, Subject } from 'rxjs';
import { Language, TranslatePipe } from '../language/language';
import { API } from '../service/api';
import { AuthService } from '../service/auth.service';
import { ExternalSource, SOURCES } from '../service/job.model';

interface Emails { sent: number; limit: number; }

interface Overview {
  members: number;
  newMembers: number;
  waiting: number;
  signUpEmails: Emails;
  resetEmails: Emails;
  assistant: {on: boolean; messages: number; limit: number};
  sources: {source: ExternalSource; jobs: number; fetchedAt: string | null; working: boolean}[];
}

interface Report {
  id: string;
  title: string;
  url: string;
  closed: number;
  wrongLink: number;
  wrongDetails: number;
  scam: number;
  lastAt: string;
  hidden: boolean;
}

interface Action {
  id: number;
  adminId: number;
  action: keyof typeof ACTIONS;
  target: string;
  happenedAt: string;
}

const ACTIONS = {
  DELETE_ACCOUNT: 'Deleted account number {0}',
  HIDE_PROJECT: 'Hid the project {0}',
  SHOW_PROJECT: 'Showed the project {0} again',
  IGNORE_REPORTS: 'Ignored the reports of {0}'
};

interface Member {
  id: number;
  name: string;
  email: string;
  joined: string | null;
  social: boolean;
  admin: boolean;
}

// The server sends this many accounts at a time.
const PAGE_SIZE = 20;

@Component({
  imports: [FormsModule, TranslatePipe],
  selector: 'app-admin',
  templateUrl: './admin.component.html',
  styleUrls: ['./admin.component.css']
})
export class AdminComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly language = inject(Language);
  private readonly url = API + '/admin';
  readonly auth = inject(AuthService);
  readonly names = SOURCES;

  readonly overview = signal<Overview | null>(null);
  readonly loading = signal(false);
  readonly failed = signal(false);

  readonly reports = signal<Report[]>([]);
  readonly reportFailed = signal(false);
  readonly actions = signal<Action[]>([]);

  readonly query = signal('');
  readonly members = signal<Member[]>([]);
  readonly total = signal(0);
  readonly searching = signal(false);
  readonly searchFailed = signal(false);
  private readonly searches = new Subject<void>();

  // The account that waits for a second click before it is deleted.
  readonly chosen = signal<number | null>(null);
  readonly deleting = signal(false);
  readonly deleteFailed = signal(false);
  // The server deletes an account only for someone who signed in a few minutes ago.
  readonly signInAgain = signal(false);
  readonly deleted = signal('');

  readonly numbers = computed(() => {
    const now = this.overview();
    return now && [
      {name: 'Members', value: String(now.members), note: 'New this week: {0}', count: now.newMembers},
      {name: 'Waiting to confirm', value: String(now.waiting), note: 'Signed up but did not open the emailed link yet.', count: 0},
      {name: 'Sign-up emails', value: now.signUpEmails.sent + ' / ' + now.signUpEmails.limit, note: 'In the last 24 hours', count: 0},
      {name: 'Password emails', value: now.resetEmails.sent + ' / ' + now.resetEmails.limit, note: 'In the last 24 hours', count: 0},
      {name: 'Assistant messages', value: now.assistant.messages + ' / ' + now.assistant.limit, note: now.assistant.on ? 'Today' : 'The assistant is off.', count: 0}
    ];
  });

  ngOnInit(): void {
    // A newer search replaces one that is still on its way.
    this.searches.pipe(debounceTime(250), takeUntilDestroyed(this.destroyRef)).subscribe(() => this.loadMembers());
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.failed.set(false);
    this.http.get<Overview>(this.url + '/overview').pipe(
      takeUntilDestroyed(this.destroyRef), finalize(() => this.loading.set(false))
    ).subscribe({next: overview => this.overview.set(overview), error: () => this.failed.set(true)});
    this.http.get<Report[]>(this.url + '/reports').pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({next: reports => this.reports.set(reports), error: () => this.failed.set(true)});
    this.loadActions();
    this.loadMembers();
  }

  private loadActions(): void {
    this.http.get<Action[]>(this.url + '/actions').pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({next: actions => this.actions.set(actions), error: () => this.failed.set(true)});
  }

  describe(action: Action): string {
    return this.language.text(ACTIONS[action.action], action.target);
  }

  reasons(report: Report): string {
    return ([['It is closed', report.closed], ['The link is wrong', report.wrongLink],
      ['The pay or details are wrong', report.wrongDetails], ['It looks like a scam', report.scam]] as const)
      .filter(([, count]) => count).map(([text, count]) => this.language.text(text) + ' (' + count + ')').join(this.language.current() === 'ar' ? '، ' : ', ');
  }

  hide(report: Report, hidden: boolean): void {
    this.reportFailed.set(false);
    this.http.put(this.url + '/reports/' + report.id, null, {params: {hidden}}).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.reports.update(all => all.map(item => item === report ? {...item, hidden} : item));
        this.loadActions();
      },
      error: () => this.reportFailed.set(true)
    });
  }

  dismiss(report: Report): void {
    this.reportFailed.set(false);
    this.http.delete(this.url + '/reports/' + report.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.reports.update(all => all.filter(item => item !== report));
        this.loadActions();
      },
      error: () => this.reportFailed.set(true)
    });
  }

  search(text: string): void {
    this.query.set(text);
    this.searches.next();
  }

  loadMembers(more = false): void {
    const query = this.query().trim();
    // Counts what is on the screen, because a deleted account moves the others up.
    const page = more ? Math.floor(this.members().length / PAGE_SIZE) : 0;
    this.searching.set(true);
    this.searchFailed.set(false);
    this.http.get<{members: Member[]; total: number}>(this.url + '/members', {params: {search: query, page}}).pipe(
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({
      next: found => {
        if (query !== this.query().trim()) return;
        const known = more ? this.members() : [];
        this.members.set([...known, ...found.members.filter(member => !known.some(old => old.id === member.id))]);
        this.total.set(found.total);
        this.searching.set(false);
      },
      error: () => {
        this.searching.set(false);
        this.searchFailed.set(true);
      }
    });
  }

  choose(member: Member | null): void {
    this.chosen.set(member?.id ?? null);
    this.deleteFailed.set(false);
    this.signInAgain.set(false);
    this.deleted.set('');
  }

  remove(member: Member): void {
    if (this.deleting() || this.chosen() !== member.id) return;
    this.deleting.set(true);
    this.deleteFailed.set(false);
    this.http.delete<void>(this.url + '/members/' + member.id).pipe(
      takeUntilDestroyed(this.destroyRef), finalize(() => this.deleting.set(false))
    ).subscribe({
      next: () => {
        this.choose(null);
        this.deleted.set(member.email);
        this.members.update(members => members.filter(other => other.id !== member.id));
        this.total.update(total => total - 1);
        this.overview.update(now => now && {...now, members: now.members - 1});
        this.loadActions();
      },
      error: (error: HttpErrorResponse) => (error.status === 403 ? this.signInAgain : this.deleteFailed).set(true)
    });
  }

  format(date: string, options: Intl.DateTimeFormatOptions): string {
    return new Intl.DateTimeFormat(this.language.locale(), options).format(new Date(date));
  }
}
