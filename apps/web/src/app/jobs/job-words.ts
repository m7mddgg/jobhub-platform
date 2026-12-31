import { inject, Injectable } from '@angular/core';
import { Language } from '../language/language';
import { Listing, RemoteJob } from '../service/job.model';

export interface Label { text: string; tone: 'warn' | 'good' | 'plain' }

const PAY: Record<string, string> = {
  hour: '{0} an hour', recorded_hour: '{0} per recorded hour', task: '{0} per task', project: '{0} for the project',
  week: '{0} a week', month: '{0} a month', year: '{0} a year'
};

// Says in the visitor's language what a listing states about itself.
@Injectable({ providedIn: 'root' })
export class JobWords {
  private readonly language = inject(Language);

  pay(job: Listing): string {
    const facts = job.source === 'JobHub' ? undefined : job.facts;
    if (!facts?.payMax) return job.salary ? String(job.salary) : this.language.text('Budget not stated');
    const amount = (value: number) => value.toLocaleString('en-US', {maximumFractionDigits: 2});
    const [min, max] = [facts.payMin, facts.payMax];
    let text = (min && min !== max ? amount(min) + '–' : '') + amount(max);
    text = facts.currency === 'USD' ? '$' + text : text + (facts.currency ? ' ' + facts.currency : '');
    if (!min) text = this.language.text('Up to {0}', text);
    return facts.payUnit ? this.language.text(PAY[facts.payUnit] ?? '{0}', text) : text;
  }

  // The most important ones come first, because a card has room for three.
  labels(job: Listing, reportedClosed = 0): Label[] {
    if (job.source === 'JobHub') return [];
    const facts = job.facts ?? {};
    const all: (Label | false | undefined | null)[] = [
      !!reportedClosed && {text: this.language.text('Reported closed by {0}', reportedClosed), tone: 'warn'},
      !!facts.placeNote && {text: this.language.text('For other countries'), tone: 'warn'},
      facts.paidPerTask && {text: this.language.text('Paid per accepted task'), tone: 'warn'},
      facts.payByPlace && {text: this.language.text('Pay depends on the country'), tone: 'warn'},
      facts.signUp && {text: this.language.text('General registration'), tone: 'warn'},
      !!job.postedBefore && {text: this.language.text('Posted before'), tone: 'warn'},
      facts.once && {text: this.language.text('One time only'), tone: 'plain'},
      !!facts.language && {text: this.languageName(facts.language), tone: 'plain'},
      facts.years ? {text: this.language.text('Experience: {0}+ years', facts.years), tone: 'plain'}
        : facts.beginner && {text: this.language.text('No experience needed'), tone: 'good'}
    ];
    return all.filter((label): label is Label => !!label);
  }

  languageName(name: string): string {
    return this.language.text(name);
  }
}

// Same field first, then a similar pay and level. A project for beginners never leads to one for doctors.
export function similarTo(job: RemoteJob, jobs: RemoteJob[]): RemoteJob[] {
  const tags = new Set(job.tags.map(tag => tag.toLowerCase()));
  const middle = (item: RemoteJob) => item.facts?.payMax ? ((item.facts.payMin ?? item.facts.payMax) + item.facts.payMax) / 2 : null;
  const pay = middle(job);
  return jobs.map(other => {
    const theirs = middle(other);
    const comparable = pay && theirs && other.facts?.payUnit === job.facts?.payUnit;
    const distance = comparable ? Math.abs(Math.log2(theirs / pay)) : 1;
    const field = (other.category && other.category === job.category ? 3 : 0)
      + Math.min(3, other.tags.filter(tag => tags.has(tag.toLowerCase())).length);
    const fits = field >= 2 && distance <= 1 && !other.facts?.placeNote && (other.source !== job.source || other.id !== job.id)
      && Math.abs((other.facts?.years ?? 0) - (job.facts?.years ?? 0)) <= 3
      && (other.facts?.language ?? '') === (job.facts?.language ?? '');
    return {other, score: fits ? field - distance : -1};
  }).filter(item => item.score > 0).sort((a, b) => b.score - a.score).slice(0, 3).map(item => item.other);
}
