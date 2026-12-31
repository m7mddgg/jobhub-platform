import { Listing } from '../service/job.model';

// A website that lists countries has to name Egypt or a region around it. No countries means anyone can apply.
const OPEN = /\begypt\b|worldwide|\bglobal\b|^(anywhere|remote)$|anywhere in the world|^africa|, africa|\bemea\b|\bmena\b|middle east/i;
// Some titles name the place instead, such as "Data Collector (France-based)" or "Singer (Europe)".
const ELSEWHERE = /\((?:[^()]*[^()\w])?(?:U\.?S\.?A?|UK|Canada|California|LATAM|Europe|France|Germany|Spain|Italy|Asia|India|Australia|South Africa)\b[^()]*\)/;

export function openToEgypt(job: Listing): boolean {
  // A website can accept Egypt in general while the text of one project names other countries.
  if (job.source !== 'JobHub' && job.facts?.placeNote && !OPEN.test(job.facts.placeNote)) return false;
  return (!job.location || OPEN.test(job.location)) && !ELSEWHERE.test(job.title);
}

export type Kind = '' | 'ongoing' | 'once';

// Compares the lowest number, so "$40–50" does not count as $50. Pay per task or in another currency cannot be compared.
export function paysAtLeast(job: Listing, dollars: number): boolean {
  if (!dollars) return true;
  const facts = job.source === 'JobHub' ? undefined : job.facts;
  return facts?.payUnit === 'hour' && facts.currency === 'USD' && (facts.payMin ?? 0) >= dollars;
}

// Uses the time when JobHub first had the project, because some websites hand it over hours later.
export function arrivedAfter(job: Listing, time: number): boolean {
  if (job.source === 'JobHub') return false;
  const since = job.postedBefore ?? job.firstSeen ?? job.postedAt;
  return !!since && Date.parse(since) > time;
}

export function isKind(job: Listing, kind: Kind): boolean {
  return !kind || (kind === 'once') === !!(job.source !== 'JobHub' && job.facts?.once);
}

export interface Searchable { title: string; text: string }

// Finds whole words, so "react" does not bring up "reactor". The beginning of a word is enough only when no job
// has the whole word, for example while someone is still typing. Jobs with the words in their title come first.
export function findJobs<T>(jobs: T[], query: string, read: (job: T) => Searchable): T[] {
  const words = query.toLowerCase().split(/\s+/).filter(Boolean);
  if (!words.length) return jobs;
  const all = jobs.map(job => ({job, ...read(job)}));
  const tests = words.map(word => {
    const start = (/^[\p{L}\p{N}]/u.test(word) ? '(?:^|[^\\p{L}\\p{N}])' : '') + word.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const ending = word.length < 5 ? '(?:s|js|\\.js)?' : '(?:s|js|\\.js|ers?|ing|ment)?';
    const whole = new RegExp(start + ending + '(?![\\p{L}\\p{N}+#])', 'iu');
    return all.some(item => whole.test(item.text)) ? whole : new RegExp(start, 'iu');
  });
  const found = all.filter(item => tests.every(test => test.test(item.text)));
  const inTitle = found.filter(item => tests.every(test => test.test(item.title)));
  return [...inTitle, ...found.filter(item => !inTitle.includes(item))].map(item => item.job);
}
